package com.tickit.app.sync

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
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
import com.google.android.gms.common.api.ApiException
import com.tickit.app.data.TodoData
import com.tickit.app.data.TodoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream

sealed interface AutoState {
    /** Not paired, or switched off. */
    data object Off : AutoState
    /** Bluetooth is off, or Nearby permissions are missing. */
    data class Blocked(val why: String) : AutoState
    /** Waiting for the other phone to come near. */
    data object Looking : AutoState
    /** Connected; changes go across as you make them. */
    data class Connected(val name: String) : AutoState
}

/** What the last automatic sync brought in. */
data class SyncNote(val from: String, val added: Int, val changed: Int, val text: String, val at: Long = System.currentTimeMillis())

/** Small control messages, sent as bytes before any data. */
@Serializable
private data class Control(val type: String, val deviceId: String, val nonce: String? = null, val mac: String? = null)

/**
 * Keeps two paired phones in sync by themselves.
 *
 * Both phones advertise and look for each other at the same time. When the paired phone is found
 * they connect without a code, prove to each other that they share the pairing key (fresh for
 * every connection), swap their lists, and then stay connected: every change on either phone is
 * sent across about a second later. If they move apart, they quietly look again until they're
 * back in range.
 */
class AutoSync(context: Context, private val repo: TodoRepository) {
    private val app = context.applicationContext
    private val client = Nearby.getConnectionsClient(app)
    private val main = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _state = MutableStateFlow<AutoState>(AutoState.Off)
    val state: StateFlow<AutoState> = _state.asStateFlow()

    /** Latest "2 new, 1 changed" note, for the Sync page and a quick message on the home page. */
    private val _lastResult = MutableStateFlow<SyncNote?>(null)
    val lastResult: StateFlow<SyncNote?> = _lastResult.asStateFlow()

    private var running = false
    private var paused = false // the manual "code" sync is using Nearby
    private var foreground = false
    private var advertising = false
    private var discovering = false
    private var dialing: String? = null
    private var connectedId: String? = null
    private var failures = 0

    // Per-connection handshake.
    private var authToken: ByteArray? = null
    private var myNonce: String? = null
    private var theirNonce: String? = null
    private var peerVerified = false
    private var dataSentPayload: Long? = null

    private var lastSentFingerprint: Set<String>? = null

    private val myEndpointName get() = "TK1|${PairStore.myId.take(8)}|${android.os.Build.MODEL.take(12)}"

    // ---- Switching on and off -------------------------------------------------------------

    /** Call when the app comes on screen ([visible] = true) or goes away. */
    fun setForeground(visible: Boolean) = main.post {
        val opened = visible && !foreground
        foreground = visible
        main.removeCallbacks(switchOff)
        if (visible) {
            refresh()
            // Coming back to the app: check the link is alive and catch up straight away.
            if (opened) main.postDelayed({ syncNow() }, 500)
        } else {
            // Leaving the app: send anything not sent yet, then switch the radios off completely,
            // so Tickit uses no battery at all while it isn't on screen.
            val id = connectedId
            if (id != null && peerVerified) {
                main.removeCallbacks(sendSoon)
                sendData()
                main.postDelayed(switchOff, 4_000L)
            } else refresh()
        }
    }

    private val switchOff = Runnable { if (!foreground) refresh() }

    /**
     * The refresh button: if connected, check the link and send everything again; if not,
     * start looking for the other phone right now (no waiting for the battery-saving timer).
     */
    fun syncNow() = main.post {
        if (!running) { refresh(); return@post }
        val id = connectedId
        if (id != null && peerVerified) {
            lastSentFingerprint = null
            ping(id)
            sendData()
        } else if (id == null) {
            failures = 0
            client.stopAdvertising(); client.stopDiscovery()
            advertising = false; discovering = false; dialing = null
            look()
        }
    }

    /** Re-checks whether syncing should run (after pairing, toggles, permissions, Bluetooth). */
    fun refresh() = main.post {
        val partner = PairStore.partner.value
        // Only while Tickit is on screen: nothing runs in the background.
        val wanted = partner != null && PairStore.autoSync.value && !paused && foreground
        when {
            !wanted -> stopAll(AutoState.Off)
            !hasPermissions() -> stopAll(AutoState.Blocked("Allow \"Nearby devices\" for Tickit"))
            !bluetoothOn() -> stopAll(AutoState.Blocked("Bluetooth is off"))
            else -> { running = true; if (connectedId == null) look() }
        }
    }

    /** The manual code sync needs Nearby to itself for a moment. */
    fun pause() { paused = true; stopAll(AutoState.Off) }
    fun resume() { paused = false; refresh() }

    fun unpair() {
        PairStore.unpair()
        stopAll(AutoState.Off)
    }

    private fun stopAll(next: AutoState) {
        running = false
        main.removeCallbacksAndMessages(null)
        client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        advertising = false; discovering = false; dialing = null; connectedId = null
        resetHandshake()
        _state.value = next
    }

    // ---- Finding the other phone ----------------------------------------------------------

    private fun look() {
        if (!running || connectedId != null) return
        _state.value = AutoState.Looking
        if (!advertising) {
            advertising = true
            client.startAdvertising(myEndpointName, SERVICE_ID, lifecycle, AdvertisingOptions.Builder().setStrategy(STRATEGY).build())
                .addOnFailureListener { e -> advertising = alreadyRunning(e); if (!advertising) retryLater() }
        }
        if (!discovering) startDiscovery()
    }

    private fun startDiscovery() {
        discovering = true
        client.startDiscovery(SERVICE_ID, discovery, DiscoveryOptions.Builder().setStrategy(STRATEGY).build())
            .addOnFailureListener { e -> discovering = alreadyRunning(e); if (!discovering) retryLater() }
        // Searching is the costly part, so only search for 2 minutes. This phone stays findable,
        // so the other phone still finds it when that one opens Tickit; a pull-down searches again.
        main.removeCallbacks(stopSearching)
        main.postDelayed(stopSearching, 2 * 60_000L)
    }

    private val stopSearching = Runnable {
        if (connectedId == null && discovering) { client.stopDiscovery(); discovering = false }
    }

    private fun alreadyRunning(e: Exception) =
        (e as? ApiException)?.statusCode.let { it == ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING || it == ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING }

    /** Back off 2 s, 5 s, 15 s, 30 s, then every minute, with a little randomness. */
    private fun retryLater() {
        failures++
        val base = listOf(2_000L, 5_000L, 15_000L, 30_000L, 60_000L)[minOf(failures - 1, 4)]
        val wait = base + (0..1_000).random()
        client.stopAdvertising(); client.stopDiscovery()
        advertising = false; discovering = false; dialing = null
        main.postDelayed({ if (running) look() }, wait)
    }

    private fun isPartner(endpointName: String): Boolean {
        val partner = PairStore.partner.value ?: return false
        val parts = endpointName.split('|')
        return parts.size >= 2 && parts[0] == "TK1" && parts[1] == partner.id.take(8)
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (!isPartner(info.endpointName) || connectedId != null || dialing != null) return
            val partner = PairStore.partner.value ?: return
            if (PairStore.myId < partner.id) dial(endpointId)
            else {
                // The other phone should dial; if it hasn't within 6 s (it may have stopped searching), dial ourselves.
                main.postDelayed({ if (connectedId == null && dialing == null && running) dial(endpointId) }, 6_000L)
            }
        }

        override fun onEndpointLost(endpointId: String) = Unit
    }

    private fun dial(endpointId: String) {
        dialing = endpointId
        client.requestConnection(myEndpointName, endpointId, lifecycle)
            .addOnFailureListener { e ->
                val code = (e as? ApiException)?.statusCode
                if (code == ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT) return@addOnFailureListener
                dialing = null
                retryLater()
            }
    }

    // ---- Connecting and proving who we are --------------------------------------------------

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // The name can be faked, so nothing is merged until the key check below passes.
            if (!isPartner(info.endpointName) || connectedId != null) { client.rejectConnection(endpointId); return }
            authToken = info.rawAuthenticationToken
            client.acceptConnection(endpointId, payloads)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            dialing = null
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK ||
                result.status.statusCode == ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT
            ) {
                connectedId = endpointId
                failures = 0
                client.stopAdvertising(); client.stopDiscovery()
                advertising = false; discovering = false
                main.removeCallbacks(handshakeLate)
                main.postDelayed(handshakeLate, 15_000L)
                sendControl(endpointId, Control("hello", PairStore.myId, nonce = nonceForThisConnection()))
            } else {
                retryLater()
            }
        }

        override fun onDisconnected(endpointId: String) = dropped(endpointId)
    }

    /**
     * Treats the link as gone (e.g. a send failed): forget it and start looking again,
     * so a phone can never sit there "connected" to nothing.
     */
    private fun dropped(endpointId: String) {
        if (endpointId != connectedId) return
        runCatching { client.disconnectFromEndpoint(endpointId) }
        connectedId = null
        resetHandshake()
        main.removeCallbacks(heartbeat)
        if (running) { _state.value = AutoState.Looking; main.postDelayed({ look() }, 1_000L) }
    }

    /** Connected, but the other phone never finished proving who it is: start again rather than wait for ever. */
    private val handshakeLate = Runnable { if (!peerVerified) connectedId?.let { dropped(it) } }

    /** Every 20 s while connected, a tiny "still there?" message; if it can't be sent, the link is dead. */
    private val heartbeat = object : Runnable {
        override fun run() {
            val id = connectedId ?: return
            ping(id)
            main.postDelayed(this, 20_000L)
        }
    }

    private fun ping(id: String) = sendControl(id, Control("ping", PairStore.myId))

    private fun nonceForThisConnection(): String = myNonce ?: SyncWire.nonce().also { myNonce = it }

    private fun resetHandshake() {
        authToken = null; myNonce = null; theirNonce = null; peerVerified = false
        dataSentPayload = null; lastSentFingerprint = null; pendingData = null
    }

    private fun sendControl(endpointId: String, c: Control) {
        client.sendPayload(endpointId, Payload.fromBytes(json.encodeToString(Control.serializer(), c).toByteArray()))
            .addOnFailureListener { dropped(endpointId) }
    }

    /** A list that arrived a moment before the other phone's key check; used once the check passes. */
    private var pendingData: SyncEnvelope? = null

    private fun failAuth(endpointId: String) {
        main.removeCallbacks(heartbeat)
        client.disconnectFromEndpoint(endpointId)
        connectedId = null
        resetHandshake()
        retryLater()
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> onControl(endpointId, payload.asBytes() ?: return)
                Payload.Type.STREAM -> {
                    if (endpointId != connectedId) return
                    val stream = payload.asStream()?.asInputStream() ?: return
                    Thread {
                        val env = runCatching { SyncWire.decode(stream.readBytes()) }.getOrNull()
                        main.post {
                            when {
                                env == null || endpointId != connectedId -> Unit
                                // Messages can overtake each other; hold it until the key check is done.
                                !peerVerified -> pendingData = env
                                else -> onData(endpointId, env)
                            }
                        }
                    }.start()
                }
                else -> Unit
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.payloadId != dataSentPayload) return
            when (update.status) {
                // Didn't arrive: make sure the next change (or refresh) sends everything again.
                PayloadTransferUpdate.Status.FAILURE, PayloadTransferUpdate.Status.CANCELED -> {
                    lastSentFingerprint = null
                    dropped(endpointId)
                }
                else -> Unit
            }
        }
    }

    private fun onControl(endpointId: String, bytes: ByteArray) {
        val c = runCatching { json.decodeFromString(Control.serializer(), bytes.toString(Charsets.UTF_8)) }.getOrNull() ?: return
        val partner = PairStore.partner.value ?: return failAuth(endpointId)
        if (c.deviceId != partner.id) return failAuth(endpointId)
        val token = authToken ?: ByteArray(0)
        when (c.type) {
            "hello" -> {
                theirNonce = c.nonce ?: return failAuth(endpointId)
                val mine = nonceForThisConnection()
                sendControl(endpointId, Control("auth", PairStore.myId, mac = SyncWire.authMac(partner.key, token, mine, theirNonce!!, PairStore.myId)))
            }
            "auth" -> {
                val mine = myNonce ?: return failAuth(endpointId)
                val theirs = theirNonce ?: return failAuth(endpointId)
                val expected = SyncWire.authMac(partner.key, token, mine, theirs, partner.id)
                if (!SyncWire.macOk(expected, c.mac)) return failAuth(endpointId)
                peerVerified = true
                _state.value = AutoState.Connected(partner.name)
                main.removeCallbacks(heartbeat)
                main.postDelayed(heartbeat, 20_000L)
                pendingData?.let { pendingData = null; onData(endpointId, it) }
                sendData()
            }
            // The other phone saved what we sent.
            "got" -> if (peerVerified) PairStore.markSynced()
            "ping" -> Unit
        }
    }

    // ---- Swapping lists ---------------------------------------------------------------------

    /** Sends our whole list if the other phone might not have it yet. */
    private fun sendData() {
        val id = connectedId ?: return
        if (!peerVerified) return
        val data = repo.data.value
        val fp = SyncWire.fingerprint(data)
        if (fp == lastSentFingerprint) return
        lastSentFingerprint = fp
        val bytes = SyncWire.encode(SyncEnvelope(deviceId = PairStore.myId, name = android.os.Build.MODEL, data = data))
        val payload = Payload.fromStream(ByteArrayInputStream(bytes))
        dataSentPayload = payload.id
        client.sendPayload(id, payload).addOnFailureListener { lastSentFingerprint = null; dropped(id) }
    }

    private fun onData(endpointId: String, env: SyncEnvelope) {
        val partner = PairStore.partner.value ?: return
        if (env.deviceId != partner.id) return failAuth(endpointId)
        receiving = true
        val summary = try { repo.mergeIn(env.data) } finally { receiving = false }
        PairStore.markSynced()
        sendControl(endpointId, Control("got", PairStore.myId))
        _lastResult.value = SyncNote(
            partner.name, summary.added, summary.changed,
            if (summary.added == 0 && summary.changed == 0) "Up to date" else listOfNotNull(
                summary.added.takeIf { it > 0 }?.let { "$it new" },
                summary.changed.takeIf { it > 0 }?.let { "$it changed" },
            ).joinToString(", "),
        )
        // The other phone now has everything it sent us; we only reply if we have something extra.
        lastSentFingerprint = SyncWire.fingerprint(env.data)
        if (SyncWire.fingerprint(repo.data.value) != lastSentFingerprint) sendData()
    }

    /** True while a received list is being merged (so we don't echo it straight back). */
    @Volatile var receiving = false
        private set

    /** Something changed on this phone: send it across shortly (several quick edits go as one). */
    fun localChanged() {
        if (receiving) return
        main.removeCallbacks(sendSoon)
        main.postDelayed(sendSoon, 1_200L)
    }

    private val sendSoon = Runnable { sendData() }

    // ---- Checks -----------------------------------------------------------------------------

    private fun hasPermissions() = NearbySync.requiredPermissions().all {
        ContextCompat.checkSelfPermission(app, it) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("MissingPermission")
    private fun bluetoothOn(): Boolean = runCatching {
        val mgr = app.getSystemService(android.bluetooth.BluetoothManager::class.java)
        mgr?.adapter?.isEnabled ?: true
    }.getOrDefault(true)

    private val btWatcher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { refresh() }
    }

    init {
        runCatching {
            ContextCompat.registerReceiver(app, btWatcher, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    companion object {
        const val SERVICE_ID = "com.tickit.app.AUTOSYNC"
        private val STRATEGY = Strategy.P2P_POINT_TO_POINT
    }
}
