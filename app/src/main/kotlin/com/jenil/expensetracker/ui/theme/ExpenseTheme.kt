package com.jenil.expensetracker.ui.theme

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import dev.irisui.core.IrisColors
import dev.irisui.effects.IrisOverscrollFactory
import dev.irisui.ui.IrisApp

/**
 * Vivid semantic icon colors paired with Neutral Monochrome chrome
 * (matching the coloros17-iris-liquid-glass design system).
 */
@Immutable
object ExpenseSemanticColors {
    val Upi = Color(0xFF0EA5E9)
    val Cash = Color(0xFF10B981)
    val Total = Color(0xFF3B82F6)
    val Spend = Color(0xFFEB3B2F)
    val Income = Color(0xFF24B232)
    val Transfer = Color(0xFFF08222)
    val Reports = Color(0xFF7C3AED)
    val Categories = Color(0xFFF97316)
    val Backup = Color(0xFF0D9488)
    val Reminder = Color(0xFFF08222)
    val Export = Color(0xFF0EA5E9)
    val Security = Color(0xFFA16207)
    val Warning = Color(0xFFF08222)
    val Destructive = Color(0xFFEB3B2F)
}

/** True when system animations are disabled (`ANIMATOR_DURATION_SCALE <= 0f`). */
val LocalReducedMotion = compositionLocalOf { false }

/**
 * Neutral Monochrome Liquid Glass palette — light variant.
 * Canvas `#F0F1F2`, matte cards `#FFFFFF`, neutral chrome `#E6000000`, light dialog scrim (`0.22f`).
 */
fun expenseLightColors(): IrisColors = IrisColors(
    isDark = false,
    background = Color(0xFFF0F1F2),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE6E7EA),
    field = Color(0xFFE6E7EA),
    glass = Color(0xC7FFFFFF), // #FFFFFF @ 0.78f
    sheet = Color(0xFFF7F7F8),
    dialog = Color(0xFFFFFFFF),
    content = Color(0xE6000000),
    contentSecondary = Color(0x8A000000),
    contentTertiary = Color(0x47000000),
    divider = Color(0x1C000000),
    accent = Color(0xE6000000),
    onAccent = Color(0xFFFFFFFF),
    destructive = Color(0xFFDB382C),
    switchTrackOff = Color(0x29000000),
    pressOverlay = Color(0x14000000),
    scrim = Color(0x38000000), // ~22% dim, zero blur behind dialogs
    rimHighlight = Color(0xCCFFFFFF),
    rimShade = Color(0x14000000),
    accentText = Color(0xE6000000),
    contentVariant = Color(0xB8000000),
    contentSecondaryVariant = Color(0x66000000),
    contentQuaternary = Color(0x14000000),
    trackEmpty = Color(0x1F000000),
    anchorHighlight = Color(0x12000000),
    destructiveContainer = Color(0xFFEB3B2F),
)

/**
 * Neutral Monochrome Liquid Glass palette — dark OLED variant.
 * Canvas `#000000`, matte cards `#1A1A1C`, neutral chrome `#FFFFFF`, light dialog scrim (`0.22f`).
 */
fun expenseDarkColors(): IrisColors = IrisColors(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1A1A1C),
    surfaceElevated = Color(0xFF242428),
    surfaceVariant = Color(0xFF2C2C30),
    field = Color(0xFF202024),
    glass = Color(0x29FFFFFF), // #FFFFFF @ 0.16f
    sheet = Color(0xFF141414),
    dialog = Color(0xFF202024),
    content = Color(0xFFFFFFFF),
    contentSecondary = Color(0x99FFFFFF),
    contentTertiary = Color(0x4DFFFFFF),
    divider = Color(0x26FFFFFF),
    accent = Color(0xFFFFFFFF),
    onAccent = Color(0xFF000000),
    destructive = Color(0xFFFF6C61),
    switchTrackOff = Color(0x3DFFFFFF),
    pressOverlay = Color(0x24FFFFFF),
    scrim = Color(0x38000000), // ~22% dim, zero blur behind dialogs
    rimHighlight = Color(0x33FFFFFF),
    rimShade = Color(0x26FFFFFF),
    accentText = Color(0xFFFFFFFF),
    contentVariant = Color(0xB8FFFFFF),
    contentSecondaryVariant = Color(0x66FFFFFF),
    contentQuaternary = Color(0x26FFFFFF),
    trackEmpty = Color(0x2EFFFFFF),
    anchorHighlight = Color(0x24FFFFFF),
    destructiveContainer = Color(0xFFEB493D),
)

@Composable
private fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    val view = LocalView.current
    if (view.isInEditMode) return false

    var reduced by remember { mutableStateOf(isAnimatorScaleZero(context)) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = isAnimatorScaleZero(context)
            }
        }
        resolver.registerContentObserver(uri, false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

private fun isAnimatorScaleZero(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) <= 0f
}.getOrDefault(false)

/**
 * Shared app root configuring ColorOS 17 Iris physics, Neutral Monochrome tokens,
 * reduced-motion observation, quiet haptics, overscroll, and the popup layer.
 */
@Composable
fun ExpenseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val colors = remember(darkTheme) { if (darkTheme) expenseDarkColors() else expenseLightColors() }
    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
        IrisApp(
            darkTheme = darkTheme,
            colors = colors,
            overscrollFactory = if (reducedMotion) null else IrisOverscrollFactory,
            content = content,
        )
    }
}
