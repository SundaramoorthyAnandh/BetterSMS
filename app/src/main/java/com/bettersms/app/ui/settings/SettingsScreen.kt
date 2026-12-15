package com.bettersms.app.ui.settings

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.bettersms.app.ui.theme.Accent
import com.bettersms.app.ui.theme.AppFont
import com.bettersms.app.ui.components.FrostedAlertDialog
import com.bettersms.app.ui.components.TextAction
import com.bettersms.app.ui.components.panelSurface
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.TextButton
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bettersms.app.BuildConfig
import com.bettersms.app.container
import com.bettersms.app.data.AppSettings
import com.bettersms.app.security.BiometricAuth
import com.bettersms.app.security.BiometricStatus
import com.bettersms.app.ui.common.Choice
import com.bettersms.app.ui.common.ChoiceDialog
import com.bettersms.app.ui.common.ConfirmDialog
import com.bettersms.app.ui.common.findActivity
import com.bettersms.app.ui.common.rememberIsDefaultSmsApp
import com.bettersms.app.ui.common.rememberPermissionState
import com.bettersms.app.sms.SimChoice
import com.bettersms.app.sms.SimInfo
import com.bettersms.app.sms.Sims
import com.bettersms.app.ui.common.rememberRequestDefaultSms
import com.bettersms.app.ui.components.FrostedScaffold
import com.bettersms.app.ui.components.Panel
import com.bettersms.app.ui.components.InsetDivider
import com.bettersms.app.ui.components.IconCircleButton
import com.bettersms.app.ui.components.AppSwitch
import com.bettersms.app.ui.components.SectionTitle
import com.bettersms.app.ui.components.SettingRow
import com.bettersms.app.ui.theme.AppTheme

private enum class Picker { LOCK_TIMEOUT, CLIPBOARD, OTP_DELETE, ACCENT, FONT, SIM, BILL_HOUR }

@Composable
fun SettingsScreen(onBack: () -> Unit, onSecurity: () -> Unit, onBlocked: () -> Unit, onBills: () -> Unit = {}) {
    val ctx = LocalContext.current
    val c = AppTheme.colors
    val container = remember { ctx.container() }
    val data by container.store.data.collectAsStateWithLifecycle()
    val s = data.settings
    val isDefault = rememberIsDefaultSmsApp()
    val requestDefault = rememberRequestDefaultSms { container.repo.start() }
    var picker by remember { mutableStateOf<Picker?>(null) }
    var confirmWipe by remember { mutableStateOf(false) }
    var showLicences by remember { mutableStateOf(false) }
    val multiSimCapable = remember { Sims.isMultiSimCapable(ctx) }
    val phoneGranted = rememberPermissionState(Manifest.permission.READ_PHONE_STATE)
    val sims = remember(phoneGranted) { Sims.active(ctx) }
    val phonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) picker = Picker.SIM
    }

    fun update(block: (AppSettings) -> AppSettings) = container.store.updateSettings(block)

    fun withAuth(title: String, action: () -> Unit) {
        val activity = ctx.findActivity() as? FragmentActivity ?: return
        if (BiometricAuth.status(ctx) != BiometricStatus.READY) {
            Toast.makeText(ctx, "Set up a fingerprint or screen lock on your phone first", Toast.LENGTH_LONG).show()
            runCatching { ctx.startActivity(BiometricAuth.enrollIntent()) }
            return
        }
        BiometricAuth.authenticate(
            activity, title, "Confirm it's you", container.lock,
            onSuccess = action,
            onError = { msg -> if (msg != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() },
        )
    }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    FrostedScaffold(
        topBar = {
            Spacer(Modifier.height(top + 4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp, end = 16.dp, bottom = 10.dp)) {
                IconCircleButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Spacer(Modifier.width(12.dp))
                Text("Settings", color = c.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 12.dp, bottom = bottom + 24.dp),
        ) {

            item {
                SectionTitle("Security")
                Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingRow(
                        Icons.Rounded.Fingerprint, "Fingerprint lock",
                        if (s.appLockEnabled) "Required to open BetterSMS" else "Anyone holding your phone can read your SMS",
                    ) {
                        AppSwitch(s.appLockEnabled) { on ->
                            withAuth(if (on) "Enable fingerprint lock" else "Disable fingerprint lock") {
                                update { it.copy(appLockEnabled = on) }
                                if (!on) container.lock.onLockDisabled()
                            }
                        }
                    }
                    InsetDivider()
                    SettingRow(Icons.Rounded.Timer, "Auto-lock", lockTimeoutLabel(s.lockTimeoutSec), onClick = { picker = Picker.LOCK_TIMEOUT })
                    InsetDivider()
                    SettingRow(Icons.Rounded.VisibilityOff, "Block screenshots", "Also hides the app preview in Recents and stops screen recording") {
                        AppSwitch(s.blockScreenshots) { on -> update { it.copy(blockScreenshots = on) } }
                    }
                    InsetDivider()
                    SettingRow(Icons.Rounded.NotificationsOff, "Private notifications", "Hide sender and message text in notifications") {
                        AppSwitch(s.hideNotificationContent) { on -> update { it.copy(hideNotificationContent = on) } }
                    }
                    if (s.appLockEnabled) {
                        InsetDivider()
                        SettingRow(Icons.Rounded.Lock, "Lock now", null, onClick = { container.lock.lockNow() })
                    }
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                SectionTitle("OTP assistant")
                Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingRow(Icons.Rounded.Key, "Auto-copy OTPs", "Copy codes the moment they arrive (never for suspicious messages)") {
                        AppSwitch(s.otpAutoCopy) { on -> update { it.copy(otpAutoCopy = on) } }
                    }
                    InsetDivider()
                    SettingRow(Icons.Rounded.ContentPaste, "Clear clipboard", clipboardLabel(s.clipboardClearSec), onClick = { picker = Picker.CLIPBOARD })
                    InsetDivider()
                    SettingRow(
                        Icons.Rounded.AutoDelete, "Auto-delete old OTPs",
                        otpDeleteLabel(s.otpAutoDeleteHours) + if (!isDefault && s.otpAutoDeleteHours > 0) " · needs default SMS app" else "",
                        onClick = { picker = Picker.OTP_DELETE },
                    )
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                SectionTitle("Bill reminders")
                Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingRow(
                        Icons.AutoMirrored.Rounded.ReceiptLong, "Bill reminders",
                        "Card statements, EMI, utility, mobile and insurance bills: 7, 3, 1 days before and on the due day",
                    ) {
                        AppSwitch(s.billReminders) { on -> update { it.copy(billReminders = on) } }
                    }
                    if (s.billReminders) {
                        InsetDivider()
                        SettingRow(Icons.Rounded.Schedule, "Reminder time", hourLabel(s.billReminderHour), onClick = { picker = Picker.BILL_HOUR })
                    }
                    InsetDivider()
                    SettingRow(
                        Icons.Rounded.CreditCard, "Your bills", "See what's due and mark bills paid",
                        onClick = onBills,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary) },
                    )
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                SectionTitle("Protection")
                Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingRow(Icons.Rounded.GppGood, "Scam & phishing shield", "Detect fake KYC, lottery, job scams and dangerous links", iconTint = c.success) {
                        AppSwitch(s.scamProtection) { on -> update { it.copy(scamProtection = on) } }
                    }
                    InsetDivider()
                    SettingRow(Icons.Rounded.Link, "Confirm before opening links", "Shows the real website first. Risky links always ask.") {
                        AppSwitch(s.linkWarnings) { on -> update { it.copy(linkWarnings = on) } }
                    }
                    InsetDivider()
                    SettingRow(Icons.Rounded.Report, "Notify for spam", "Quietly tell me when a scam is filtered") {
                        AppSwitch(s.notifySpam) { on -> update { it.copy(notifySpam = on) } }
                    }
                    InsetDivider()
                    SettingRow(
                        Icons.Rounded.Block, "Blocked senders", "${data.blocked.size} blocked", iconTint = c.danger, onClick = onBlocked,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary) },
                    )
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                SectionTitle("General")
                Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingRow(
                        Icons.Rounded.Sms, "Default SMS app",
                        if (isDefault) "BetterSMS is your SMS app" else "Tap to make BetterSMS your SMS app",
                        onClick = if (isDefault) null else requestDefault,
                    )
                    if (multiSimCapable || sims.size >= 2) {
                        InsetDivider()
                        SettingRow(
                            Icons.Rounded.SimCard, "SIM for sending",
                            if (!phoneGranted) "Allow phone access to choose between your SIMs" else simLabel(s.sendSim, sims),
                            onClick = {
                                if (phoneGranted) picker = Picker.SIM else phonePermission.launch(Manifest.permission.READ_PHONE_STATE)
                            },
                        )
                    }
                    InsetDivider()
                    SettingRow(Icons.Rounded.Palette, "Accent colour", Accent.of(s.accentColor).label, onClick = { picker = Picker.ACCENT }) {
                        Box(Modifier.size(22.dp).background(Accent.of(s.accentColor).color, CircleShape))
                    }
                    InsetDivider()
                    SettingRow(Icons.Rounded.TextFields, "Font", AppFont.of(s.fontChoice).label, onClick = { picker = Picker.FONT }) {
                        Text("Aa", color = c.textPrimary, fontFamily = AppFont.of(s.fontChoice).family, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    }
                    InsetDivider()
                    SettingRow(
                        Icons.Rounded.Security, "Security Center", "See how protected you are",
                        onClick = onSecurity,
                        trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.textTertiary) },
                    )
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                SectionTitle("Data")
                Panel(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingRow(
                        Icons.Rounded.DeleteForever, "Erase BetterSMS data",
                        "Resets settings, block list and categories. Your SMS stay on the phone.",
                        iconTint = c.danger,
                        onClick = { confirmWipe = true },
                    )
                }
            }

            item {
                Spacer(Modifier.height(24.dp))
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CloudOff, null, tint = c.textTertiary)
                        Spacer(Modifier.width(6.dp))
                        Text("Works 100% offline · no internet permission", color = c.textTertiary, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("BetterSMS ${BuildConfig.VERSION_NAME}", color = c.textTertiary, fontSize = 12.sp)
                    TextAction("Font licences", { showLicences = true }, color = c.textSecondary)
                }
            }
        }
    }

    when (picker) {
        Picker.LOCK_TIMEOUT -> ChoiceDialog(
            "Auto-lock",
            listOf(Choice(0, "Immediately"), Choice(30, "After 30 seconds"), Choice(60, "After 1 minute"), Choice(300, "After 5 minutes")),
            s.lockTimeoutSec,
            onSelect = { v -> update { it.copy(lockTimeoutSec = v) } },
            onDismiss = { picker = null },
        )
        Picker.CLIPBOARD -> ChoiceDialog(
            "Clear copied OTP after",
            listOf(Choice(30, "30 seconds"), Choice(60, "1 minute"), Choice(120, "2 minutes"), Choice(0, "Never")),
            s.clipboardClearSec,
            onSelect = { v -> update { it.copy(clipboardClearSec = v) } },
            onDismiss = { picker = null },
        )
        Picker.OTP_DELETE -> ChoiceDialog(
            "Delete OTP messages older than",
            listOf(Choice(0, "Never"), Choice(1, "1 hour"), Choice(24, "24 hours"), Choice(24 * 7, "7 days")),
            s.otpAutoDeleteHours,
            onSelect = { v ->
                update { it.copy(otpAutoDeleteHours = v) }
                container.repo.cleanupOldOtps(force = true)
            },
            onDismiss = { picker = null },
            footer = "Only works when BetterSMS is your default SMS app.",
        )
        Picker.FONT -> FontDialog(
            selected = s.fontChoice,
            onSelect = { v -> update { it.copy(fontChoice = v) } },
            onDismiss = { picker = null },
        )
        Picker.ACCENT -> ChoiceDialog(
            "Accent colour",
            Accent.entries.map { Choice(it.ordinal, it.label) },
            s.accentColor,
            onSelect = { v -> update { it.copy(accentColor = v) } },
            onDismiss = { picker = null },
        )
        Picker.BILL_HOUR -> ChoiceDialog(
            "Remind me about bills at",
            listOf(7, 8, 9, 10, 12, 18, 20).map { Choice(it, hourLabel(it)) },
            s.billReminderHour,
            onSelect = { v -> update { it.copy(billReminderHour = v) } },
            onDismiss = { picker = null },
        )
        Picker.SIM -> ChoiceDialog(
            "SIM for sending",
            listOf(Choice(SimChoice.ASK, "Ask every time"), Choice(SimChoice.PHONE_DEFAULT, "Phone's default SIM")) +
                sims.map { Choice(it.subId, "Always ${it.fullLabel}") },
            s.sendSim,
            onSelect = { v -> update { it.copy(sendSim = v) } },
            onDismiss = { picker = null },
            footer = "Replies from notifications use the SIM the message arrived on, unless you pick a fixed SIM.",
        )
        null -> Unit
    }

    if (showLicences) LicencesDialog { showLicences = false }

    if (confirmWipe) {
        ConfirmDialog(
            title = "Erase BetterSMS data?",
            message = "Settings, blocked senders and custom categories will be deleted and the encryption key destroyed. Your SMS messages are not affected.",
            confirmLabel = "Erase",
            destructive = true,
            onConfirm = {
                withAuth("Erase BetterSMS data") {
                    container.store.wipe()
                    container.lock.onLockDisabled()
                    Toast.makeText(ctx, "BetterSMS data erased", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { confirmWipe = false },
        )
    }
}

private fun lockTimeoutLabel(sec: Int) = when (sec) {
    0 -> "Immediately when you leave the app"
    else -> "After ${if (sec >= 60) "${sec / 60} min" else "$sec s"} in the background"
}

private fun clipboardLabel(sec: Int) = if (sec <= 0) "Never" else "After ${if (sec >= 60) "${sec / 60} min" else "$sec s"}"

private fun otpDeleteLabel(h: Int) = when (h) {
    0 -> "Off"
    1 -> "After 1 hour"
    24 -> "After 24 hours"
    else -> "After ${h / 24} days"
}

private fun simLabel(setting: Int, sims: List<SimInfo>) = when (setting) {
    SimChoice.ASK -> "Ask every time"
    SimChoice.PHONE_DEFAULT -> "Phone's default SIM"
    else -> sims.firstOrNull { it.subId == setting }?.let { "Always ${it.fullLabel}" } ?: "Ask every time"
}

private fun hourLabel(h: Int) = when {
    h == 0 -> "12 AM"
    h < 12 -> "$h AM"
    h == 12 -> "12 PM"
    else -> "${h - 12} PM"
}


/** Each font option rendered in its own font. */
@Composable
private fun FontDialog(selected: Int, onSelect: (Int) -> Unit, onDismiss: () -> Unit) {
    val c = AppTheme.colors
    FrostedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Font", color = c.textPrimary) },
        text = {
            Column {
                AppFont.entries.forEach { f ->
                    val on = f.ordinal == selected
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .then(if (on) Modifier.border(1.5.dp, c.accent, RoundedCornerShape(16.dp)) else Modifier)
                            .panelSurface(strong = on, shape = RoundedCornerShape(16.dp))
                            .clickable {
                                onSelect(f.ordinal)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Text(f.label, color = if (on) c.accent else c.textPrimary, fontFamily = f.family, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text("482 913 · ₹12,345.67 due 5 Jan", color = c.textSecondary, fontFamily = f.family, fontSize = 14.sp)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.accent) } },
    )
}

/** Open Font License texts for the bundled fonts. */
@Composable
private fun LicencesDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = AppTheme.colors
    val text = remember {
        listOf("Inter-OFL.txt", "Manrope-OFL.txt", "PlusJakartaSans-OFL.txt").joinToString("\n\n────────\n\n") { name ->
            runCatching { ctx.assets.open("licenses/$name").bufferedReader().use { it.readText() } }.getOrDefault("")
        }
    }
    FrostedAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Font licences", color = c.textPrimary) },
        text = {
            Text(
                text,
                color = c.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.accent) } },
    )
}
