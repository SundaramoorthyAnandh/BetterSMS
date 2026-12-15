package com.bettersms.app.data

import android.content.Context
import android.os.Build
import android.security.keystore.KeyInfo
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import com.bettersms.app.bills.Bill
import com.bettersms.app.bills.BillMark
import com.bettersms.app.bills.BillStatus
import com.bettersms.app.classify.BillKind
import com.bettersms.app.classify.Category
import com.bettersms.app.sms.SimChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.time.LocalDate
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

data class AppSettings(
    val onboardingDone: Boolean = false,
    val appLockEnabled: Boolean = false,
    /** 0 = lock as soon as the app leaves the screen. */
    val lockTimeoutSec: Int = 0,
    val blockScreenshots: Boolean = true,
    val hideNotificationContent: Boolean = false,
    val otpAutoCopy: Boolean = false,
    /** 0 = never clear. */
    val clipboardClearSec: Int = 60,
    /** 0 = never delete. Requires default SMS app. */
    val otpAutoDeleteHours: Int = 0,
    val scamProtection: Boolean = true,
    val linkWarnings: Boolean = true,
    val notifySpam: Boolean = false,
    /** Index into ui.theme.Accent (0 = blue). */
    val accentColor: Int = 0,
    /** Index into ui.theme.AppFont (1 = Inter). */
    val fontChoice: Int = 1,
    /** SimChoice.ASK, SimChoice.PHONE_DEFAULT, or a subscription id. */
    val sendSim: Int = SimChoice.ASK,
    val billReminders: Boolean = true,
    /** Hour of day (0-23) bill reminders go out. */
    val billReminderHour: Int = 9,
)

data class StoreData(
    val settings: AppSettings = AppSettings(),
    /** Sender keys (see SenderAnalyzer.key). */
    val blocked: Set<String> = emptySet(),
    /** Sender key -> user chosen category. */
    val overrides: Map<String, Category> = emptyMap(),
    /** "t:<threadId>" or sender key -> epoch ms when last read inside BetterSMS. */
    val readMarks: Map<String, Long> = emptyMap(),
    /** Sent messages not yet confirmed in the system SMS store, newest last. */
    val outgoing: List<OutgoingRecord> = emptyList(),
    /** Bills found in SMS, so reminders work even before the inbox is loaded. */
    val bills: List<Bill> = emptyList(),
    /** User's "paid" / "not paid" / "dismiss" choices, by bill id. */
    val billMarks: Map<String, BillMark> = emptyMap(),
    /** Reminder offsets (days before due) already notified, by bill id. */
    val billNotified: Map<String, Set<Int>> = emptyMap(),
    /** Day (ISO) the bills pop-up was last shown. */
    val billPopupDay: String? = null,
)

/**
 * Small encrypted key-value store. The whole document is AES-256-GCM encrypted with a
 * non-exportable key that lives in the Android Keystore (hardware-backed on most phones),
 * and the file is kept in no-backup storage.
 */
class SecureStore(context: Context) {
    private val file = File(context.noBackupFilesDir, "secure_store.bin")
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "secure-store").apply { isDaemon = true } }
    private val _data = MutableStateFlow(readOrDefault())
    val data: StateFlow<StoreData> = _data.asStateFlow()

    val settings: AppSettings get() = _data.value.settings

    @Synchronized
    fun update(block: (StoreData) -> StoreData) {
        val current = _data.value
        val next = block(current)
        if (next == current) return
        _data.value = next
        writer.execute { write(next) }
    }

    fun updateSettings(block: (AppSettings) -> AppSettings) = update { it.copy(settings = block(it.settings)) }

    /** Deletes everything BetterSMS stores (not the SMS themselves). */
    @Synchronized
    fun wipe() {
        _data.value = StoreData()
        writer.execute {
            file.delete()
            KeystoreCipher.deleteKey()
        }
    }

    fun isHardwareBacked(): Boolean = KeystoreCipher.isHardwareBacked()

    private fun readOrDefault(): StoreData {
        if (!file.exists()) return StoreData()
        return try {
            val json = String(KeystoreCipher.decrypt(file.readBytes()), Charsets.UTF_8)
            fromJson(JSONObject(json))
        } catch (e: Exception) {
            Log.w(TAG, "Secure store unreadable, resetting", e)
            file.delete()
            StoreData()
        }
    }

    private fun write(data: StoreData) {
        try {
            val bytes = KeystoreCipher.encrypt(toJson(data).toString().toByteArray(Charsets.UTF_8))
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist secure store", e)
        }
    }

    private fun toJson(d: StoreData) = JSONObject().apply {
        val s = d.settings
        put("settings", JSONObject().apply {
            put("onboardingDone", s.onboardingDone)
            put("appLockEnabled", s.appLockEnabled)
            put("lockTimeoutSec", s.lockTimeoutSec)
            put("blockScreenshots", s.blockScreenshots)
            put("hideNotificationContent", s.hideNotificationContent)
            put("otpAutoCopy", s.otpAutoCopy)
            put("clipboardClearSec", s.clipboardClearSec)
            put("otpAutoDeleteHours", s.otpAutoDeleteHours)
            put("scamProtection", s.scamProtection)
            put("linkWarnings", s.linkWarnings)
            put("notifySpam", s.notifySpam)
            put("accentColor", s.accentColor)
            put("fontChoice", s.fontChoice)
            put("sendSim", s.sendSim)
            put("billReminders", s.billReminders)
            put("billReminderHour", s.billReminderHour)
        })
        put("bills", JSONArray().apply { d.bills.forEach { put(billToJson(it)) } })
        put("billMarks", JSONObject().apply {
            d.billMarks.forEach { (k, m) -> put(k, JSONObject().put("status", m.status.name).put("at", m.at)) }
        })
        put("billNotified", JSONObject().apply { d.billNotified.forEach { (k, v) -> put(k, JSONArray(v.toList())) } })
        d.billPopupDay?.let { put("billPopupDay", it) }
        put("blocked", JSONArray(d.blocked.toList()))
        put("overrides", JSONObject().apply { d.overrides.forEach { (k, v) -> put(k, v.name) } })
        put("readMarks", JSONObject().apply { d.readMarks.forEach { (k, v) -> put(k, v) } })
        put("outgoing", JSONArray().apply {
            d.outgoing.forEach { r ->
                put(JSONObject().apply {
                    put("id", r.id)
                    put("address", r.address)
                    put("body", r.body)
                    put("date", r.date)
                    put("subId", r.subId)
                    put("status", r.status)
                })
            }
        })
    }

    private fun fromJson(o: JSONObject): StoreData {
        val d = AppSettings()
        val s = o.optJSONObject("settings") ?: JSONObject()
        val settings = AppSettings(
            onboardingDone = s.optBoolean("onboardingDone", d.onboardingDone),
            appLockEnabled = s.optBoolean("appLockEnabled", d.appLockEnabled),
            lockTimeoutSec = s.optInt("lockTimeoutSec", d.lockTimeoutSec),
            blockScreenshots = s.optBoolean("blockScreenshots", d.blockScreenshots),
            hideNotificationContent = s.optBoolean("hideNotificationContent", d.hideNotificationContent),
            otpAutoCopy = s.optBoolean("otpAutoCopy", d.otpAutoCopy),
            clipboardClearSec = s.optInt("clipboardClearSec", d.clipboardClearSec),
            otpAutoDeleteHours = s.optInt("otpAutoDeleteHours", d.otpAutoDeleteHours),
            scamProtection = s.optBoolean("scamProtection", d.scamProtection),
            linkWarnings = s.optBoolean("linkWarnings", d.linkWarnings),
            notifySpam = s.optBoolean("notifySpam", d.notifySpam),
            accentColor = s.optInt("accentColor", d.accentColor),
            fontChoice = s.optInt("fontChoice", d.fontChoice),
            sendSim = s.optInt("sendSim", d.sendSim),
            billReminders = s.optBoolean("billReminders", d.billReminders),
            billReminderHour = s.optInt("billReminderHour", d.billReminderHour),
        )
        val blocked = buildSet {
            val arr = o.optJSONArray("blocked") ?: JSONArray()
            for (i in 0 until arr.length()) add(arr.getString(i))
        }
        val overrides = buildMap {
            val obj = o.optJSONObject("overrides") ?: JSONObject()
            obj.keys().forEach { k ->
                runCatching { Category.valueOf(obj.getString(k)) }.getOrNull()?.let { put(k, it) }
            }
        }
        val readMarks = buildMap {
            val obj = o.optJSONObject("readMarks") ?: JSONObject()
            obj.keys().forEach { k -> put(k, obj.optLong(k)) }
        }
        val outgoing = buildList {
            val arr = o.optJSONArray("outgoing") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                add(
                    OutgoingRecord(
                        id = r.optLong("id"),
                        address = r.optString("address"),
                        body = r.optString("body"),
                        date = r.optLong("date"),
                        subId = r.optInt("subId", -1),
                        status = r.optInt("status", SmsType.SENT),
                    ),
                )
            }
        }
        val bills = buildList {
            val arr = o.optJSONArray("bills") ?: JSONArray()
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { j -> runCatching { billFromJson(j) }.getOrNull()?.let(::add) }
        }
        val billMarks = buildMap {
            val obj = o.optJSONObject("billMarks") ?: JSONObject()
            obj.keys().forEach { k ->
                val m = obj.optJSONObject(k) ?: return@forEach
                runCatching { BillStatus.valueOf(m.getString("status")) }.getOrNull()?.let { put(k, BillMark(it, m.optLong("at"))) }
            }
        }
        val billNotified = buildMap {
            val obj = o.optJSONObject("billNotified") ?: JSONObject()
            obj.keys().forEach { k ->
                val arr = obj.optJSONArray(k) ?: return@forEach
                put(k, (0 until arr.length()).map { arr.getInt(it) }.toSet())
            }
        }
        return StoreData(
            settings, blocked, overrides, readMarks, outgoing,
            bills, billMarks, billNotified, o.optString("billPopupDay").ifEmpty { null },
        )
    }

    private fun billToJson(b: Bill) = JSONObject().apply {
        put("id", b.id)
        put("key", b.key)
        put("kind", b.kind.name)
        put("issuer", b.issuer)
        b.accountRef?.let { put("accountRef", it) }
        b.totalDue?.let { put("totalDue", it) }
        b.minDue?.let { put("minDue", it) }
        b.dueDate?.let { put("dueDate", it.toString()) }
        put("statement", b.statement)
        put("messageId", b.messageId)
        put("threadId", b.threadId)
        put("address", b.address)
        put("receivedAt", b.receivedAt)
        b.paidAt?.let { put("paidAt", it) }
        b.paidAmount?.let { put("paidAmount", it) }
        put("paidAuto", b.paidAuto)
        put("status", b.status.name)
    }

    private fun billFromJson(j: JSONObject) = Bill(
        id = j.getString("id"),
        key = j.getString("key"),
        kind = BillKind.valueOf(j.getString("kind")),
        issuer = j.optString("issuer"),
        accountRef = j.optString("accountRef").ifEmpty { null },
        totalDue = if (j.has("totalDue")) j.getLong("totalDue") else null,
        minDue = if (j.has("minDue")) j.getLong("minDue") else null,
        dueDate = j.optString("dueDate").ifEmpty { null }?.let(LocalDate::parse),
        statement = j.optBoolean("statement"),
        messageId = j.optLong("messageId"),
        threadId = j.optLong("threadId"),
        address = j.optString("address"),
        receivedAt = j.optLong("receivedAt"),
        paidAt = if (j.has("paidAt")) j.getLong("paidAt") else null,
        paidAmount = if (j.has("paidAmount")) j.getLong("paidAmount") else null,
        paidAuto = j.optBoolean("paidAuto"),
        status = BillStatus.valueOf(j.optString("status", BillStatus.UNPAID.name)),
    )

    private companion object {
        const val TAG = "SecureStore"
    }
}

internal object KeystoreCipher {
    private const val ALIAS = "bettersms_store_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val VERSION: Byte = 1

    private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    @Synchronized
    private fun key(): SecretKey {
        (keyStore().getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain)
        return byteArrayOf(VERSION, iv.size.toByte()) + iv + ct
    }

    fun decrypt(blob: ByteArray): ByteArray {
        require(blob.size > 2 && blob[0] == VERSION) { "Unknown store format" }
        val ivLen = blob[1].toInt()
        val iv = blob.copyOfRange(2, 2 + ivLen)
        val ct = blob.copyOfRange(2 + ivLen, blob.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    fun deleteKey() {
        runCatching { keyStore().deleteEntry(ALIAS) }
    }

    fun isHardwareBacked(): Boolean = runCatching {
        val k = key()
        val info = SecretKeyFactory.getInstance(k.algorithm, "AndroidKeyStore").getKeySpec(k, KeyInfo::class.java) as KeyInfo
        if (Build.VERSION.SDK_INT >= 31) {
            info.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
                info.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
        } else {
            @Suppress("DEPRECATION")
            info.isInsideSecureHardware
        }
    }.getOrDefault(false)
}
