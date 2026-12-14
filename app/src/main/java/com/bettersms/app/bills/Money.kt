package com.bettersms.app.bills

import java.text.NumberFormat
import java.util.Locale

object Money {
    private val inr: NumberFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN"))

    /** 1234567 paise -> "₹12,345.67"; whole rupees drop the ".00". 1,00,000 grouping. */
    fun format(paise: Long): String {
        val s = synchronized(inr) { inr.format(paise / 100.0) }
        return s.removeSuffix(".00")
    }
}
