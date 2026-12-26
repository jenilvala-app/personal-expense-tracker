package com.jenil.expensetracker.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private fun expenseIcon(
    name: String,
    filled: Boolean = false,
    strokeWidth: Float = 1.9f,
    fillType: PathFillType = PathFillType.NonZero,
    block: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).path(
    fill = if (filled) SolidColor(Color.Black) else null,
    stroke = if (filled) null else SolidColor(Color.Black),
    strokeLineWidth = if (filled) 0f else strokeWidth,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
    pathFillType = fillType,
    pathBuilder = block,
).build()

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    moveTo(cx + r, cy)
    arcTo(r, r, 0f, true, true, cx - r, cy)
    arcTo(r, r, 0f, true, true, cx + r, cy)
    close()
}

private fun PathBuilder.polar(cx: Float, cy: Float, r: Float, deg: Double, move: Boolean = false) {
    val rad = Math.toRadians(deg)
    val x = cx + r * cos(rad).toFloat()
    val y = cy + r * sin(rad).toFloat()
    if (move) moveTo(x, y) else lineTo(x, y)
}

/** Smooth 6-tooth mechanical gear outline (unmistakably Settings, not a sun). */
private fun PathBuilder.gearOuter(
    cx: Float = 12f,
    cy: Float = 12f,
    rValley: Float = 7.1f,
    rTooth: Float = 9.7f,
    teeth: Int = 6,
) {
    val step = 360.0 / teeth
    for (i in 0 until teeth) {
        val base = i * step - 90.0
        polar(cx, cy, rValley, base - 17.5, move = (i == 0))
        polar(cx, cy, rTooth, base - 11.5)
        polar(cx, cy, rTooth, base + 11.5)
        polar(cx, cy, rValley, base + 17.5)
        polar(cx, cy, rValley, base + step / 2.0)
    }
    close()
}

/** Stroke & filled vector icons styled to match [dev.irisui.core.IrisIcons]. */
object ExpenseIcons {
    val History: ImageVector by lazy {
        expenseIcon("History") {
            circle(12f, 12f, 8.6f)
            moveTo(12f, 7.4f); lineTo(12f, 12.1f); lineTo(15.2f, 14.2f)
        }
    }

    /** Filled clock with a true EvenOdd cutout for the hands so ColorFilter.tint keeps them visible. */
    val HistoryFilled: ImageVector by lazy {
        expenseIcon("HistoryFilled", filled = true, fillType = PathFillType.EvenOdd) {
            circle(12f, 12f, 9.0f)
            // L-shaped rounded clock hands cutout centered at (12, 12), width = 1.9
            moveTo(11.05f, 7.2f)
            arcTo(0.95f, 0.95f, 0f, false, true, 12.95f, 7.2f)
            lineTo(12.95f, 11.49f)
            lineTo(15.94f, 13.48f)
            arcTo(0.95f, 0.95f, 0f, false, true, 14.88f, 15.06f)
            lineTo(11.05f, 12.51f)
            close()
        }
    }

    val Reports: ImageVector by lazy {
        expenseIcon("Reports") {
            moveTo(5f, 19.5f); lineTo(19f, 19.5f)
            moveTo(7.5f, 19.5f); lineTo(7.5f, 13f)
            moveTo(12f, 19.5f); lineTo(12f, 7.5f)
            moveTo(16.5f, 19.5f); lineTo(16.5f, 10.5f)
        }
    }

    val ReportsFilled: ImageVector by lazy {
        expenseIcon("ReportsFilled", filled = true) {
            moveTo(5.6f, 12f); lineTo(9.4f, 12f); lineTo(9.4f, 19.5f); lineTo(5.6f, 19.5f); close()
            moveTo(10.1f, 6.2f); lineTo(13.9f, 6.2f); lineTo(13.9f, 19.5f); lineTo(10.1f, 19.5f); close()
            moveTo(14.6f, 9.6f); lineTo(18.4f, 9.6f); lineTo(18.4f, 19.5f); lineTo(14.6f, 19.5f); close()
        }
    }

    /** Chunky 6-tooth gear outline with hollow center. */
    val Settings: ImageVector by lazy {
        expenseIcon("Settings", strokeWidth = 1.85f) {
            gearOuter()
            circle(12f, 12f, 3.0f)
        }
    }

    /** Filled 6-tooth gear with true EvenOdd center hole so ColorFilter.tint preserves the cutout. */
    val SettingsFilled: ImageVector by lazy {
        expenseIcon("SettingsFilled", filled = true, fillType = PathFillType.EvenOdd) {
            gearOuter(rValley = 7.2f, rTooth = 9.9f)
            circle(12f, 12f, 3.1f)
        }
    }

    val Wallet: ImageVector by lazy {
        expenseIcon("Wallet") {
            moveTo(4f, 7.5f); arcTo(2f, 2f, 0f, false, true, 6f, 5.5f)
            lineTo(18f, 5.5f); arcTo(2f, 2f, 0f, false, true, 20f, 7.5f)
            lineTo(20f, 17f); arcTo(2f, 2f, 0f, false, true, 18f, 19f)
            lineTo(6f, 19f); arcTo(2f, 2f, 0f, false, true, 4f, 17f); close()
            moveTo(15f, 12.2f); lineTo(20f, 12.2f)
            circle(15.6f, 12.2f, 0.9f)
        }
    }

    val Cash: ImageVector by lazy {
        expenseIcon("Cash") {
            moveTo(3.5f, 7f); lineTo(20.5f, 7f); lineTo(20.5f, 17f); lineTo(3.5f, 17f); close()
            circle(12f, 12f, 2.3f)
            moveTo(6.5f, 10.2f); lineTo(6.5f, 13.8f)
            moveTo(17.5f, 10.2f); lineTo(17.5f, 13.8f)
        }
    }

    val Rupee: ImageVector by lazy {
        expenseIcon("Rupee") {
            moveTo(7f, 5.5f); lineTo(17f, 5.5f)
            moveTo(7f, 9.5f); lineTo(17f, 9.5f)
            moveTo(10f, 5.5f)
            curveTo(13.8f, 5.5f, 15f, 7.2f, 15f, 9.5f)
            curveTo(15f, 12f, 13f, 13.5f, 9.4f, 13.5f)
            lineTo(7.4f, 13.5f); lineTo(14.8f, 19f)
        }
    }

    val Transfer: ImageVector by lazy {
        expenseIcon("Transfer") {
            moveTo(5f, 8.5f); lineTo(18.5f, 8.5f)
            moveTo(15f, 5f); lineTo(18.5f, 8.5f); lineTo(15f, 12f)
            moveTo(19f, 15.5f); lineTo(5.5f, 15.5f)
            moveTo(9f, 12f); lineTo(5.5f, 15.5f); lineTo(9f, 19f)
        }
    }

    val Cloud: ImageVector by lazy {
        expenseIcon("Cloud") {
            moveTo(7.5f, 17.5f)
            lineTo(17f, 17.5f)
            arcTo(3.5f, 3.5f, 0f, false, false, 17.3f, 10.5f)
            arcTo(5f, 5f, 0f, false, false, 7.6f, 9.2f)
            arcTo(4f, 4f, 0f, false, false, 7.5f, 17.5f)
            close()
        }
    }

    val Export: ImageVector by lazy {
        expenseIcon("Export") {
            moveTo(12f, 4.5f); lineTo(12f, 14.5f)
            moveTo(8.2f, 8.3f); lineTo(12f, 4.5f); lineTo(15.8f, 8.3f)
            moveTo(5f, 15.5f); lineTo(5f, 18.5f); lineTo(19f, 18.5f); lineTo(19f, 15.5f)
        }
    }

    val Lock: ImageVector by lazy {
        expenseIcon("Lock") {
            moveTo(6.5f, 11f); lineTo(17.5f, 11f); lineTo(17.5f, 19f); lineTo(6.5f, 19f); close()
            moveTo(8.5f, 11f); lineTo(8.5f, 8.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 8.5f)
            lineTo(15.5f, 11f)
        }
    }

    val Calendar: ImageVector by lazy {
        expenseIcon("Calendar") {
            moveTo(4.5f, 6.5f); lineTo(19.5f, 6.5f); lineTo(19.5f, 19f); lineTo(4.5f, 19f); close()
            moveTo(4.5f, 10.5f); lineTo(19.5f, 10.5f)
            moveTo(8.5f, 4.2f); lineTo(8.5f, 8f)
            moveTo(15.5f, 4.2f); lineTo(15.5f, 8f)
        }
    }

    val ChevronLeft: ImageVector by lazy {
        expenseIcon("ChevronLeft", strokeWidth = 1.8f) {
            moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
        }
    }

    val Camera: ImageVector by lazy {
        expenseIcon("Camera") {
            moveTo(4f, 8.5f); lineTo(7.5f, 8.5f); lineTo(9.2f, 6f); lineTo(14.8f, 6f); lineTo(16.5f, 8.5f); lineTo(20f, 8.5f)
            lineTo(20f, 18.5f); lineTo(4f, 18.5f); close()
            circle(12f, 13.2f, 3.1f)
        }
    }

    val Photo: ImageVector by lazy {
        expenseIcon("Photo") {
            moveTo(4f, 6f); lineTo(20f, 6f); lineTo(20f, 18f); lineTo(4f, 18f); close()
            circle(9f, 10.2f, 1.4f)
            moveTo(5f, 16.8f); lineTo(10.5f, 12.2f); lineTo(14f, 15.2f); lineTo(16.2f, 13.4f); lineTo(19f, 16.8f)
        }
    }

    val LocationPin: ImageVector by lazy {
        expenseIcon("LocationPin") {
            moveTo(12f, 20.5f)
            curveTo(8f, 16f, 6f, 13.2f, 6f, 10f)
            arcTo(6f, 6f, 0f, true, true, 18f, 10f)
            curveTo(18f, 13.2f, 16f, 16f, 12f, 20.5f)
            close()
            circle(12f, 10f, 2.2f)
        }
    }

    /** Download-to-tray icon for the top-right app update corner button. */
    val Update: ImageVector by lazy {
        expenseIcon("Update") {
            moveTo(12f, 4.5f); lineTo(12f, 14.5f)
            moveTo(8.2f, 10.7f); lineTo(12f, 14.5f); lineTo(15.8f, 10.7f)
            moveTo(5f, 15.5f); lineTo(5f, 18.8f); lineTo(19f, 18.8f); lineTo(19f, 15.5f)
        }
    }

    val EyeOpen: ImageVector by lazy {
        expenseIcon("EyeOpen", strokeWidth = 1.8f) {
            moveTo(2.5f, 12f)
            curveTo(5f, 7.2f, 8.2f, 5.4f, 12f, 5.4f)
            curveTo(15.8f, 5.4f, 19f, 7.2f, 21.5f, 12f)
            curveTo(19f, 16.8f, 15.8f, 18.6f, 12f, 18.6f)
            curveTo(8.2f, 18.6f, 5f, 16.8f, 2.5f, 12f)
            close()
            circle(12f, 12f, 2.6f)
        }
    }

    val EyeOff: ImageVector by lazy {
        expenseIcon("EyeOff", strokeWidth = 1.8f) {
            moveTo(3.5f, 3.5f); lineTo(20.5f, 20.5f)
            moveTo(10.2f, 5.7f)
            curveTo(10.8f, 5.5f, 11.4f, 5.4f, 12f, 5.4f)
            curveTo(15.8f, 5.4f, 19f, 7.2f, 21.5f, 12f)
            curveTo(20.6f, 13.7f, 19.6f, 15f, 18.4f, 16.1f)
            moveTo(6.2f, 7.6f)
            curveTo(4.7f, 8.7f, 3.5f, 10.2f, 2.5f, 12f)
            curveTo(5f, 16.8f, 8.2f, 18.6f, 12f, 18.6f)
            curveTo(13.4f, 18.6f, 14.8f, 18.3f, 16f, 17.8f)
        }
    }

    val Statement: ImageVector by lazy {
        expenseIcon("Statement", strokeWidth = 1.85f) {
            moveTo(6f, 3.8f); lineTo(14.5f, 3.8f); lineTo(18.5f, 7.8f); lineTo(18.5f, 20.2f); lineTo(6f, 20.2f); close()
            moveTo(14.2f, 3.8f); lineTo(14.2f, 8f); lineTo(18.5f, 8f)
            moveTo(9f, 12f); lineTo(15.5f, 12f)
            moveTo(9f, 15.6f); lineTo(14f, 15.6f)
        }
    }
}
