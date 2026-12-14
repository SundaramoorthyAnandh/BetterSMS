package com.bettersms.app.bills

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.bettersms.app.container
import com.bettersms.app.notify.Notifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Daily bill check at the user's reminder hour. Uses an inexact, doze-friendly alarm that is
 * re-armed after every run, after reboot and after time changes. Also runs as a catch-up
 * whenever an SMS arrives, in case the phone's battery saver skipped the alarm.
 */
object BillReminders {
    private const val TAG = "BillReminders"
    const val ACTION_CHECK = "com.bettersms.app.BILL_CHECK"
    const val ACTION_MARK_PAID = "com.bettersms.app.BILL_MARK_PAID"
    const val EXTRA_BILL_ID = "bill_id"

    /** No reminder notifications late at night. */
    private const val QUIET_FROM_HOUR = 22

    private val mutex = Mutex()

    /** Test hook for the current local time. */
    @VisibleForTesting
    internal var clock: () -> LocalDateTime = { LocalDateTime.now() }

    private fun checkIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 4201,
        Intent(context, BillActionReceiver::class.java).setAction(ACTION_CHECK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val settings = context.container().store.settings
        if (!settings.billReminders) {
            am.cancel(checkIntent(context))
            return
        }
        val now = clock()
        var next = now.toLocalDate().atTime(settings.billReminderHour.coerceIn(0, 23), 0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, checkIntent(context)) }
            .onFailure { Log.w(TAG, "Could not schedule bill check", it) }
    }

    /** Posts any reminders due today. Safe to call often; each reminder fires once. */
    suspend fun check(context: Context) = mutex.withLock {
        val c = context.container()
        val settings = c.store.settings
        if (!settings.billReminders) return@withLock
        val now = clock()
        if (now.hour < settings.billReminderHour || now.hour >= maxOf(QUIET_FROM_HOUR, settings.billReminderHour + 2)) return@withLock
        val today = now.toLocalDate()
        val data = c.store.data.value
        val fired = HashMap<String, Set<Int>>()
        for (bill in data.bills) {
            val notified = data.billNotified[bill.id].orEmpty()
            BillSchedule.pendingReminder(bill, today, notified) ?: continue
            Notifier.notifyBill(context, bill, today, settings, arrived = false)
            fired[bill.id] = notified + BillSchedule.reachedOffsets(bill.dueDate, today)
        }
        if (fired.isNotEmpty()) c.store.update { it.copy(billNotified = it.billNotified + fired) }
    }

    /** A bill SMS just arrived and was announced: don't repeat today's reminder for it. */
    fun markAnnounced(context: Context, bill: Bill, today: LocalDate) {
        val reached = BillSchedule.reachedOffsets(bill.dueDate, today)
        if (reached.isEmpty()) return
        context.container().store.update { d ->
            d.copy(billNotified = d.billNotified + (bill.id to d.billNotified[bill.id].orEmpty() + reached))
        }
    }

    fun isBatteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    internal fun runAsync(context: Context, receiver: BroadcastReceiver, block: suspend () -> Unit) {
        val pending = receiver.goAsync()
        context.container().appScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: Exception) {
                Log.e(TAG, "Bill job failed", e)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Our own alarm and notification buttons (not exported). */
class BillActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            BillReminders.ACTION_CHECK -> BillReminders.runAsync(app, this) {
                BillReminders.check(app)
                BillReminders.schedule(app)
            }
            BillReminders.ACTION_MARK_PAID -> {
                val id = intent.getStringExtra(BillReminders.EXTRA_BILL_ID) ?: return
                app.container().repo.markBill(id, BillStatus.PAID)
                Notifier.cancelBill(app, id)
            }
        }
    }
}

/** Re-arms the daily check after reboot, app update or clock changes (system broadcasts only). */
class BillSystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                val app = context.applicationContext
                BillReminders.runAsync(app, this) {
                    BillReminders.schedule(app)
                    BillReminders.check(app)
                }
            }
        }
    }
}
