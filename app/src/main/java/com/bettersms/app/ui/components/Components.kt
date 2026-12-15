package com.bettersms.app.ui.components

import android.provider.Settings
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import android.os.Build
import android.view.WindowManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bettersms.app.ui.theme.AppTheme

@Composable
fun rememberAnimationsEnabled(): Boolean {
    val ctx = LocalContext.current
    return remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

/** Black screen base. Screens draw their own [GlowBackdrop] so frosted bars can blur it. */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(AppTheme.colors.background), content = content)
}

/** Still, soft accent-coloured light behind the glass. No motion, no rainbow. */
@Composable
fun GlowBackdrop(modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    Box(
        modifier
            .fillMaxSize()
            .background(c.background)
            .drawBehind {
                val w = size.width
                val h = size.height
                fun glow(color: Color, center: Offset, radius: Float) = drawCircle(
                    Brush.radialGradient(
                        0f to color, 0.5f to color.copy(alpha = color.alpha * 0.4f), 1f to Color.Transparent,
                        center = center, radius = radius,
                    ),
                    radius = radius, center = center,
                )
                glow(c.glowA, Offset(w * 0.05f, h * 0.02f), maxOf(w, h) * 0.62f)
                glow(c.glowB, Offset(w * 1.0f, h * 0.55f), maxOf(w, h) * 0.50f)
                glow(c.glowA.copy(alpha = c.glowA.alpha * 0.45f), Offset(w * 0.15f, h * 1.02f), maxOf(w, h) * 0.45f)
            },
    )
}

/** Which blur source frosted bars sample; null inside the blurred content itself. */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

/** Real backdrop blur (Android 12+) with a dark tint; a near-opaque fill on older phones. */
@Composable
fun Modifier.frosted(shape: Shape = RectangleShape): Modifier {
    val c = AppTheme.colors
    val haze = LocalHaze.current ?: return this.clip(shape).background(c.frostFallback, shape)
    val style = remember(c) {
        HazeStyle(
            backgroundColor = c.background,
            tint = HazeTint(c.frostTint),
            blurRadius = 26.dp,
            noiseFactor = 0.06f,
            fallbackTint = HazeTint(c.frostFallback),
        )
    }
    return this.clip(shape).hazeChild(haze, style)
}

/**
 * Screen frame: content scrolls under a frosted top bar (and optional bottom bar), with the
 * accent glow behind everything. Content gets the bars' heights as padding.
 */
@Composable
fun FrostedScaffold(
    topBar: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    floating: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val haze = remember { HazeState() }
    val density = LocalDensity.current
    var topPx by remember { mutableIntStateOf(0) }
    var bottomPx by remember { mutableIntStateOf(0) }
    val c = AppTheme.colors
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(haze)) {
            GlowBackdrop()
            CompositionLocalProvider(LocalHaze provides null) {
                content(with(density) { PaddingValues(top = topPx.toDp(), bottom = bottomPx.toDp()) })
            }
        }
        CompositionLocalProvider(LocalHaze provides haze) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { topPx = it.height }
                    .frosted()
                    .drawBehind { drawLine(c.glassBorder, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), 1f) },
                content = topBar,
            )
            if (bottomBar != null) {
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { bottomPx = it.height }
                        .frosted()
                        .drawBehind { drawLine(c.glassBorder, Offset(0f, 0.5f), Offset(size.width, 0.5f), 1f) },
                    content = bottomBar,
                )
            }
            floating?.invoke(this@Box)
        }
    }
}

/**
 * Translucent glass panel with a light rim. [strong] is a little brighter; [tint] adds a
 * coloured rim for warnings and urgent items.
 */
@Composable
fun Modifier.panelSurface(strong: Boolean = false, tint: Color? = null, shape: Shape = RoundedCornerShape(18.dp)): Modifier {
    val c = AppTheme.colors
    return this
        .background(if (strong) c.glassStrong else c.glass, shape)
        .border(
            1.dp,
            if (tint != null) SolidColor(tint.copy(alpha = 0.55f))
            else Brush.verticalGradient(listOf(c.glassBorder.copy(alpha = 0.18f), c.glassBorder.copy(alpha = 0.04f))),
            shape,
        )
}

/** Frosted dialog: blurs the app behind it on phones that allow window blur (Android 12+). */
@Composable
fun FrostedAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(28.dp),
) {
    val c = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.border(1.dp, c.glassBorder, shape),
        dismissButton = dismissButton,
        icon = icon,
        title = title?.let { t -> { BlurBehindWindow(); t() } } ?: { BlurBehindWindow() },
        text = text,
        shape = shape,
        containerColor = c.dialog.copy(alpha = 0.78f),
    )
}

/** Asks the dialog window to blur what's behind it (ignored where unsupported). */
@Composable
fun BlurBehindWindow(radiusPx: Int = 80) {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply { blurBehindRadius = radiusPx }
            window.setDimAmount(0.35f)
        }
        onDispose { }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    strong: Boolean = false,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(shape)
            .panelSurface(strong = strong, tint = tint, shape = shape)
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(onClick = onClick ?: {}, onLongClick = onLongClick, role = Role.Button)
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        content = content,
    )
}

/** Plain icon button (no background), with an optional dot badge. */
@Composable
fun IconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = AppTheme.colors.textPrimary,
    badge: Boolean = false,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(24.dp))
        if (badge) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(8.dp)
                    .background(AppTheme.colors.accent, CircleShape),
            )
        }
    }
}

/** Filter chip: filled with the accent when selected, dark grey otherwise. */
@Composable
fun FilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int = 0,
) {
    val c = AppTheme.colors
    Row(
        modifier
            .height(36.dp)
            .clip(CircleShape)
            .then(if (selected) Modifier.background(c.accent, CircleShape) else Modifier.panelSurface(strong = true, shape = CircleShape))
            .clickable(onClick = onClick, role = Role.Tab)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            color = if (selected) c.onAccent else c.textSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
        if (badge > 0) {
            Spacer(Modifier.width(6.dp))
            Text(
                if (badge > 99) "99+" else badge.toString(),
                color = if (selected) c.onAccent else c.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Main call to action: solid accent, no gradient. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    color: Color = AppTheme.colors.accent,
    height: Dp = 48.dp,
) {
    val c = AppTheme.colors
    val fg = if (color == c.accent) c.onAccent else Color.White
    Row(
        modifier
            .height(height)
            .clip(CircleShape)
            .background(color, CircleShape)
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick, role = Role.Button)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
    }
}

/** Secondary action: dark grey fill. */
@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    contentColor: Color = AppTheme.colors.textPrimary,
    height: Dp = 44.dp,
) {
    Row(
        modifier
            .height(height)
            .clip(CircleShape)
            .panelSurface(strong = true, shape = CircleShape)
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = contentColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = contentColor, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1)
    }
}

/** Accent-coloured text button for inline actions ("Set", "Unblock", "View SMS"). */
@Composable
fun TextAction(text: String, onClick: () -> Unit, color: Color = AppTheme.colors.accent, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

@Composable
fun FieldBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    singleLine: Boolean = true,
    maxLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null,
    shape: Shape = RoundedCornerShape(24.dp),
) {
    val c = AppTheme.colors
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .panelSurface(strong = true, shape = shape)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Icon(leadingIcon, null, tint = c.textTertiary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
            if (value.isEmpty()) {
                Text(placeholder, color = c.textTertiary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else maxLines,
                textStyle = LocalTextStyle.current.merge(TextStyle(color = c.textPrimary, fontSize = 16.sp)),
                cursorBrush = SolidColor(c.accent),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        }
    }
}

/** Small status label. Use sparingly: plain coloured text on a faint background. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = color, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp, top = 4.dp),
        color = AppTheme.colors.accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color = AppTheme.colors.textSecondary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = AppTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.textPrimary, fontSize = 16.sp)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = c.textSecondary, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = AppTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onAccent,
            checkedTrackColor = c.accent,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = c.textTertiary,
            uncheckedTrackColor = c.glassStrong,
            uncheckedBorderColor = c.border,
        ),
    )
}

@Composable
fun InsetDivider(start: Dp = 56.dp) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = start)
            .height(1.dp)
            .background(AppTheme.colors.glassBorder.copy(alpha = 0.07f)),
    )
}
