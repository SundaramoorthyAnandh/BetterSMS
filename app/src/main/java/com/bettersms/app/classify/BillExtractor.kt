package com.bettersms.app.classify

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class BillKind(val label: String) {
    CREDIT_CARD("Credit card"),
    LOAN_EMI("Loan / EMI"),
    INSURANCE("Insurance"),
    UTILITY("Utility"),
    MOBILE("Mobile"),
}

enum class BillEvent {
    /** A bill or statement with an amount and/or due date. */
    DUE,
    /** "Payment received", "EMI paid", "recharge successful". */
    PAYMENT,
}

data class BillInfo(
    val kind: BillKind,
    val event: BillEvent,
    /** Last 4 digits of the card, loan, policy, consumer or phone number, if stated. */
    val accountRef: String?,
    /** In paise. For PAYMENT events this is the amount paid. */
    val amount: Long?,
    /** Minimum amount due, in paise (credit cards). */
    val minDue: Long?,
    val dueDate: LocalDate?,
    /** "Your statement has been generated". */
    val statement: Boolean,
)

/**
 * Finds bills, due dates and payments in SMS from banks, card issuers, lenders, insurers,
 * utilities and mobile operators. Pure Kotlin so it can be unit-tested.
 */
object BillExtractor {
    private val IC = RegexOption.IGNORE_CASE
    private fun rx(p: String) = Regex(p, IC)

    private val creditCard = rx("credit ?card|\\bcc\\b|card (?:no\\.? )?(?:ending|xx|\\*\\*)|card a/c|\\bcard\\b.{0,40}\\b(?:statement|total (?:amount|amt) due|min(?:imum)? (?:amount|amt) due)|(?:total|min(?:imum)?) (?:amount|amt) due|\\bTAD\\b|\\bMAD\\b")
    private val loan = rx("\\bemi\\b|\\bloan\\b|instal+ment|\\bnach\\b|pay ?later|\\bbnpl\\b|\\bsimpl\\b|lazypay")
    private val insurance = rx("insurance|\\bpremium\\b|\\bpolicy\\b")
    private val utility = rx("electricity|\\bpower\\b|bescom|tneb|tangedco|msedcl|mseb|bses|tata power|adani electricity|cesc|kseb|\\bgas\\b|\\bwater\\b|broadband|fib(?:er|re)|\\bdth\\b|tata play|xstream|act fibernet|\\bconsumer (?:no|number)|\\bca no")
    private val mobile = rx("postpaid|mobile bill|recharge|\\bplan\\b|\\bpack\\b|validity|prepaid|\\bdata\\b")

    private val payment = rx(
        "(?:payment|amount) (?:of )?(?:rs\\.?|inr|₹)?\\s?[0-9,.]*\\s?(?:has been |is |was )?(?:received|credited|successful|processed|realised|realized)|" +
            "(?:received|thank you for)(?: (?:your|the))? payment|thank you for (?:paying|the payment)|" +
            "paid successfully|successfully paid|payment (?:is )?successful|" +
            "\\bemi\\b.{0,60}\\b(?:debited|deducted|paid|received|collected)\\b|" +
            "premium.{0,40}\\b(?:received|paid)\\b|" +
            "recharge(?: of (?:rs\\.?|inr|₹)\\s?[0-9,.]+)? (?:is |was |has been )?successful|" +
            "(?:rs\\.?|inr|₹)\\s?[0-9,.]+ (?:has been |is )?(?:credited|received) (?:to|towards|on|for) (?:your )?(?:credit )?card",
    )
    // Wording that means money is still owed, so "payment" words around it are not a receipt.
    private val stillDue = rx("payment due|is due|due on|due by|due date|pay now|pay by|pay before|overdue|unpaid|not received|failed|declined|bounced|insufficient")

    private val dueKeyword = rx(
        "due date|date of payment|due on|due by|is due|are due|falls due|payable (?:on|by|before)|pay by|pay before|" +
            "last date|expires? on|expiring on|will expire|valid till|valid upto|valid up to|validity ends|ends on|" +
            "debited on|auto-?debit(?:ed)? on|presented on|\\bdue\\b",
    )
    private val strongBill = rx(
        "due date|due on|due by|is due|are due|payable|pay by|pay before|last date|expires? on|expiring on|will expire|" +
            "valid till|valid upto|validity ends|amount due|amt due|total due|bill amount|bill of|\\bbill\\b.{0,30}(?:rs\\.?|inr|₹)|" +
            "statement|outstanding|\\bemi\\b.{0,40}(?:rs\\.?|inr|₹)|premium (?:of|amount)",
    )
    private val statementGenerated = rx("statement (?:has been |is |was )?(?:generated|ready|sent|e-?mailed)|statement for|statement dated|e-?statement|statement of your|statement period")
    private val refund = rx("refund|reversal|reversed|cashback|chargeback")
    private val promo = rx("cashback|% off|\\boffer\\b|discount|\\bwin\\b|coupon|\\bdeal\\b|lowest|limited period|apply now|pre-?approved|upgrade|eligible for")

    private val amountRx = Regex("(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", IC)
    private val totalRx = Regex(
        "(?:total (?:amount|amt|amnt)? ?due|total due|\\bTAD\\b|total outstanding|outstanding(?: amount| amt)?|bill amount|amount due|amt due|amount payable|" +
            "bill of|bill for|premium of|premium amount|emi of|emi amount|due amount|for an amount of)[^0-9₹]{0,20}?(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        IC,
    )
    private val minRx = Regex(
        "(?:min(?:imum)? ?(?:amount|amt|amnt)? ?due|\\bMAD\\b|min(?:imum)? payable)[^0-9₹]{0,20}?(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        IC,
    )
    private val accountRx = Regex(
        "(?:x{2,}|\\*{2,}|ending(?: with| in)?|card no\\.?|a/c(?: no\\.?)?|acct|account(?: no\\.?| number)?|loan(?: a/c| account| no\\.?)?|" +
            "consumer(?: no\\.?| number)?|\\bca no\\.?|policy(?: no\\.?| number)?|mobile(?: no\\.?| number)?|for)\\s*[:#.-]?\\s*(?:x+|\\*+)?([0-9]{4,})",
        IC,
    )

    fun extract(body: String, sender: SenderInfo, receivedOn: LocalDate): BillInfo? {
        // Bills come from registered business senders; scams usually come from phone numbers.
        if (!sender.isBusiness || sender.dltTag == DltTag.PROMOTIONAL) return null
        val kind = kindOf(body) ?: return null
        val paymentMatch = payment.find(body)
        val isPayment = paymentMatch != null &&
            !refund.containsMatchIn(body) &&
            !stillDue.containsMatchIn(body.substring(0, paymentMatch.range.first))
        if (isPayment) {
            val amount = amountRx.find(body)?.groupValues?.get(1)?.let(::toPaise)
            return BillInfo(kind, BillEvent.PAYMENT, accountRefOf(body), amount, null, null, statement = false)
        }

        val isStatement = statementGenerated.containsMatchIn(body)
        if (!strongBill.containsMatchIn(body) && !isStatement) return null
        // Marketing with a "last date" (sales, loan offers) is not a bill.
        if (promo.containsMatchIn(body) && totalRx.find(body) == null) return null

        val due = dueDateOf(body, receivedOn)
        val total = totalRx.find(body)?.groupValues?.get(1)?.let(::toPaise)
            ?: amountRx.find(body)?.groupValues?.get(1)?.let(::toPaise)
        val min = minRx.find(body)?.groupValues?.get(1)?.let(::toPaise)

        // Need at least a due date, or a statement with an amount, to be useful.
        if (due == null && !(isStatement && total != null)) return null
        return BillInfo(kind, BillEvent.DUE, accountRefOf(body), total, min, due, isStatement)
    }

    fun kindOf(body: String): BillKind? = when {
        creditCard.containsMatchIn(body) -> BillKind.CREDIT_CARD
        loan.containsMatchIn(body) -> BillKind.LOAN_EMI
        insurance.containsMatchIn(body) -> BillKind.INSURANCE
        utility.containsMatchIn(body) -> BillKind.UTILITY
        mobile.containsMatchIn(body) -> BillKind.MOBILE
        else -> null
    }

    fun accountRefOf(body: String): String? =
        accountRx.findAll(body).map { it.groupValues[1] }.firstOrNull { it.length in 4..20 }?.takeLast(4)

    fun toPaise(s: String): Long? {
        val clean = s.replace(",", "").trimEnd('.')
        val parts = clean.split('.')
        val rupees = parts[0].toLongOrNull() ?: return null
        val paise = parts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0
        return rupees * 100 + paise
    }

    // ---- Dates -----------------------------------------------------------------------------

    private val months = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )
    private const val MON = "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\\.?"
    private val dMonY = Regex("(?<![0-9])([0-9]{1,2})(?:st|nd|rd|th)?[\\s\\-/.,]*$MON(?:[\\s\\-/.,']*([0-9]{4}|[0-9]{2})(?![0-9:]))?", IC)
    private val monDY = Regex("(?<![a-z])$MON\\s*([0-9]{1,2})(?:st|nd|rd|th)?(?![0-9])(?:,?\\s*([0-9]{4}))?", IC)
    private val iso = Regex("(?<![0-9])([0-9]{4})-([0-9]{1,2})-([0-9]{1,2})(?![0-9])")
    // A trailing "." is fine (end of sentence), but not "05.01.2027.5".
    private val numeric = Regex("(?<![0-9/.\\-])([0-9]{1,2})[/\\-.]([0-9]{1,2})[/\\-.]([0-9]{4}|[0-9]{2})(?![0-9/\\-]|\\.[0-9])")
    private val relativeToday = rx("due today|expires? today|expiring today|last date (?:is )?today")
    private val relativeTomorrow = rx("due tomorrow|expires? tomorrow|expiring tomorrow")
    private val relativeDays = rx("(?:in|within|after) ([0-9]{1,2}) days?")

    private data class Found(val date: LocalDate, val start: Int, val end: Int)

    fun dueDateOf(body: String, receivedOn: LocalDate): LocalDate? {
        val dates = findDates(body, receivedOn)
        val keywords = dueKeyword.findAll(body).map { it.range }.toList()

        var best: Found? = null
        var bestScore = Int.MAX_VALUE
        for (d in dates) {
            for (k in keywords) {
                val score = when {
                    d.start > k.last -> d.start - k.last - 1
                    k.first >= d.end -> (k.first - d.end) + 15 // keyword after the date: weaker
                    else -> 0
                }
                if (score < bestScore && score <= 45) {
                    bestScore = score
                    best = d
                }
            }
        }
        best?.let { return it.date }

        when {
            relativeToday.containsMatchIn(body) -> return receivedOn
            relativeTomorrow.containsMatchIn(body) -> return receivedOn.plusDays(1)
        }
        relativeDays.find(body)?.let { m ->
            if (keywords.isNotEmpty()) return receivedOn.plusDays(m.groupValues[1].toLong())
        }
        // A lone future date in a clearly-billy message.
        return dates.map { it.date }.distinct().singleOrNull()?.takeIf { !it.isBefore(receivedOn) }
    }

    private fun findDates(body: String, receivedOn: LocalDate): List<Found> {
        val out = ArrayList<Found>()
        val taken = BooleanArray(body.length)
        fun add(m: MatchResult, y: Int?, mo: Int, d: Int) {
            if ((m.range).any { taken[it] }) return
            val date = build(y, mo, d, receivedOn) ?: return
            // Due dates sit near the message date.
            val days = ChronoUnit.DAYS.between(receivedOn, date)
            if (days < -60 || days > 200) return
            m.range.forEach { taken[it] = true }
            out += Found(date, m.range.first, m.range.last + 1)
        }
        iso.findAll(body).forEach { m ->
            add(m, m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        dMonY.findAll(body).forEach { m ->
            val mo = months[m.groupValues[2].lowercase().take(3)] ?: return@forEach
            add(m, m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt(), mo, m.groupValues[1].toInt())
        }
        monDY.findAll(body).forEach { m ->
            val mo = months[m.groupValues[1].lowercase().take(3)] ?: return@forEach
            add(m, m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt(), mo, m.groupValues[2].toInt())
        }
        numeric.findAll(body).forEach { m ->
            // India writes day first: 05/01/2027 is 5 January.
            add(m, m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
        }
        return out.sortedBy { it.start }
    }

    private fun build(year: Int?, month: Int, day: Int, receivedOn: LocalDate): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        if (year != null) {
            val y = if (year < 100) 2000 + year else year
            return runCatching { LocalDate.of(y, month, day) }.getOrNull()
        }
        // No year: pick the year that lands closest to "a couple of weeks after the SMS",
        // so "5 Jan" read on 20 Dec is next January and "30 Dec" read on 10 Jan is last December.
        return (receivedOn.year - 1..receivedOn.year + 1)
            .mapNotNull { y -> runCatching { LocalDate.of(y, month, day) }.getOrNull() }
            .minByOrNull { kotlin.math.abs(ChronoUnit.DAYS.between(receivedOn, it) - 15) }
    }
}
