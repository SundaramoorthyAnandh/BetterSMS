package com.bettersms.app.bills

import android.Manifest
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bettersms.app.BetterSmsApp
import com.bettersms.app.data.SmsRepository
import com.bettersms.app.data.SmsType
import com.bettersms.app.notify.Notifier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BillRemindersTest {
    private val app: BetterSmsApp get() = ApplicationProvider.getApplicationContext()
    private val repo get() = app.container.repo
    private val nm get() = shadowOf(app.getSystemService(NotificationManager::class.java))

    private val today = LocalDate.now()
    private val fmt = DateTimeFormatter.ofPattern("dd-MMM-yy", Locale.ENGLISH)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS, Manifest.permission.POST_NOTIFICATIONS)
        Thread.sleep(600)
    }

    private fun billNotifications() = nm.allNotifications.filter { it.channelId == Notifier.CH_BILLS }

    private fun statementDueIn(days: Long, id: Long = 1) = SmsRepository.RawSms(
        id, 3, "AX-HDFCBK-S",
        "Statement for HDFC Bank Credit Card ending 4521 has been generated. Total Amt Due: Rs.12,345.67 " +
            "Min Amt Due: Rs.620.00 Payment Due Date: ${fmt.format(today.plusDays(days)).uppercase()}.",
        today.minusDays(10).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        SmsType.INBOX, true,
    )

    private fun at(hour: Int) {
        BillReminders.clock = { LocalDateTime.of(today, java.time.LocalTime.of(hour, 5)) }
    }

    @Test
    fun billIsFoundAndStored() = runBlocking {
        repo.injectForTest(listOf(statementDueIn(3)))
        val bill = repo.state.value.bills.single()
        assertEquals("4521", bill.accountRef)
        assertEquals(1_234_567L, bill.totalDue)
        assertEquals(today.plusDays(3), bill.dueDate)
        assertTrue(bill.statement)
        assertEquals("stored for background reminders", bill.id, app.container.store.data.value.bills.single().id)
    }

    @Test
    fun reminderFiresOnceAtReminderHour() = runBlocking {
        repo.injectForTest(listOf(statementDueIn(3)))

        at(7) // before the 9 AM reminder time
        BillReminders.check(app)
        assertEquals(0, billNotifications().size)

        at(9)
        BillReminders.check(app)
        val n = billNotifications().single()
        assertTrue(n.extras.getString("android.title")!!.contains("due in 3 days"))

        app.getSystemService(NotificationManager::class.java).cancelAll()
        BillReminders.check(app)
        assertEquals("same reminder never repeats", 0, billNotifications().size)
    }

    @Test
    fun quietAtNight() = runBlocking {
        repo.injectForTest(listOf(statementDueIn(1)))
        at(23)
        BillReminders.check(app)
        assertEquals(0, billNotifications().size)
    }

    @Test
    fun markedPaidStopsReminders() = runBlocking {
        repo.injectForTest(listOf(statementDueIn(0)))
        val id = repo.state.value.bills.single().id
        repo.markBill(id, BillStatus.PAID)
        at(10)
        BillReminders.check(app)
        assertEquals(0, billNotifications().size)
    }

    @Test
    fun paymentSmsAutoClosesBill() = runBlocking {
        val payment = SmsRepository.RawSms(
            2, 3, "AX-HDFCBK-S",
            "Payment of Rs 12,345.67 has been received towards your HDFC Bank Credit Card ending 4521. Thank you.",
            System.currentTimeMillis() - 60_000, SmsType.INBOX, true,
        )
        repo.injectForTest(listOf(payment, statementDueIn(2)))
        val bill = repo.state.value.bills.single()
        assertEquals(BillStatus.PAID, bill.status)
        assertTrue(bill.paidAuto)
    }

    @Test
    fun turnedOffMeansNoReminders() = runBlocking {
        app.container.store.updateSettings { it.copy(billReminders = false) }
        repo.injectForTest(listOf(statementDueIn(1)))
        at(10)
        BillReminders.check(app)
        assertEquals(0, billNotifications().size)
    }
}
