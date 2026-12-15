package com.bettersms.app.ui.bills

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bettersms.app.bills.Bill
import com.bettersms.app.bills.BillReminders
import com.bettersms.app.bills.BillSchedule
import com.bettersms.app.bills.BillStatus
import com.bettersms.app.bills.Money
import com.bettersms.app.classify.BillKind
import com.bettersms.app.container
import com.bettersms.app.ui.common.EmptyState
import com.bettersms.app.ui.common.formatListTime
import com.bettersms.app.ui.components.FrostedScaffold
import com.bettersms.app.ui.components.TonalButton
import com.bettersms.app.ui.components.Panel
import com.bettersms.app.ui.components.IconCircleButton
import com.bettersms.app.ui.components.PrimaryButton
import com.bettersms.app.ui.components.Pill
import com.bettersms.app.ui.components.SectionTitle
import com.bettersms.app.ui.components.panelSurface
import com.bettersms.app.ui.components.FrostedAlertDialog
import com.bettersms.app.ui.theme.AppTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dueFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

val BillKind.icon: ImageVector
    get() = when (this) {
        BillKind.CREDIT_CARD -> Icons.Rounded.CreditCard
        BillKind.LOAN_EMI -> Icons.Rounded.AccountBalance
        BillKind.INSURANCE -> Icons.Rounded.HealthAndSafety
        BillKind.UTILITY -> Icons.Rounded.Bolt
        BillKind.MOBILE -> Icons.Rounded.PhoneAndroid
    }

val BillKind.tint: Color
    get() = when (this) {
        BillKind.CREDIT_CARD -> Color(0xFF6366F1)
        BillKind.LOAN_EMI -> Color(0xFF0EA5E9)
        BillKind.INSURANCE -> Color(0xFF10B981)
        BillKind.UTILITY -> Color(0xFFF59E0B)
        BillKind.MOBILE -> Color(0xFFEC4899)
    }

@Composable
private fun urgencyColor(bill: Bill, today: LocalDate): Color {
    val c = AppTheme.colors
    val due = bill.dueDate ?: return c.accent
    val left = BillSchedule.daysLeft(due, today)
    return when {
        left <= 0 -> c.danger
        left <= 3 -> c.warning
        else -> c.accent
    }
}

fun billTitle(bill: Bill): String = bill.issuer + (bill.accountRef?.let { " ••$it" } ?: "")

fun billSubtitle(bill: Bill): String = when {
    bill.kind == BillKind.CREDIT_CARD && bill.statement -> "Credit card statement"
    bill.kind == BillKind.MOBILE && bill.totalDue == null -> "Mobile plan expiry"
    else -> bill.kind.label + " bill"
}

@Composable
fun BillCard(
    bill: Bill,
    today: LocalDate,
    onMarkPaid: () -> Unit,
    onMarkUnpaid: () -> Unit,
    onOpenMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    val urgent = urgencyColor(bill, today)
    val open = bill.isOpen
    Panel(modifier.fillMaxWidth(), tint = if (open && bill.dueDate != null && BillSchedule.daysLeft(bill.dueDate, today) <= 0) urgent else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(c.surfaceHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(bill.kind.icon, null, tint = bill.kind.tint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(billTitle(bill), color = c.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(billSubtitle(bill), color = c.textSecondary, fontSize = 13.sp)
            }
            when (bill.status) {
                BillStatus.UNPAID -> Pill(BillSchedule.dueLabel(bill.dueDate, today), urgent)
                BillStatus.PAID -> Pill(if (bill.paidAuto) "Paid · auto" else "Paid", c.success, icon = Icons.Rounded.CheckCircle)
                BillStatus.SUPERSEDED -> Pill("Older bill", c.textTertiary)
                BillStatus.DISMISSED -> Pill("Ignored", c.textTertiary)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    bill.totalDue?.let(Money::format) ?: "Amount not in SMS",
                    color = if (open) c.textPrimary else c.textSecondary,
                    fontSize = if (bill.totalDue != null) 28.sp else 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                val details = buildList {
                    bill.minDue?.let { add("Min due ${Money.format(it)}") }
                    bill.dueDate?.let { add("Due ${dueFormat.format(it)}") }
                    if (bill.status == BillStatus.PAID) {
                        add("Paid" + (bill.paidAmount?.let { " ${Money.format(it)}" } ?: "") + (bill.paidAt?.let { " · ${formatListTime(it)}" } ?: ""))
                    }
                }
                if (details.isNotEmpty()) {
                    Text(details.joinToString(" · "), color = c.textSecondary, fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (open) {
                PrimaryButton("Mark paid", onClick = onMarkPaid, icon = Icons.Rounded.CheckCircle, height = 42.dp)
            } else {
                TonalButton("Not paid", onClick = onMarkUnpaid, icon = Icons.AutoMirrored.Rounded.Undo, height = 42.dp)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "View SMS",
                color = c.accent,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenMessage)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
fun BillsScreen(onBack: () -> Unit, onOpenThread: (Long, String) -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val c = AppTheme.colors
    val container = remember { ctx.container() }
    val inbox by container.repo.state.collectAsStateWithLifecycle()
    val data by container.store.data.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }
    val batteryOk = remember(refresh) { BillReminders.isBatteryUnrestricted(ctx) }

    val bills = inbox.bills
    val attention = remember(bills) { BillSchedule.attention(bills, today) }
    val attentionIds = attention.map { it.id }.toSet()
    val later = remember(bills) { BillSchedule.upcoming(bills, today).filter { it.id !in attentionIds } }
    val closed = remember(bills) { bills.filter { !it.isOpen && it.status != BillStatus.DISMISSED }.sortedByDescending { it.paidAt ?: it.receivedAt }.take(20) }
    val repo = container.repo

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    FrostedScaffold(
        topBar = {
            Spacer(Modifier.height(top + 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, end = 16.dp, bottom = 10.dp)) {
                IconCircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Bills", color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    val total = attention.mapNotNull { it.totalDue }.sum()
                    Text(
                        if (attention.isEmpty()) "Nothing due this week" else "${attention.size} to pay" + (if (total > 0) " · ${Money.format(total)}" else ""),
                        color = c.textSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 12.dp, bottom = bottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!data.settings.billReminders) {
                item {
                    InfoBanner(Icons.Rounded.NotificationsOff, c.warning, "Bill reminders are off. You won't get notifications or the daily pop-up.", "Turn on", onOpenSettings)
                }
            } else if (!batteryOk && bills.any { it.isOpen }) {
                item {
                    InfoBanner(
                        Icons.Rounded.BatteryAlert, c.warning,
                        "Some phones (vivo, Oppo, Xiaomi) stop apps in the background. Allow BetterSMS so reminders arrive on time.",
                        "Allow",
                    ) {
                        val req = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                        runCatching { ctx.startActivity(req) }.onFailure {
                            runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                        }
                    }
                }
            }
            if (bills.isEmpty()) {
                item {
                    EmptyState(
                        Icons.AutoMirrored.Rounded.ReceiptLong,
                        "No bills found yet",
                        "Credit card statements, EMI, utility, mobile and insurance bills from your SMS will show up here with reminders before the due date.",
                    )
                }
            }
            if (attention.isNotEmpty()) {
                item { SectionTitle("Needs attention") }
                items(attention, key = { "a-" + it.id }) { b ->
                    BillCard(b, today, { repo.markBill(b.id, BillStatus.PAID) }, { repo.markBill(b.id, BillStatus.UNPAID) }, { onOpenThread(b.threadId, b.address) })
                }
            }
            if (later.isNotEmpty()) {
                item { SectionTitle("Coming up") }
                items(later, key = { "l-" + it.id }) { b ->
                    BillCard(b, today, { repo.markBill(b.id, BillStatus.PAID) }, { repo.markBill(b.id, BillStatus.UNPAID) }, { onOpenThread(b.threadId, b.address) })
                }
            }
            if (closed.isNotEmpty()) {
                item { SectionTitle("Paid & closed") }
                items(closed, key = { "p-" + it.id }) { b ->
                    BillCard(b, today, { repo.markBill(b.id, BillStatus.PAID) }, { repo.markBill(b.id, BillStatus.UNPAID) }, { onOpenThread(b.threadId, b.address) })
                }
            }
        }
    }
}

@Composable
private fun InfoBanner(icon: ImageVector, color: Color, text: String, action: String, onAction: () -> Unit) {
    val c = AppTheme.colors
    Panel(Modifier.fillMaxWidth(), tint = color, contentPadding = PaddingValues(14.dp), shape = RoundedCornerShape(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(text, color = c.textPrimary, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TonalButton(action, onClick = onAction, contentColor = color, height = 38.dp)
        }
    }
}

/** Compact "bills due" card for the home screen. */
@Composable
fun BillsSummaryCard(attention: List<Bill>, today: LocalDate, onClick: () -> Unit) {
    val c = AppTheme.colors
    val next = attention.first()
    val total = attention.mapNotNull { it.totalDue }.sum()
    val urgent = urgencyColor(next, today)
    Panel(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .background(c.surfaceHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Rounded.ReceiptLong, null, tint = urgent, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    (if (attention.size == 1) "1 bill to pay" else "${attention.size} bills to pay") + (if (total > 0) " · ${Money.format(total)}" else ""),
                    color = c.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                )
                Text(
                    "${billTitle(next)} · ${BillSchedule.dueLabel(next.dueDate, today)}",
                    color = urgent, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary)
        }
    }
}

/** Shown on the first app open of the day while bills are unpaid. */
@Composable
fun BillPopup(
    bills: List<Bill>,
    today: LocalDate,
    onMarkPaid: (Bill) -> Unit,
    onViewAll: () -> Unit,
    onLater: () -> Unit,
) {
    val c = AppTheme.colors
    val total = bills.mapNotNull { it.totalDue }.sum()
    FrostedAlertDialog(
        onDismissRequest = onLater,
        shape = RoundedCornerShape(28.dp),
        icon = { Icon(Icons.AutoMirrored.Rounded.ReceiptLong, null, tint = c.accent) },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(if (bills.size == 1) "A bill needs attention" else "${bills.size} bills need attention", color = c.textPrimary)
                if (total > 0) Text("${Money.format(total)} in total", color = c.textSecondary, fontSize = 14.sp)
            }
        },
        text = {
            Column {
                bills.take(4).forEach { b ->
                    val urgent = urgencyColor(b, today)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .panelSurface(strong = true, shape = RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(b.kind.icon, null, tint = b.kind.tint, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(billTitle(b), color = c.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                (b.totalDue?.let { Money.format(it) + " · " } ?: "") + BillSchedule.dueLabel(b.dueDate, today),
                                color = urgent, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                            )
                        }
                        Text(
                            "Paid",
                            color = c.success,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onMarkPaid(b) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
                if (bills.size > 4) {
                    Text("+${bills.size - 4} more", color = c.textTertiary, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onViewAll) { Text("View bills", color = c.accent, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onLater) { Text("Later", color = c.textPrimary) } },
    )
}
