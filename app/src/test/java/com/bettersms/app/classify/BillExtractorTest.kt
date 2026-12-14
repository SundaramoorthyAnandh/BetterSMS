package com.bettersms.app.classify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BillExtractorTest {
    private val dec20 = LocalDate.of(2026, 12, 20)

    private fun bill(sender: String, body: String, on: LocalDate = dec20) =
        BillExtractor.extract(body, SenderAnalyzer.analyze(sender), on)

    @Test fun hdfcStatementGenerated() {
        val b = bill(
            "AX-HDFCBK-S",
            "Statement for HDFC Bank Credit Card ending 4521 has been generated. Total Amt Due: Rs.12,345.67 Min Amt Due: Rs.620.00 Payment Due Date: 05-JAN-27.",
        )!!
        assertEquals(BillKind.CREDIT_CARD, b.kind)
        assertEquals(BillEvent.DUE, b.event)
        assertTrue(b.statement)
        assertEquals("4521", b.accountRef)
        assertEquals(1_234_567L, b.amount)
        assertEquals(62_000L, b.minDue)
        assertEquals(LocalDate.of(2027, 1, 5), b.dueDate)
    }

    @Test fun sbiCardStatementWithStatementDateFirst() {
        val b = bill(
            "VM-SBICRD-S",
            "Your SBI Card xx9012 statement dated 15-Dec-2026 is sent to your email. Total Amount Due Rs 8,450.00, Minimum Amount Due Rs 423.00. Pay by 04 Jan 2027.",
        )!!
        assertEquals(BillKind.CREDIT_CARD, b.kind)
        assertEquals(LocalDate.of(2027, 1, 4), b.dueDate)
        assertEquals(845_000L, b.amount)
        assertEquals("9012", b.accountRef)
    }

    @Test fun cardDueReminderWithoutYear() {
        val b = bill("JD-ICICIB-S", "Reminder: Payment of Rs 15,200 on ICICI Bank Credit Card XX1188 is due on 5th Jan. Pay now to avoid late fee.")!!
        assertEquals(BillEvent.DUE, b.event)
        assertEquals(LocalDate.of(2027, 1, 5), b.dueDate) // read in December => next January
        assertEquals(1_520_000L, b.amount)
    }

    @Test fun cardPaymentReceived() {
        val b = bill("AX-HDFCBK-S", "Payment of Rs 12,345.67 has been received towards your HDFC Bank Credit Card ending 4521. Thank you.")!!
        assertEquals(BillEvent.PAYMENT, b.event)
        assertEquals(BillKind.CREDIT_CARD, b.kind)
        assertEquals("4521", b.accountRef)
        assertEquals(1_234_567L, b.amount)
    }

    @Test fun refundIsNotAPayment() {
        val b = bill("AX-HDFCBK-S", "Refund of Rs 499.00 credited to your HDFC Bank Credit Card ending 4521.")
        assertTrue(b == null || b.event != BillEvent.PAYMENT)
    }

    @Test fun loanEmiDue() {
        val b = bill("VK-BAJAJF-S", "Dear Customer, EMI of Rs 12,500 for loan a/c XXXX7788 is due on 05/01/2027. Please maintain sufficient balance.")!!
        assertEquals(BillKind.LOAN_EMI, b.kind)
        assertEquals(BillEvent.DUE, b.event)
        assertEquals(LocalDate.of(2027, 1, 5), b.dueDate)
        assertEquals("7788", b.accountRef)
    }

    @Test fun loanEmiPaid() {
        val b = bill("VK-BAJAJF-S", "Your EMI of Rs 12,500 for loan a/c XXXX7788 has been successfully debited on 05-01-2027.")!!
        assertEquals(BillEvent.PAYMENT, b.event)
        assertEquals(BillKind.LOAN_EMI, b.kind)
    }

    @Test fun electricityBill() {
        val b = bill("AD-BESCOM-S", "Dear Consumer, electricity bill of Rs 1,234.00 for CA No 1234567890 is due on 28-12-2026. Pay online to avoid disconnection.")!!
        assertEquals(BillKind.UTILITY, b.kind)
        assertEquals(LocalDate.of(2026, 12, 28), b.dueDate)
        assertEquals("7890", b.accountRef)
        assertEquals(123_400L, b.amount)
    }

    @Test fun postpaidBill() {
        val b = bill("JD-AIRTEL-S", "Your Airtel postpaid bill of Rs 599 for 98xxxx4321 is due on 10-Jan-2027. Pay now via Airtel Thanks app.")!!
        assertEquals(BillKind.MOBILE, b.kind)
        assertEquals(LocalDate.of(2027, 1, 10), b.dueDate)
        assertEquals(59_900L, b.amount)
    }

    @Test fun prepaidPlanExpiry() {
        val b = bill("JM-JIOINF-S", "Your Jio plan will expire on 24 Dec 2026. Recharge now to continue enjoying unlimited calls.")!!
        assertEquals(BillKind.MOBILE, b.kind)
        assertEquals(LocalDate.of(2026, 12, 24), b.dueDate)
    }

    @Test fun rechargeSuccessIsPayment() {
        val b = bill("JM-JIOINF-S", "Recharge of Rs 299 is successful. Your plan is valid till 22-Jan-2027.")!!
        assertEquals(BillEvent.PAYMENT, b.event)
    }

    @Test fun insurancePremium() {
        val b = bill("AX-LICIND-S", "Premium of Rs 25,000 for policy no. 512345678 is due on 15/01/2027. Pay online at licindia.in")!!
        assertEquals(BillKind.INSURANCE, b.kind)
        assertEquals(LocalDate.of(2027, 1, 15), b.dueDate)
        assertEquals(2_500_000L, b.amount)
    }

    @Test fun relativeDueTomorrow() {
        val b = bill("JD-AIRTEL-S", "Your Airtel broadband bill of Rs 999 is due tomorrow. Pay now to avoid service interruption.")!!
        assertEquals(dec20.plusDays(1), b.dueDate)
    }

    @Test fun promotionalHeaderIgnored() {
        assertNull(bill("BZ-HDFCBK-P", "Pay your credit card bill by 31-Dec and get 5% cashback! T&C apply."))
    }

    @Test fun offerWithLastDateIgnored() {
        assertNull(bill("VM-AXISBK-S", "Pre-approved personal loan offer! Apply now, last date 31-Dec-2026."))
    }

    @Test fun phoneNumberSenderNeverABill() {
        assertNull(bill("+919812345678", "Your electricity bill of Rs 3,400 is due on 22-12-2026. Pay now or power will be disconnected tonight."))
    }

    @Test fun plainTransactionIsNotABill() {
        assertNull(bill("AX-HDFCBK-S", "Rs 2,499.00 spent on HDFC Bank Card xx4521 at AMAZON on 18-12-26. Avl Lmt Rs 1,20,000."))
    }

    @Test fun amountParsing() {
        assertEquals(10_000_000L, BillExtractor.toPaise("1,00,000"))
        assertEquals(1_234_550L, BillExtractor.toPaise("12,345.5"))
        assertEquals(59_900L, BillExtractor.toPaise("599."))
    }

    @Test fun classifierPutsBillsInBillsCategory() {
        val c = MessageClassifier.classify(
            "AX-HDFCBK-S",
            "Statement for HDFC Bank Credit Card ending 4521 has been generated. Total Amt Due: Rs.12,345.67 Min Amt Due: Rs.620.00 Payment Due Date: 05-JAN-27.",
            receivedOn = dec20,
        )
        assertEquals(Category.BILLS, c.category)
        assertEquals(LocalDate.of(2027, 1, 5), c.bill!!.dueDate)
    }
}
