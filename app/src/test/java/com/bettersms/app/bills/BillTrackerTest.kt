package com.bettersms.app.bills

import com.bettersms.app.classify.BillEvent
import com.bettersms.app.classify.BillInfo
import com.bettersms.app.classify.BillKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class BillTrackerTest {
    private val zone = ZoneOffset.UTC
    private fun at(date: LocalDate, hour: Int = 10) = date.atTime(hour, 0).toInstant(zone).toEpochMilli()

    private var nextId = 1L
    private fun due(on: LocalDate, dueDate: LocalDate?, amount: Long? = 1_000_00, statement: Boolean = false, ref: String? = "4521", sender: String = "B:HDFCBK") =
        BillSignal(BillInfo(BillKind.CREDIT_CARD, BillEvent.DUE, ref, amount, null, dueDate, statement), sender, "HDFC Bank", nextId++, 7, "AX-HDFCBK-S", at(on))

    private fun paid(on: LocalDate, ref: String? = "4521", sender: String = "B:HDFCBK") =
        BillSignal(BillInfo(BillKind.CREDIT_CARD, BillEvent.PAYMENT, ref, 1_000_00, null, null, false), sender, "HDFC Bank", nextId++, 7, "AX-HDFCBK-S", at(on))

    private val dec15 = LocalDate.of(2026, 12, 15)
    private val jan5 = LocalDate.of(2027, 1, 5)

    @Test fun statementAndReminderAreOneBill() {
        val bills = BillTracker.derive(
            listOf(due(dec15, jan5, statement = true), due(LocalDate.of(2027, 1, 2), jan5, amount = null)),
            zone = zone,
        )
        assertEquals(1, bills.size)
        assertTrue(bills.single().statement)
        assertEquals(1_000_00L, bills.single().totalDue)
    }

    @Test fun paymentClosesBill() {
        val bills = BillTracker.derive(listOf(due(dec15, jan5), paid(LocalDate.of(2026, 12, 28))), zone = zone)
        val b = bills.single()
        assertEquals(BillStatus.PAID, b.status)
        assertTrue(b.paidAuto)
    }

    @Test fun paymentForOtherCardDoesNotCloseBill() {
        val bills = BillTracker.derive(listOf(due(dec15, jan5), paid(LocalDate.of(2026, 12, 28), ref = "9999")), zone = zone)
        assertEquals(BillStatus.UNPAID, bills.single().status)
    }

    @Test fun newerStatementSupersedesOldUnpaidOne() {
        val feb5 = LocalDate.of(2027, 2, 5)
        val bills = BillTracker.derive(listOf(due(dec15, jan5), due(LocalDate.of(2027, 1, 15), feb5)), zone = zone)
        assertEquals(BillStatus.SUPERSEDED, bills.first { it.dueDate == jan5 }.status)
        assertEquals(BillStatus.UNPAID, bills.first { it.dueDate == feb5 }.status)
    }

    @Test fun undatedStatementMergesIntoDatedReminder() {
        val bills = BillTracker.derive(
            listOf(due(dec15, null, statement = true), due(LocalDate.of(2026, 12, 30), jan5, amount = null)),
            zone = zone,
        )
        val b = bills.single()
        assertEquals(jan5, b.dueDate)
        assertTrue(b.statement)
        assertEquals(1_000_00L, b.totalDue)
    }

    @Test fun manualMarkWins() {
        val signals = listOf(due(dec15, jan5), paid(LocalDate.of(2026, 12, 28)))
        val id = BillTracker.derive(signals, zone = zone).single().id
        val bills = BillTracker.derive(signals, mapOf(id to BillMark(BillStatus.UNPAID, 0)), zone)
        assertEquals(BillStatus.UNPAID, bills.single().status)
    }

    @Test fun reminderSchedule() {
        val bill = BillTracker.derive(listOf(due(dec15, jan5)), zone = zone).single()
        fun on(d: LocalDate, notified: Set<Int> = emptySet()) = BillSchedule.pendingReminder(bill, d, notified)

        assertNull("8 days before: too early", on(jan5.minusDays(8)))
        assertEquals(7, on(jan5.minusDays(7)))
        assertNull("already sent the 7-day one", on(jan5.minusDays(5), setOf(7)))
        assertEquals(3, on(jan5.minusDays(3), setOf(7)))
        assertEquals(1, on(jan5.minusDays(1), setOf(7, 3)))
        assertEquals(0, on(jan5, setOf(7, 3, 1)))
        assertEquals(-1, on(jan5.plusDays(1), setOf(7, 3, 1, 0)))
        assertEquals(-3, on(jan5.plusDays(3), setOf(7, 3, 1, 0, -1)))
        assertNull("stop after 3 days overdue", on(jan5.plusDays(4), setOf(7, 3, 1, 0, -1)))
        assertEquals("missed days collapse into one reminder", 1, on(jan5.minusDays(1)))
    }

    @Test fun paidBillNeverReminds() {
        val bill = BillTracker.derive(listOf(due(dec15, jan5), paid(LocalDate.of(2026, 12, 28))), zone = zone).single()
        assertNull(BillSchedule.pendingReminder(bill, jan5, emptySet()))
    }

    @Test fun attentionList() {
        val bills = BillTracker.derive(
            listOf(due(dec15, jan5), due(dec15, LocalDate.of(2027, 3, 1), ref = "1111")),
            zone = zone,
        )
        val today = LocalDate.of(2027, 1, 2)
        val list = BillSchedule.attention(bills, today, zone)
        assertEquals(listOf(jan5), list.map { it.dueDate })
        assertEquals("Due in 3 days", BillSchedule.dueLabel(jan5, today))
        assertEquals("Overdue by 2 days", BillSchedule.dueLabel(jan5, jan5.plusDays(2)))
    }
}
