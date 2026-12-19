package id.kasaku.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.kasaku.app.ui.theme.MemphisOnAccentInk
import id.kasaku.app.ui.theme.MemphisTheme
import kotlin.math.cos
import kotlin.math.sin

enum class MemphisIcon {
    Home,
    History,
    Sales,
    Settings,
    Add,
    Camera,
    ArrowRight,
    Check,
    Back,
    Delete,
    Transfer,
    Wallet,
    Spark,
    Food,
    Shopping,
    Transport,
    Bills,
    Health,
    Ingredient,
    Packaging,
    Equipment,
    Ops,
    Other,
    BookOpen,
    Partners,
    Tag,
    CategoriesShapes,
    ScanFocus,
    Bell,
    Spreadsheet,
    JsonFile,
    RefreshCycle,
    Undo,
    ChevronRight,
}

enum class CategoryBadgeShape {
    CIRCLE,
    SQUARE,
    TRIANGLE,
    DIAMOND,
}

fun categoryIconForKey(iconKey: String): MemphisIcon = when (iconKey.trim().lowercase()) {
    "food", "utensils" -> MemphisIcon.Food
    "shopping", "bag" -> MemphisIcon.Shopping
    "transport", "route" -> MemphisIcon.Transport
    "bills", "bolt" -> MemphisIcon.Bills
    "health", "heart" -> MemphisIcon.Health
    "fun", "spark" -> MemphisIcon.Spark
    "ingredient", "basket" -> MemphisIcon.Ingredient
    "packaging", "box" -> MemphisIcon.Packaging
    "equipment", "tool" -> MemphisIcon.Equipment
    "ops", "coin" -> MemphisIcon.Ops
    "wallet" -> MemphisIcon.Wallet
    else -> MemphisIcon.Other
}

fun shapeForCategoryKey(iconKey: String): CategoryBadgeShape = when (categoryIconForKey(iconKey)) {
    MemphisIcon.Food, MemphisIcon.Health, MemphisIcon.Ops -> CategoryBadgeShape.CIRCLE
    MemphisIcon.Shopping, MemphisIcon.Packaging, MemphisIcon.Wallet -> CategoryBadgeShape.SQUARE
    MemphisIcon.Transport, MemphisIcon.Bills, MemphisIcon.Equipment -> CategoryBadgeShape.TRIANGLE
    MemphisIcon.Spark, MemphisIcon.Ingredient, MemphisIcon.Other -> CategoryBadgeShape.DIAMOND
    else -> CategoryBadgeShape.CIRCLE
}

@Composable
fun MemphisVectorIcon(
    icon: MemphisIcon,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    strokeWidth: Dp = 2.dp,
    contentDescription: String? = null,
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier.size(24.dp)) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val strokePx = strokeWidth.toPx()
        val stroke = Stroke(
            width = strokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )

        fun pt(x: Float, y: Float) = Offset(x * sx, y * sy)

        when (icon) {
            MemphisIcon.Home -> {
                val roof = Path().apply {
                    moveTo(3f * sx, 10.5f * sy)
                    lineTo(12f * sx, 3.5f * sy)
                    lineTo(21f * sx, 10.5f * sy)
                }
                val walls = Path().apply {
                    moveTo(5.5f * sx, 9f * sy)
                    lineTo(5.5f * sx, 20f * sy)
                    lineTo(18.5f * sx, 20f * sy)
                    lineTo(18.5f * sx, 9f * sy)
                }
                val door = Path().apply {
                    moveTo(10f * sx, 20f * sy)
                    lineTo(10f * sx, 14f * sy)
                    lineTo(14f * sx, 14f * sy)
                    lineTo(14f * sx, 20f * sy)
                }
                drawPath(roof, tint, style = stroke)
                drawPath(walls, tint, style = stroke)
                drawPath(door, tint, style = stroke)
            }

            MemphisIcon.History -> {
                drawCircle(
                    color = tint,
                    radius = 8.5f * minOf(sx, sy),
                    center = pt(12f, 12f),
                    style = stroke,
                )
                val hands = Path().apply {
                    moveTo(12f * sx, 7.5f * sy)
                    lineTo(12f * sx, 12f * sy)
                    lineTo(15.5f * sx, 14f * sy)
                }
                drawPath(hands, tint, style = stroke)
            }

            MemphisIcon.Sales -> {
                val awning = Path().apply {
                    moveTo(5.5f * sx, 4.5f * sy)
                    lineTo(18.5f * sx, 4.5f * sy)
                    lineTo(20.5f * sx, 9.5f * sy)
                    lineTo(3.5f * sx, 9.5f * sy)
                    close()
                }
                val body = Path().apply {
                    moveTo(5f * sx, 9.5f * sy)
                    lineTo(5f * sx, 19.5f * sy)
                    lineTo(19f * sx, 19.5f * sy)
                    lineTo(19f * sx, 9.5f * sy)
                }
                drawPath(awning, tint, style = stroke)
                drawPath(body, tint, style = stroke)
                drawLine(tint, pt(9f, 14.5f), pt(15f, 14.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
            }

            MemphisIcon.Settings -> {
                drawCircle(
                    color = tint,
                    radius = 3.2f * minOf(sx, sy),
                    center = pt(12f, 12f),
                    style = stroke,
                )
                drawCircle(
                    color = tint,
                    radius = 7f * minOf(sx, sy),
                    center = pt(12f, 12f),
                    style = stroke,
                )
                for (i in 0 until 8) {
                    val angle = Math.toRadians(i * 45.0)
                    val inner = 7f * minOf(sx, sy)
                    val outer = 9.5f * minOf(sx, sy)
                    val cx = 12f * sx
                    val cy = 12f * sy
                    drawLine(
                        color = tint,
                        start = Offset(cx + (inner * cos(angle)).toFloat(), cy + (inner * sin(angle)).toFloat()),
                        end = Offset(cx + (outer * cos(angle)).toFloat(), cy + (outer * sin(angle)).toFloat()),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round,
                    )
                }
            }

            MemphisIcon.Add -> {
                drawLine(tint, pt(12f, 5f), pt(12f, 19f), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(tint, pt(5f, 12f), pt(19f, 12f), strokeWidth = strokePx, cap = StrokeCap.Round)
            }

            MemphisIcon.Camera -> {
                val body = Path().apply {
                    moveTo(3.5f * sx, 8f * sy)
                    lineTo(7.5f * sx, 8f * sy)
                    lineTo(9f * sx, 5f * sy)
                    lineTo(15f * sx, 5f * sy)
                    lineTo(16.5f * sx, 8f * sy)
                    lineTo(20.5f * sx, 8f * sy)
                    lineTo(20.5f * sx, 19f * sy)
                    lineTo(3.5f * sx, 19f * sy)
                    close()
                }
                drawPath(body, tint, style = stroke)
                drawCircle(
                    color = tint,
                    radius = 3.5f * minOf(sx, sy),
                    center = pt(12f, 13.5f),
                    style = stroke,
                )
            }

            MemphisIcon.ArrowRight -> {
                val r = 9.2f * minOf(sx, sy)
                drawCircle(
                    color = tint.copy(alpha = 0.25f),
                    radius = r,
                    center = pt(12f, 12f),
                    style = Stroke(width = (strokePx * 0.85f).coerceAtLeast(1f)),
                )
                val chevron = Path().apply {
                    moveTo(10.2f * sx, 8f * sy)
                    lineTo(14.5f * sx, 12f * sy)
                    lineTo(10.2f * sx, 16f * sy)
                }
                drawPath(chevron, tint, style = stroke)
            }

            MemphisIcon.Check -> {
                val check = Path().apply {
                    moveTo(4.5f * sx, 12.5f * sy)
                    lineTo(9.5f * sx, 17.5f * sy)
                    lineTo(19.5f * sx, 6.5f * sy)
                }
                drawPath(check, tint, style = stroke)
            }

            MemphisIcon.Back -> {
                drawLine(tint, pt(19.5f, 12f), pt(4.5f, 12f), strokeWidth = strokePx, cap = StrokeCap.Round)
                val head = Path().apply {
                    moveTo(10f * sx, 6.5f * sy)
                    lineTo(4.5f * sx, 12f * sy)
                    lineTo(10f * sx, 17.5f * sy)
                }
                drawPath(head, tint, style = stroke)
            }

            MemphisIcon.Delete -> {
                drawLine(tint, pt(4.5f, 7f), pt(19.5f, 7f), strokeWidth = strokePx, cap = StrokeCap.Round)
                val handle = Path().apply {
                    moveTo(9.5f * sx, 7f * sy)
                    lineTo(9.5f * sx, 4.5f * sy)
                    lineTo(14.5f * sx, 4.5f * sy)
                    lineTo(14.5f * sx, 7f * sy)
                }
                val bin = Path().apply {
                    moveTo(6.5f * sx, 7f * sy)
                    lineTo(7.5f * sx, 19.5f * sy)
                    lineTo(16.5f * sx, 19.5f * sy)
                    lineTo(17.5f * sx, 7f * sy)
                }
                drawPath(handle, tint, style = stroke)
                drawPath(bin, tint, style = stroke)
                drawLine(tint, pt(10.3f, 10.5f), pt(10.3f, 16f), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(tint, pt(13.7f, 10.5f), pt(13.7f, 16f), strokeWidth = strokePx, cap = StrokeCap.Round)
            }

            MemphisIcon.Transfer -> {
                drawLine(tint, pt(5f, 8.5f), pt(19f, 8.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
                val topHead = Path().apply {
                    moveTo(15.5f * sx, 5f * sy)
                    lineTo(19f * sx, 8.5f * sy)
                    lineTo(15.5f * sx, 12f * sy)
                }
                drawLine(tint, pt(19f, 15.5f), pt(5f, 15.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
                val botHead = Path().apply {
                    moveTo(8.5f * sx, 12f * sy)
                    lineTo(5f * sx, 15.5f * sy)
                    lineTo(8.5f * sx, 19f * sy)
                }
                drawPath(topHead, tint, style = stroke)
                drawPath(botHead, tint, style = stroke)
            }

            MemphisIcon.Wallet -> {
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3.5f, 6f),
                    size = Size(17f * sx, 12.5f * sy),
                    cornerRadius = CornerRadius(2.5f * sx, 2.5f * sy),
                    style = stroke,
                )
                drawLine(tint, pt(3.5f, 9.5f), pt(20.5f, 9.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
                val clasp = Path().apply {
                    moveTo(20.5f * sx, 12f * sy)
                    lineTo(15f * sx, 12f * sy)
                    quadraticTo(13.5f * sx, 12f * sy, 13.5f * sx, 14f * sy)
                    quadraticTo(13.5f * sx, 16f * sy, 15f * sx, 16f * sy)
                    lineTo(20.5f * sx, 16f * sy)
                }
                drawPath(clasp, tint, style = stroke)
                drawCircle(tint, radius = 1.2f * minOf(sx, sy), center = pt(16f, 14f))
            }

            MemphisIcon.Spark -> {
                val star = Path().apply {
                    moveTo(12f * sx, 3f * sy)
                    quadraticTo(12f * sx, 12f * sy, 21f * sx, 12f * sy)
                    quadraticTo(12f * sx, 12f * sy, 12f * sx, 21f * sy)
                    quadraticTo(12f * sx, 12f * sy, 3f * sx, 12f * sy)
                    quadraticTo(12f * sx, 12f * sy, 12f * sx, 3f * sy)
                    close()
                }
                drawPath(star, tint, style = stroke)
            }

            MemphisIcon.Food -> {
                // Fork
                drawLine(tint, pt(7.5f, 4.5f), pt(7.5f, 19.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
                val forkHead = Path().apply {
                    moveTo(5.5f * sx, 4.5f * sy)
                    lineTo(5.5f * sx, 9f * sy)
                    quadraticTo(5.5f * sx, 11f * sy, 7.5f * sx, 11f * sy)
                    quadraticTo(9.5f * sx, 11f * sy, 9.5f * sx, 9f * sy)
                    lineTo(9.5f * sx, 4.5f * sy)
                }
                drawPath(forkHead, tint, style = stroke)
                // Spoon
                drawOval(
                    color = tint,
                    topLeft = pt(14f, 4.5f),
                    size = Size(5f * sx, 6.5f * sy),
                    style = stroke,
                )
                drawLine(tint, pt(16.5f, 11f), pt(16.5f, 19.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
            }

            MemphisIcon.Shopping -> {
                val bag = Path().apply {
                    moveTo(5.5f * sx, 8.5f * sy)
                    lineTo(18.5f * sx, 8.5f * sy)
                    lineTo(19.5f * sx, 19.5f * sy)
                    lineTo(4.5f * sx, 19.5f * sy)
                    close()
                }
                val handle = Path().apply {
                    moveTo(9f * sx, 8.5f * sy)
                    quadraticTo(9f * sx, 4f * sy, 12f * sx, 4f * sy)
                    quadraticTo(15f * sx, 4f * sy, 15f * sx, 8.5f * sy)
                }
                drawPath(bag, tint, style = stroke)
                drawPath(handle, tint, style = stroke)
            }

            MemphisIcon.Transport -> {
                drawCircle(tint, radius = 2.2f * minOf(sx, sy), center = pt(6.5f, 17.5f), style = stroke)
                drawCircle(tint, radius = 2.2f * minOf(sx, sy), center = pt(17.5f, 6.5f), style = stroke)
                val route = Path().apply {
                    moveTo(8.7f * sx, 17.5f * sy)
                    lineTo(15.5f * sx, 17.5f * sy)
                    quadraticTo(18f * sx, 17.5f * sy, 18f * sx, 14.5f * sy)
                    quadraticTo(18f * sx, 12f * sy, 12f * sx, 12f * sy)
                    quadraticTo(6f * sx, 12f * sy, 6f * sx, 9.2f * sy)
                    quadraticTo(6f * sx, 6.5f * sy, 9f * sx, 6.5f * sy)
                    lineTo(15.3f * sx, 6.5f * sy)
                }
                drawPath(route, tint, style = stroke)
            }

            MemphisIcon.Bills -> {
                val bolt = Path().apply {
                    moveTo(13f * sx, 3.5f * sy)
                    lineTo(6f * sx, 13f * sy)
                    lineTo(12f * sx, 13f * sy)
                    lineTo(11f * sx, 20.5f * sy)
                    lineTo(18f * sx, 11f * sy)
                    lineTo(12f * sx, 11f * sy)
                    close()
                }
                drawPath(bolt, tint, style = stroke)
            }

            MemphisIcon.Health -> {
                val heart = Path().apply {
                    moveTo(12f * sx, 19.5f * sy)
                    lineTo(5f * sx, 12.5f * sy)
                    cubicTo(3f * sx, 10.5f * sy, 3.5f * sx, 6.5f * sy, 7f * sx, 5.5f * sy)
                    cubicTo(9.5f * sx, 4.8f * sy, 11.2f * sx, 6.3f * sy, 12f * sx, 7.8f * sy)
                    cubicTo(12.8f * sx, 6.3f * sy, 14.5f * sx, 4.8f * sy, 17f * sx, 5.5f * sy)
                    cubicTo(20.5f * sx, 6.5f * sy, 21f * sx, 10.5f * sy, 19f * sx, 12.5f * sy)
                    close()
                }
                drawPath(heart, tint, style = stroke)
            }

            MemphisIcon.Ingredient -> {
                drawLine(tint, pt(4f, 10f), pt(20f, 10f), strokeWidth = strokePx, cap = StrokeCap.Round)
                val basket = Path().apply {
                    moveTo(5.5f * sx, 10f * sy)
                    lineTo(7f * sx, 18.5f * sy)
                    lineTo(17f * sx, 18.5f * sy)
                    lineTo(18.5f * sx, 10f * sy)
                }
                drawPath(basket, tint, style = stroke)
                drawLine(tint, pt(8f, 10f), pt(10.5f, 5f), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(tint, pt(16f, 10f), pt(13.5f, 5f), strokeWidth = strokePx, cap = StrokeCap.Round)
            }

            MemphisIcon.Packaging -> {
                val cube = Path().apply {
                    moveTo(12f * sx, 4f * sy)
                    lineTo(19f * sx, 8f * sy)
                    lineTo(19f * sx, 16f * sy)
                    lineTo(12f * sx, 20f * sy)
                    lineTo(5f * sx, 16f * sy)
                    lineTo(5f * sx, 8f * sy)
                    close()
                }
                drawPath(cube, tint, style = stroke)
                drawLine(tint, pt(5f, 8f), pt(12f, 12f), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(tint, pt(19f, 8f), pt(12f, 12f), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(tint, pt(12f, 12f), pt(12f, 20f), strokeWidth = strokePx, cap = StrokeCap.Round)
            }

            MemphisIcon.Equipment -> {
                val wrench = Path().apply {
                    moveTo(14.5f * sx, 6f * sy)
                    lineTo(12.5f * sx, 8f * sy)
                    lineTo(16f * sx, 11.5f * sy)
                    lineTo(18f * sx, 9.5f * sy)
                    cubicTo(19.5f * sx, 11.5f * sy, 18.5f * sx, 14.2f * sy, 16.5f * sx, 15f * sy)
                    cubicTo(15f * sx, 15.6f * sy, 13.5f * sx, 15.2f * sy, 12.5f * sx, 14.2f * sy)
                    lineTo(7f * sx, 19.5f * sy)
                    cubicTo(5.8f * sx, 20.3f * sy, 4.2f * sx, 18.7f * sy, 5f * sx, 17.5f * sy)
                    lineTo(10.5f * sx, 12f * sy)
                    cubicTo(9.5f * sx, 11f * sy, 9f * sx, 9.5f * sy, 9.6f * sx, 8f * sy)
                    cubicTo(10.4f * sx, 6f * sy, 12.8f * sx, 5f * sy, 14.5f * sx, 6f * sy)
                }
                drawPath(wrench, tint, style = stroke)
            }

            MemphisIcon.Ops -> {
                drawCircle(
                    color = tint,
                    radius = 8f * minOf(sx, sy),
                    center = pt(12f, 12f),
                    style = stroke,
                )
                drawLine(tint, pt(12f, 7.5f), pt(12f, 16.5f), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(tint, pt(9.5f, 10f), pt(14.5f, 10f), strokeWidth = strokePx, cap = StrokeCap.Round)
                drawLine(tint, pt(9.5f, 14f), pt(14.5f, 14f), strokeWidth = strokePx, cap = StrokeCap.Round)
            }

            MemphisIcon.Other -> {
                val tag = Path().apply {
                    moveTo(4.5f * sx, 12f * sy)
                    lineTo(12f * sx, 4.5f * sy)
                    lineTo(19.5f * sx, 4.5f * sy)
                    lineTo(19.5f * sx, 12f * sy)
                    lineTo(12f * sx, 19.5f * sy)
                    close()
                }
                drawPath(tag, tint, style = stroke)
                drawCircle(tint, radius = 1.4f * minOf(sx, sy), center = pt(15.5f, 8.5f))
            }

            MemphisIcon.BookOpen -> {
                // Open book matching mockup: straight outer edges, gentle top curve dipping to center spine
                val leftPage = Path().apply {
                    moveTo(12f * sx, 6.2f * sy)
                    cubicTo(10f * sx, 4.6f * sy, 6.2f * sx, 4.6f * sy, 3.5f * sx, 5.4f * sy)
                    lineTo(3.5f * sx, 17.8f * sy)
                    cubicTo(6.2f * sx, 17f * sy, 10f * sx, 17f * sy, 12f * sx, 18.6f * sy)
                }
                val rightPage = Path().apply {
                    moveTo(12f * sx, 6.2f * sy)
                    cubicTo(14f * sx, 4.6f * sy, 17.8f * sx, 4.6f * sy, 20.5f * sx, 5.4f * sy)
                    lineTo(20.5f * sx, 17.8f * sy)
                    cubicTo(17.8f * sx, 17f * sy, 14f * sx, 17f * sy, 12f * sx, 18.6f * sy)
                }
                drawPath(leftPage, tint, style = stroke)
                drawPath(rightPage, tint, style = stroke)
                drawLine(tint, pt(12f, 6.2f), pt(12f, 18.6f), strokeWidth = strokePx, cap = StrokeCap.Round)
            }

            MemphisIcon.Partners -> {
                // Two-person group silhouettes matching mockup
                drawCircle(tint, radius = 3.0f * minOf(sx, sy), center = pt(8.6f, 8.2f), style = stroke)
                val body1 = Path().apply {
                    moveTo(3.2f * sx, 19.2f * sy)
                    cubicTo(3.2f * sx, 15.2f * sy, 5.6f * sx, 13.4f * sy, 8.6f * sx, 13.4f * sy)
                    cubicTo(11.6f * sx, 13.4f * sy, 14f * sx, 15.2f * sy, 14f * sx, 19.2f * sy)
                }
                drawPath(body1, tint, style = stroke)
                drawCircle(tint, radius = 2.4f * minOf(sx, sy), center = pt(16.2f, 9.2f), style = stroke)
                val body2 = Path().apply {
                    moveTo(15.2f * sx, 13.8f * sy)
                    cubicTo(18.2f * sx, 13.8f * sy, 20.8f * sx, 15.4f * sy, 20.8f * sx, 19.2f * sy)
                }
                drawPath(body2, tint, style = stroke)
            }

            MemphisIcon.Tag -> {
                // Angled price tag pointing bottom-right with dot hole top-left
                val tag = Path().apply {
                    moveTo(4.5f * sx, 5.2f * sy)
                    cubicTo(4.5f * sx, 4.4f * sy, 4.9f * sx, 4f * sy, 5.7f * sx, 4f * sy)
                    lineTo(11.2f * sx, 4f * sy)
                    lineTo(19.8f * sx, 12.6f * sy)
                    lineTo(12.6f * sx, 19.8f * sy)
                    lineTo(4.5f * sx, 11.7f * sy)
                    close()
                }
                drawPath(tag, tint, style = stroke)
                drawCircle(tint, radius = 1.45f * minOf(sx, sy), center = pt(8.4f, 8.4f))
            }

            MemphisIcon.CategoriesShapes -> {
                // Triangle centered on top, rounded square bottom-left, circle bottom-right
                val tri = Path().apply {
                    moveTo(12f * sx, 3.8f * sy)
                    lineTo(16.2f * sx, 10.6f * sy)
                    lineTo(7.8f * sx, 10.6f * sy)
                    close()
                }
                drawPath(tri, tint, style = stroke)
                drawRoundRect(
                    color = tint,
                    topLeft = pt(4.6f, 13.6f),
                    size = Size(5.8f * sx, 5.8f * sy),
                    cornerRadius = CornerRadius(1.2f * minOf(sx, sy)),
                    style = stroke,
                )
                drawCircle(
                    color = tint,
                    radius = 3.0f * minOf(sx, sy),
                    center = pt(16.6f, 16.5f),
                    style = stroke,
                )
            }

            MemphisIcon.ScanFocus -> {
                // 4 rounded L-corner viewfinder brackets + crisp inner camera body
                val tl = Path().apply {
                    moveTo(3.8f * sx, 8.8f * sy)
                    lineTo(3.8f * sx, 6f * sy)
                    quadraticTo(3.8f * sx, 3.8f * sy, 6f * sx, 3.8f * sy)
                    lineTo(8.8f * sx, 3.8f * sy)
                }
                val tr = Path().apply {
                    moveTo(15.2f * sx, 3.8f * sy)
                    lineTo(18f * sx, 3.8f * sy)
                    quadraticTo(20.2f * sx, 3.8f * sy, 20.2f * sx, 6f * sy)
                    lineTo(20.2f * sx, 8.8f * sy)
                }
                val br = Path().apply {
                    moveTo(20.2f * sx, 15.2f * sy)
                    lineTo(20.2f * sx, 18f * sy)
                    quadraticTo(20.2f * sx, 20.2f * sy, 18f * sx, 20.2f * sy)
                    lineTo(15.2f * sx, 20.2f * sy)
                }
                val bl = Path().apply {
                    moveTo(8.8f * sx, 20.2f * sy)
                    lineTo(6f * sx, 20.2f * sy)
                    quadraticTo(3.8f * sx, 20.2f * sy, 3.8f * sx, 18f * sy)
                    lineTo(3.8f * sx, 15.2f * sy)
                }
                drawPath(tl, tint, style = stroke)
                drawPath(tr, tint, style = stroke)
                drawPath(br, tint, style = stroke)
                drawPath(bl, tint, style = stroke)
                val innerStroke = Stroke(width = (strokePx * 0.85f).coerceAtLeast(1.2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val cam = Path().apply {
                    moveTo(7.8f * sx, 10.6f * sy)
                    lineTo(9.8f * sx, 10.6f * sy)
                    lineTo(10.6f * sx, 8.8f * sy)
                    lineTo(13.4f * sx, 8.8f * sy)
                    lineTo(14.2f * sx, 10.6f * sy)
                    lineTo(16.2f * sx, 10.6f * sy)
                    lineTo(16.2f * sx, 15.6f * sy)
                    lineTo(7.8f * sx, 15.6f * sy)
                    close()
                }
                drawPath(cam, tint, style = innerStroke)
                drawCircle(tint, radius = 1.6f * minOf(sx, sy), center = pt(12f, 13.1f), style = innerStroke)
            }

            MemphisIcon.Bell -> {
                // Notification bell with top knob and bottom clapper arc matching mockup
                drawArc(
                    color = tint,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(10.6f, 2.8f),
                    size = Size(2.8f * sx, 2.6f * sy),
                    style = stroke,
                )
                val dome = Path().apply {
                    moveTo(18f * sx, 14.8f * sy)
                    lineTo(18f * sx, 10.2f * sy)
                    cubicTo(18f * sx, 6.6f * sy, 15.4f * sx, 4.4f * sy, 12f * sx, 4.4f * sy)
                    cubicTo(8.6f * sx, 4.4f * sy, 6f * sx, 6.6f * sy, 6f * sx, 10.2f * sy)
                    lineTo(6f * sx, 14.8f * sy)
                    lineTo(4.2f * sx, 17f * sy)
                    lineTo(19.8f * sx, 17f * sy)
                    close()
                }
                drawPath(dome, tint, style = stroke)
                drawArc(
                    color = tint,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = pt(9.8f, 16.4f),
                    size = Size(4.4f * sx, 3.6f * sy),
                    style = stroke,
                )
            }

            MemphisIcon.Spreadsheet -> {
                // Rounded rect with 3-row x 2-col spreadsheet grid matching mockup
                drawRoundRect(
                    color = tint,
                    topLeft = pt(3.8f, 4.6f),
                    size = Size(16.4f * sx, 14.8f * sy),
                    cornerRadius = CornerRadius(2.4f * minOf(sx, sy)),
                    style = stroke,
                )
                val thinStroke = (strokePx * 0.85f).coerceAtLeast(1.2f)
                drawLine(tint, pt(3.8f, 9.6f), pt(20.2f, 9.6f), strokeWidth = thinStroke)
                drawLine(tint, pt(3.8f, 14.5f), pt(20.2f, 14.5f), strokeWidth = thinStroke)
                drawLine(tint, pt(9.6f, 9.6f), pt(9.6f, 19.4f), strokeWidth = thinStroke)
            }

            MemphisIcon.JsonFile -> {
                // Document outline with folded top-right corner L-line + centered <> brackets
                val doc = Path().apply {
                    moveTo(5.8f * sx, 3.8f * sy)
                    lineTo(14.2f * sx, 3.8f * sy)
                    lineTo(18.6f * sx, 8.2f * sy)
                    lineTo(18.6f * sx, 20.2f * sy)
                    lineTo(5.8f * sx, 20.2f * sy)
                    close()
                }
                drawPath(doc, tint, style = stroke)
                val fold = Path().apply {
                    moveTo(14.2f * sx, 3.8f * sy)
                    lineTo(14.2f * sx, 8.2f * sy)
                    lineTo(18.6f * sx, 8.2f * sy)
                }
                drawPath(fold, tint, style = stroke)
                val thinStroke = Stroke(width = (strokePx * 0.9f).coerceAtLeast(1.2f), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val leftAngle = Path().apply {
                    moveTo(10.6f * sx, 11.4f * sy)
                    lineTo(8.5f * sx, 13.8f * sy)
                    lineTo(10.6f * sx, 16.2f * sy)
                }
                val rightAngle = Path().apply {
                    moveTo(13.8f * sx, 11.4f * sy)
                    lineTo(15.9f * sx, 13.8f * sy)
                    lineTo(13.8f * sx, 16.2f * sy)
                }
                drawPath(leftAngle, tint, style = thinStroke)
                drawPath(rightAngle, tint, style = thinStroke)
            }

            MemphisIcon.RefreshCycle -> {
                // Two smooth opposing circular arrows forming a crisp ring matching mockup
                val topLeft = pt(5f, 5f)
                val arcSize = Size(14f * sx, 14f * sy)
                drawArc(
                    color = tint,
                    startAngle = 205f,
                    sweepAngle = 135f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke,
                )
                val topArrow = Path().apply {
                    moveTo(17.8f * sx, 4.6f * sy)
                    lineTo(18.2f * sx, 8.1f * sy)
                    lineTo(14.8f * sx, 7.8f * sy)
                }
                drawPath(topArrow, tint, style = stroke)
                drawArc(
                    color = tint,
                    startAngle = 25f,
                    sweepAngle = 135f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = stroke,
                )
                val bottomArrow = Path().apply {
                    moveTo(6.2f * sx, 19.4f * sy)
                    lineTo(5.8f * sx, 15.9f * sy)
                    lineTo(9.2f * sx, 16.2f * sy)
                }
                drawPath(bottomArrow, tint, style = stroke)
            }

            MemphisIcon.Undo -> {
                // Counter-clockwise circular undo arrow
                drawArc(
                    color = tint,
                    startAngle = 195f,
                    sweepAngle = 255f,
                    useCenter = false,
                    topLeft = pt(5f, 5f),
                    size = Size(14f * sx, 14f * sy),
                    style = stroke,
                )
                val arrowHead = Path().apply {
                    moveTo(5.2f * sx, 5.2f * sy)
                    lineTo(5.2f * sx, 9.8f * sy)
                    lineTo(9.8f * sx, 9.8f * sy)
                }
                drawPath(arrowHead, tint, style = stroke)
            }

            MemphisIcon.ChevronRight -> {
                // Clean bare chevron matching mockup (no surrounding circle)
                val chevron = Path().apply {
                    moveTo(9.2f * sx, 6.2f * sy)
                    lineTo(15.2f * sx, 12f * sy)
                    lineTo(9.2f * sx, 17.8f * sy)
                }
                drawPath(chevron, tint, style = stroke)
            }
        }
    }
}

@Composable
fun CategoryGlyph(
    iconKey: String,
    colorKey: String = "yellow",
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    shape: CategoryBadgeShape = shapeForCategoryKey(iconKey),
    iconTint: Color = MemphisTheme.colors.onMemphisAccent,
) {
    val colors = MemphisTheme.colors
    val fill = colors.resolveAccent(colorKey)
    val icon = categoryIconForKey(iconKey)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawGeometricBadge(
                shape = shape,
                fillColor = fill,
                borderColor = colors.border,
                shadowColor = colors.shadow,
                borderWidthPx = 2.dp.toPx(),
                shadowOffsetPx = 2.dp.toPx(),
            )
        }
        val iconSize = if (shape == CategoryBadgeShape.TRIANGLE || shape == CategoryBadgeShape.DIAMOND) {
            size * 0.42f
        } else {
            size * 0.48f
        }
        val yOffset = if (shape == CategoryBadgeShape.TRIANGLE) 2.dp else (-1).dp
        MemphisVectorIcon(
            icon = icon,
            tint = iconTint,
            strokeWidth = 2.dp,
            modifier = Modifier
                .offset(x = (-1).dp, y = yOffset)
                .size(iconSize),
        )
    }
}

private fun DrawScope.drawGeometricBadge(
    shape: CategoryBadgeShape,
    fillColor: Color,
    borderColor: Color,
    shadowColor: Color,
    borderWidthPx: Float,
    shadowOffsetPx: Float,
) {
    val inset = borderWidthPx / 2f
    val w = size.width - shadowOffsetPx - borderWidthPx
    val h = size.height - shadowOffsetPx - borderWidthPx
    val stroke = Stroke(width = borderWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)

    when (shape) {
        CategoryBadgeShape.CIRCLE -> {
            val r = minOf(w, h) / 2f
            val center = Offset(inset + r, inset + r)
            drawCircle(shadowColor, radius = r, center = center + Offset(shadowOffsetPx, shadowOffsetPx))
            drawCircle(fillColor, radius = r, center = center)
            drawCircle(borderColor, radius = r, center = center, style = stroke)
        }

        CategoryBadgeShape.SQUARE -> {
            val corner = CornerRadius(minOf(w, h) * 0.24f, minOf(w, h) * 0.24f)
            val topLeft = Offset(inset, inset)
            val rectSize = Size(w, h)
            drawRoundRect(shadowColor, topLeft + Offset(shadowOffsetPx, shadowOffsetPx), rectSize, corner)
            drawRoundRect(fillColor, topLeft, rectSize, corner)
            drawRoundRect(borderColor, topLeft, rectSize, corner, style = stroke)
        }

        CategoryBadgeShape.TRIANGLE -> {
            fun buildTriangle(dx: Float, dy: Float): Path = Path().apply {
                moveTo(inset + w / 2f + dx, inset + dy)
                lineTo(inset + w + dx, inset + h * 0.92f + dy)
                lineTo(inset + dx, inset + h * 0.92f + dy)
                close()
            }
            drawPath(buildTriangle(shadowOffsetPx, shadowOffsetPx), shadowColor)
            val fillPath = buildTriangle(0f, 0f)
            drawPath(fillPath, fillColor)
            drawPath(fillPath, borderColor, style = stroke)
        }

        CategoryBadgeShape.DIAMOND -> {
            val cx = inset + w / 2f
            val cy = inset + h / 2f
            val halfW = w * 0.48f
            val halfH = h * 0.48f
            fun buildDiamond(dx: Float, dy: Float): Path = Path().apply {
                moveTo(cx + dx, cy - halfH + dy)
                lineTo(cx + halfW + dx, cy + dy)
                lineTo(cx + dx, cy + halfH + dy)
                lineTo(cx - halfW + dx, cy + dy)
                close()
            }
            drawPath(buildDiamond(shadowOffsetPx, shadowOffsetPx), shadowColor)
            val fillPath = buildDiamond(0f, 0f)
            drawPath(fillPath, fillColor)
            drawPath(fillPath, borderColor, style = stroke)
        }
    }
}

/**
 * Compose Canvas vector matching the Kasaku launcher brand mark:
 * optional split cream/yellow rounded tile + yellow coin peeking out of a folded teal wallet
 * with a coral clasp dot and crisp #141414 Memphis borders.
 */
@Composable
fun KasakuLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    showBackgroundTile: Boolean = true,
) {
    val shadowInk = MemphisOnAccentInk
    val cream = Color(0xFFFAF6EE)
    val yellow = Color(0xFFFFD23F)
    val teal = Color(0xFF2EC4B6)
    val tealLight = Color(0xFF3CD4C5)
    val coral = Color(0xFFFF6B9D)

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Kasaku logo" },
    ) {
        val shadowOffset = 2.dp.toPx()
        val strokePx = 2.dp.toPx()
        val stroke = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)

        if (showBackgroundTile) {
            val tileSize = Size(this.size.width - shadowOffset - strokePx, this.size.height - shadowOffset - strokePx)
            val tileCorner = CornerRadius(tileSize.width * 0.24f, tileSize.height * 0.24f)
            val tileTopLeft = Offset(strokePx / 2f, strokePx / 2f)

            drawRoundRect(
                color = shadowInk,
                topLeft = tileTopLeft + Offset(shadowOffset, shadowOffset),
                size = tileSize,
                cornerRadius = tileCorner,
            )

            val tilePath = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = Rect(tileTopLeft, tileSize),
                        cornerRadius = tileCorner,
                    ),
                )
            }
            withTransform({ clipPath(tilePath) }) {
                drawRect(color = cream, topLeft = tileTopLeft, size = tileSize)
                val yellowHalf = Path().apply {
                    moveTo(tileTopLeft.x + tileSize.width, tileTopLeft.y + tileSize.height * 0.20f)
                    lineTo(tileTopLeft.x + tileSize.width, tileTopLeft.y + tileSize.height)
                    lineTo(tileTopLeft.x + tileSize.width * 0.20f, tileTopLeft.y + tileSize.height)
                    close()
                }
                drawPath(yellowHalf, yellow)
                drawLine(
                    color = shadowInk,
                    start = Offset(tileTopLeft.x + tileSize.width, tileTopLeft.y + tileSize.height * 0.20f),
                    end = Offset(tileTopLeft.x + tileSize.width * 0.20f, tileTopLeft.y + tileSize.height),
                    strokeWidth = strokePx * 0.85f,
                )
            }
            drawRoundRect(
                color = shadowInk,
                topLeft = tileTopLeft,
                size = tileSize,
                cornerRadius = tileCorner,
                style = stroke,
            )
        }

        // Foreground wallet & coin on 108-unit coordinate system matching ic_launcher_foreground.xml
        val scale = minOf(this.size.width, this.size.height) / 108f

        // Peeking yellow coin shadow + fill + vertical mark
        val coinCenter = Offset(59f * scale, 36f * scale)
        val coinRadius = 11.5f * scale
        drawCircle(
            color = shadowInk,
            radius = coinRadius,
            center = coinCenter + Offset(2.5f * scale, 2f * scale),
        )
        drawCircle(color = yellow, radius = coinRadius, center = coinCenter)
        drawCircle(color = shadowInk, radius = coinRadius, center = coinCenter, style = stroke)
        drawLine(
            color = shadowInk,
            start = Offset(59f * scale, 31f * scale),
            end = Offset(59f * scale, 39f * scale),
            strokeWidth = strokePx * 0.9f,
            cap = StrokeCap.Round,
        )

        // Wallet hard offset shadow
        val walletTopLeft = Offset(25f * scale, 38f * scale)
        val walletSize = Size(54f * scale, 40f * scale)
        val walletCorner = CornerRadius(7f * scale, 7f * scale)
        drawRoundRect(
            color = shadowInk,
            topLeft = walletTopLeft + Offset(3f * scale, 3f * scale),
            size = walletSize,
            cornerRadius = walletCorner,
        )

        // Teal folded wallet body
        drawRoundRect(
            color = teal,
            topLeft = walletTopLeft,
            size = walletSize,
            cornerRadius = walletCorner,
        )
        drawRoundRect(
            color = shadowInk,
            topLeft = walletTopLeft,
            size = walletSize,
            cornerRadius = walletCorner,
            style = stroke,
        )

        // Top fold crease
        drawLine(
            color = shadowInk,
            start = Offset(26f * scale, 45f * scale),
            end = Offset(78f * scale, 45f * scale),
            strokeWidth = strokePx * 0.85f,
            cap = StrokeCap.Round,
        )

        // Clasp flap
        val claspPath = Path().apply {
            moveTo(58f * scale, 52f * scale)
            lineTo(81f * scale, 52f * scale)
            lineTo(81f * scale, 66f * scale)
            lineTo(58f * scale, 66f * scale)
            quadraticTo(51f * scale, 66f * scale, 51f * scale, 59f * scale)
            quadraticTo(51f * scale, 52f * scale, 58f * scale, 52f * scale)
            close()
        }
        drawPath(claspPath, tealLight)
        drawPath(claspPath, shadowInk, style = stroke)

        // Coral clasp dot
        val dotCenter = Offset(59f * scale, 59f * scale)
        val dotRadius = 4.2f * scale
        drawCircle(color = coral, radius = dotRadius, center = dotCenter)
        drawCircle(color = shadowInk, radius = dotRadius, center = dotCenter, style = stroke)
    }
}
