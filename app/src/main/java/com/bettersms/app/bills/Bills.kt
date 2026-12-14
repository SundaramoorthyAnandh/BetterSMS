package com.bettersms.app.bills

import com.bettersms.app.classify.BillEvent
import com.bettersms.app.classify.BillInfo
import com.bettersms.app.classify.BillKind
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class BillStatus { UNPAID, PAID, DISMISSED, SUPERSEDED }

/** The user's own choice for a bill; wins over automatic detection. */
data class BillMark(val status: BillStatus, val at: Long)

data class Bill(
    val id: String,
    /** Same card/account from the same sender across months. */
    val key: String,
    val kind: BillKind,
    val issuer: String,
    val accountRef: String?,
    /** Paise. */
    val totalDue: Long?,
    val minDue: Long?,
    val dueDate: LocalDate?,
    val statement: Boolean,
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val receivedAt: Long,
    val paidAt: Long? = null,
    val paidAmount: Long? = null,
    val paidAuto: Boolean = false,
    val status: BillStatus = BillStatus.UNPAID,
) {
    val isOpen: Boolean get() = status == BillStatus.UNPAID
}

/** One bill-related SMS, as fed to [BillTracker.derive]. */
data class BillSignal(
    val info: BillInfo,
    val senderKey: String,
    val issuer: String,
    val messageId: Long,
    val threadId: Long,
    val address: String,
    val receivedAt: Long,
)

/**
 * Turns bill SMS into a list of bills: merges duplicates (statement + reminders for the same
 * due date), closes old bills when a newer statement arrives, and marks bills paid when a
 * payment SMS for the same card/account shows up.
 */
object BillTracker {
    private const val DAY = 86_400_000L

    fun keyOf(senderKey: String, info: BillInfo): String = "$senderKey|${info.kind.name}|${info.accountRef.orEmpty()}"

    fun idOf(key: String, info: BillInfo, receivedOn: LocalDate): String =
        "$key|" + (info.dueDate?.toString() ?: "s$receivedOn")

    fun derive(
        signals: List<BillSignal>,
        marks: Map<String, BillMark> = emptyMap(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Bill> {
        val bills = LinkedHashMap<String, Bill>()
        for (s in signals.sortedBy { it.receivedAt }) {
            val receivedOn = Instant.ofEpochMilli(s.receivedAt).atZone(zone).toLocalDate()
            when (s.info.event) {
                BillEvent.DUE -> addBill(bills, s, receivedOn)
                BillEvent.PAYMENT -> applyPayment(bills, s)
            }
        }
        return bills.values
            .map { b ->
                val mark = marks[b.id] ?: return@map b
                when (mark.status) {
                    BillStatus.PAID -> b.copy(status = BillStatus.PAID, paidAt = b.paidAt ?: mark.at, paidAuto = false)
                    BillStatus.UNPAID -> b.copy(status = BillStatus.UNPAID)
                    else -> b.copy(status = mark.status)
                }
            }
            .sortedWith(compareBy<Bill> { it.dueDate ?: LocalDate.MAX }.thenByDescending { it.receivedAt })
    }

    private fun addBill(bills: LinkedHashMap<String, Bill>, s: BillSignal, receivedOn: LocalDate) {
        val info = s.info
        val key = keyOf(s.senderKey, info)
        val id = idOf(key, info, receivedOn)

        val existing = bills[id]
        if (existing != null) {
            // Same bill mentioned again (statement then reminders): fill in what we learn.
            bills[id] = existing.copy(
                totalDue = existing.totalDue ?: info.amount,
                minDue = existing.minDue ?: info.minDue,
                statement = existing.statement || info.statement,
            )
            return
        }

        var bill = Bill(
            id = id, key = key, kind = info.kind, issuer = s.issuer, accountRef = info.accountRef,
            totalDue = info.amount, minDue = info.minDue, dueDate = info.dueDate, statement = info.statement,
            messageId = s.messageId, threadId = s.threadId, address = s.address, receivedAt = s.receivedAt,
        )

        if (info.dueDate != null) {
            // A statement without a due date followed by a reminder with one is the same bill.
            val undated = bills.values.firstOrNull {
                it.key == key && it.dueDate == null && it.isOpen && s.receivedAt - it.receivedAt in 0..35 * DAY
            }
            if (undated != null) {
                bills.remove(undated.id)
                bill = bill.copy(
                    totalDue = bill.totalDue ?: undated.totalDue,
                    minDue = bill.minDue ?: undated.minDue,
                    statement = true,
                    messageId = undated.messageId,
                    receivedAt = undated.receivedAt,
                )
            }
            // A newer bill for the same card/account replaces older ones that were never closed.
            bills.values.filter { it.key == key && it.isOpen && it.dueDate != null && it.dueDate < info.dueDate }
                .forEach { bills[it.id] = it.copy(status = BillStatus.SUPERSEDED) }
        }
        bills[id] = bill
    }

    /** Whether payment [s] settles open bill [b]: same card/account, sent after the bill arrived. */
    fun paymentMatches(b: Bill, s: BillSignal): Boolean {
        val info = s.info
        if (!b.isOpen || b.receivedAt > s.receivedAt || b.kind != info.kind) return false
        val sameSender = b.key.startsWith(s.senderKey + "|")
        val sameAccount = info.accountRef != null && b.accountRef == info.accountRef
        val accountsAgree = info.accountRef == null || b.accountRef == null || b.accountRef == info.accountRef
        if (!((sameSender && accountsAgree) || sameAccount)) return false
        return b.dueDate == null || s.receivedAt <= b.dueDate.toEpochDay() * DAY + 45 * DAY
    }

    private fun applyPayment(bills: LinkedHashMap<String, Bill>, s: BillSignal) {
        val info = s.info
        val target = bills.values
            .filter { paymentMatches(it, s) }
            .maxByOrNull { it.receivedAt }
            ?: return
        bills[target.id] = target.copy(
            status = BillStatus.PAID, paidAt = s.receivedAt, paidAmount = info.amount, paidAuto = true,
        )
    }
}

/** When to remind and what the app-open pop-up shows. */
object BillSchedule {
    /** Days before the due date (negative = overdue). */
    val OFFSETS = listOf(7, 3, 1, 0, -1, -3)

    /** How long after a statement without a due date it still needs attention. */
    private const val UNDATED_DAYS = 7L
    /** How long an unpaid bill keeps showing after its due date. */
    private const val OVERDUE_DAYS = 7L
    /** How far ahead a bill starts needing attention. */
    private const val LOOKAHEAD_DAYS = 7L

    fun daysLeft(due: LocalDate, today: LocalDate): Int = ChronoUnit.DAYS.between(today, due).toInt()

    /** The reminder that should fire today for [bill], or null if none is due or it already fired. */
    fun pendingReminder(bill: Bill, today: LocalDate, notified: Set<Int>): Int? {
        if (!bill.isOpen) return null
        val due = bill.dueDate ?: return null
        val left = daysLeft(due, today)
        if (left > OFFSETS.first() || left < OFFSETS.last()) return null
        val current = OFFSETS.filter { left <= it }.minOrNull() ?: return null
        return current.takeUnless { it in notified }
    }

    /** Offsets already reached on [today], so a bill that just arrived doesn't repeat them. */
    fun reachedOffsets(due: LocalDate?, today: LocalDate): Set<Int> {
        due ?: return emptySet()
        val left = daysLeft(due, today)
        return OFFSETS.filter { left <= it }.toSet()
    }

    /** Unpaid bills that need the user's attention now, most urgent first. */
    fun attention(bills: List<Bill>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Bill> =
        bills.filter { b ->
            if (!b.isOpen) return@filter false
            val due = b.dueDate
            if (due == null) {
                val received = Instant.ofEpochMilli(b.receivedAt).atZone(zone).toLocalDate()
                ChronoUnit.DAYS.between(received, today) <= UNDATED_DAYS
            } else {
                val left = daysLeft(due, today)
                left <= LOOKAHEAD_DAYS && left >= -OVERDUE_DAYS
            }
        }.sortedBy { it.dueDate ?: LocalDate.MAX }

    /** Open bills still ahead or recently due, for the Bills screen. */
    fun upcoming(bills: List<Bill>, today: LocalDate): List<Bill> =
        bills.filter { it.isOpen && (it.dueDate == null || daysLeft(it.dueDate, today) >= -OVERDUE_DAYS) }
            .sortedBy { it.dueDate ?: LocalDate.MAX }

    fun dueLabel(due: LocalDate?, today: LocalDate): String {
        due ?: return "No due date"
        return when (val left = daysLeft(due, today)) {
            0 -> "Due today"
            1 -> "Due tomorrow"
            -1 -> "Overdue by 1 day"
            else -> if (left > 0) "Due in $left days" else "Overdue by ${-left} days"
        }
    }
}
