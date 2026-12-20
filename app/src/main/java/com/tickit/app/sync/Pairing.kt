package com.tickit.app.sync

import android.content.Context
import android.content.SharedPreferences
import com.tickit.app.data.TodoData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** The phone this one is paired with for automatic syncing. */
data class Partner(val id: String, val name: String, val key: String)

/**
 * Remembers this phone's own id and the phone it is paired with.
 * Pairing happens once, the first time two phones sync with the 4-digit code.
 */
object PairStore {
    private lateinit var prefs: SharedPreferences
    private val _partner = MutableStateFlow<Partner?>(null)
    val partner: StateFlow<Partner?> = _partner.asStateFlow()
    private val _autoSync = MutableStateFlow(true)
    val autoSync: StateFlow<Boolean> = _autoSync.asStateFlow()
    private val _background = MutableStateFlow(true)
    val background: StateFlow<Boolean> = _background.asStateFlow()
    private val _lastSync = MutableStateFlow(0L)
    val lastSync: StateFlow<Long> = _lastSync.asStateFlow()

    /** Stable random id for this phone (not tied to anything personal). */
    var myId: String = ""
        private set

    fun load(context: Context) {
        prefs = context.getSharedPreferences("tickit_sync", Context.MODE_PRIVATE)
        myId = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().replace("-", "").take(16).also {
            prefs.edit().putString("device_id", it).apply()
        }
        val id = prefs.getString("partner_id", null)
        val key = prefs.getString("pair_key", null)
        _partner.value = if (id != null && key != null) Partner(id, prefs.getString("partner_name", "the other phone")!!, key) else null
        _autoSync.value = prefs.getBoolean("auto_sync", true)
        _background.value = prefs.getBoolean("background_sync", true)
        _lastSync.value = prefs.getLong("last_sync", 0L)
    }

    /** For tests and screenshots. */
    fun loadForPreview(me: String, partner: Partner?, last: Long = 0L) {
        myId = me; _partner.value = partner; _lastSync.value = last
    }

    fun pair(p: Partner) {
        prefs.edit().putString("partner_id", p.id).putString("partner_name", p.name).putString("pair_key", p.key).apply()
        _partner.value = p
    }

    fun unpair() {
        prefs.edit().remove("partner_id").remove("partner_name").remove("pair_key").apply()
        _partner.value = null
    }

    fun setAutoSync(on: Boolean) { prefs.edit().putBoolean("auto_sync", on).apply(); _autoSync.value = on }
    fun setBackground(on: Boolean) { prefs.edit().putBoolean("background_sync", on).apply(); _background.value = on }
    fun markSynced(at: Long = System.currentTimeMillis()) {
        if (::prefs.isInitialized) prefs.edit().putLong("last_sync", at).apply()
        _lastSync.value = at
    }

    fun newKey(): String {
        val b = ByteArray(16); SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }
}

/** What the phones send each other: who is sending, and their whole list. */
@Serializable
data class SyncEnvelope(
    val v: Int = 2,
    val deviceId: String,
    val name: String,
    /** First (code-confirmed) sync only: this phone's suggested pairing key. */
    val pairKey: String? = null,
    val data: TodoData,
)

object SyncWire {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(e: SyncEnvelope): ByteArray = json.encodeToString(SyncEnvelope.serializer(), e).toByteArray(Charsets.UTF_8)

    /** Reads an envelope, or a bare list sent by an older version of the app. */
    fun decode(bytes: ByteArray): SyncEnvelope? {
        val text = bytes.toString(Charsets.UTF_8)
        val obj: JsonObject = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return null
        return if ("data" in obj) runCatching { json.decodeFromString(SyncEnvelope.serializer(), text) }.getOrNull()
        else runCatching { SyncEnvelope(v = 1, deviceId = "", name = "", data = json.decodeFromString(TodoData.serializer(), text)) }.getOrNull()
    }

    /**
     * Challenge-response for automatic syncs. Each phone proves it knows the pairing key, tied to
     * this exact connection (Nearby's auth token) and both phones' fresh random nonces, so it
     * can't be replayed or relayed.
     */
    fun authMac(key: String, token: ByteArray, nonceA: String, nonceB: String, fromId: String): String {
        val (lo, hi) = if (nonceA < nonceB) nonceA to nonceB else nonceB to nonceA
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
        mac.update("TK1".toByteArray()); mac.update(token)
        mac.update(lo.toByteArray()); mac.update(hi.toByteArray()); mac.update(fromId.toByteArray())
        return mac.doFinal().joinToString("") { "%02x".format(it) }
    }

    fun macOk(expected: String, given: String?): Boolean =
        given != null && MessageDigest.isEqual(expected.toByteArray(), given.toByteArray())

    fun nonce(): String = PairStore.newKey()

    /** Both phones pick the same key: the one suggested by the phone with the smaller id. */
    fun agreedKey(myId: String, myKey: String, theirId: String, theirKey: String): String = if (myId < theirId) myKey else theirKey

    /** Same tasks and lists at the same versions? Then there is nothing new to send back. */
    fun fingerprint(d: TodoData): Set<String> =
        d.tasks.map { "t:${it.id}:${it.updatedAt}:${it.toString().hashCode()}" }.toSet() +
            d.lists.map { "l:${it.id}:${it.updatedAt}:${it.toString().hashCode()}" }.toSet()
}
