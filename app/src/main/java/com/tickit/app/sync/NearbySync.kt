package com.tickit.app.sync

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.tickit.app.data.TodoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayInputStream

data class NearbyPhone(val endpointId: String, val name: String)

sealed interface SyncState {
    data object Idle : SyncState
    data object Waiting : SyncState // this phone is visible, waiting for the other phone
    data class Searching(val found: List<NearbyPhone>) : SyncState
    data class Confirm(val endpointId: String, val name: String, val code: String) : SyncState
    data class Syncing(val name: String) : SyncState
    data class Done(val name: String, val added: Int, val changed: Int) : SyncState
    data class Failed(val message: String) : SyncState
}

/**
 * Phone-to-phone sync using Google Nearby Connections (Bluetooth + Wi-Fi, no internet needed).
 * One phone taps "Make visible", the other taps "Find phone". After both confirm the same
 * 4-digit code, each phone sends its whole list and merges what it receives.
 */
class NearbySync(context: Context, private val repo: TodoRepository, private val auto: AutoSync? = null) {
    private val client = Nearby.getConnectionsClient(context.applicationContext)
    private val main = Handler(Looper.getMainLooper())
    private val myName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

    private val _state = MutableStateFlow<SyncState>(SyncState.Idle)
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private var peerName = ""
    private var sent = false
    private var received: Pair<Int, Int>? = null
    private var outgoingPayloadId: Long? = null
    private val myPairKey = PairStore.newKey()

    /** True only while the code-pairing flow is using Nearby, so tidying up never cuts the automatic link. */
    private var active = false

    fun makeVisible() {
        auto?.pause()
        stop()
        active = true
        _state.value = SyncState.Waiting
        client.startAdvertising(
            myName, SERVICE_ID, lifecycle,
            AdvertisingOptions.Builder().setStrategy(STRATEGY).build(),
        ).addOnFailureListener { fail("Couldn't make this phone visible: ${it.message}") }
    }

    fun findPhones() {
        auto?.pause()
        stop()
        active = true
        _state.value = SyncState.Searching(emptyList())
        client.startDiscovery(
            SERVICE_ID, discovery,
            DiscoveryOptions.Builder().setStrategy(STRATEGY).build(),
        ).addOnFailureListener { fail("Couldn't search for phones: ${it.message}") }
    }

    fun connectTo(phone: NearbyPhone) {
        client.requestConnection(myName, phone.endpointId, lifecycle)
            .addOnFailureListener { fail("Couldn't connect to ${phone.name}: ${it.message}") }
    }

    fun accept(endpointId: String) {
        client.acceptConnection(endpointId, payloads)
            .addOnFailureListener { fail("Couldn't accept: ${it.message}") }
        _state.value = SyncState.Syncing(peerName)
    }

    fun reject(endpointId: String) {
        client.rejectConnection(endpointId)
        _state.value = SyncState.Idle
    }

    fun stop() {
        if (active) {
            client.stopAdvertising()
            client.stopDiscovery()
            client.stopAllEndpoints()
            active = false
        }
        sent = false
        received = null
        outgoingPayloadId = null
        if (_state.value !is SyncState.Done && _state.value !is SyncState.Failed) _state.value = SyncState.Idle
    }

    fun reset() {
        val wasActive = active
        stop()
        _state.value = SyncState.Idle
        if (wasActive) auto?.resume()
    }

    private fun fail(msg: String) {
        main.post { _state.value = SyncState.Failed(msg) }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val s = _state.value as? SyncState.Searching ?: return
            if (s.found.none { it.endpointId == endpointId }) {
                _state.value = SyncState.Searching(s.found + NearbyPhone(endpointId, info.endpointName))
            }
        }

        override fun onEndpointLost(endpointId: String) {
            val s = _state.value as? SyncState.Searching ?: return
            _state.value = SyncState.Searching(s.found.filterNot { it.endpointId == endpointId })
        }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            peerName = info.endpointName
            _state.value = SyncState.Confirm(endpointId, info.endpointName, info.authenticationDigits)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                client.stopAdvertising()
                client.stopDiscovery()
                _state.value = SyncState.Syncing(peerName)
                val bytes = SyncWire.encode(
                    SyncEnvelope(deviceId = PairStore.myId, name = myName, pairKey = myPairKey, data = repo.data.value),
                )
                val payload = Payload.fromStream(ByteArrayInputStream(bytes))
                outgoingPayloadId = payload.id
                client.sendPayload(endpointId, payload)
                    .addOnFailureListener { fail("Couldn't send your list: ${it.message}") }
            } else if (result.status.statusCode == ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED) {
                fail("The other phone said no")
            } else {
                fail("Connection failed")
            }
        }

        override fun onDisconnected(endpointId: String) {
            if (_state.value is SyncState.Syncing) fail("The other phone disconnected")
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val stream = payload.asStream()?.asInputStream() ?: return
            Thread {
                try {
                    val env = SyncWire.decode(stream.readBytes()) ?: throw IllegalStateException("bad data")
                    val summary = repo.mergeIn(env.data)
                    // The code was confirmed on both phones, so remember each other for automatic syncing.
                    if (env.deviceId.isNotEmpty() && env.pairKey != null) {
                        PairStore.pair(Partner(env.deviceId, env.name.ifBlank { peerName },
                            SyncWire.agreedKey(PairStore.myId, myPairKey, env.deviceId, env.pairKey)))
                    }
                    PairStore.markSynced()
                    main.post {
                        received = summary.added to summary.changed
                        maybeFinish(endpointId)
                    }
                } catch (e: Exception) {
                    fail("Couldn't read the other phone's list")
                }
            }.start()
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.payloadId == outgoingPayloadId) {
                when (update.status) {
                    PayloadTransferUpdate.Status.SUCCESS -> { sent = true; maybeFinish(endpointId) }
                    PayloadTransferUpdate.Status.FAILURE -> fail("Sending failed")
                    else -> Unit
                }
            }
        }
    }

    private fun maybeFinish(endpointId: String) {
        val r = received ?: return
        if (!sent) return
        // Give the other side a moment to finish reading before hanging up.
        main.postDelayed({ client.disconnectFromEndpoint(endpointId) }, 1500)
        _state.value = SyncState.Done(peerName, r.first, r.second)
        sent = false
        received = null
        // Hand Nearby back to automatic syncing once this phone has hung up.
        main.postDelayed({ if (active) { active = false; client.stopAdvertising(); client.stopDiscovery(); auto?.resume() } }, 2500)
    }

    companion object {
        const val SERVICE_ID = "com.tickit.app.SYNC"
        private val STRATEGY = Strategy.P2P_POINT_TO_POINT

        /** Runtime permissions Nearby needs on this Android version. */
        fun requiredPermissions(): Array<String> = buildList {
            if (Build.VERSION.SDK_INT >= 31) {
                add(android.Manifest.permission.BLUETOOTH_SCAN)
                add(android.Manifest.permission.BLUETOOTH_ADVERTISE)
                add(android.Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= 33) add(android.Manifest.permission.NEARBY_WIFI_DEVICES)
            if (Build.VERSION.SDK_INT <= 32) add(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }.toTypedArray()
    }
}
