package com.yg.vodtv

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* ========================= 手机端独立设计系统：Obsidian Gold =========================
 * 完全隔离于 TV 端 Theme.kt，采用深炭灰阶表面分层 + 暖琥珀流金点缀，
 * 全部半透明暗玻璃效果均使用纯色与渐变实现，零新增依赖，兼容 minSdk = 21。
 */

object PhoneTokens {
    // 背景层级
    val BgBase = Color(0xFF09090B)
    val BgElevated = Color(0xFF0E0E12)

    // 无框表面
    val Surface1 = Color(0xFF131318)
    val Surface2 = Color(0xFF1B1B22)
    val Surface3 = Color(0xFF25252E)

    // 暗玻璃模拟
    val GlassDark = Color(0xCC121218)
    val GlassBar = Color(0xEE111116)
    val Scrim = Color(0xA8050508)

    // 品牌主色
    val Gold = Color(0xFFF5B942)
    val GoldLight = Color(0xFFFAD472)
    val GoldDeep = Color(0xFFDD9320)

    // 柔金层次
    val GoldSoft = Color(0x1FF5B942)
    val GoldGlow = Color(0x1CF5B942)
    val GoldBorder = Color(0x4DF5B942)

    // 文字层级
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)
    val OnGold = Color(0xFF1C1306)

    // 语义与发丝
    val OkGreen = Color(0xFF34D399)
    val ErrRed = Color(0xFFF87171)
    val LiveDot = Color(0xFFEF4444)
    val Hairline = Color(0x14FFFFFF)

    // 圆角体系
    val R_XS = 6.dp
    val R_SM = 10.dp
    val R_MD = 12.dp
    val R_LG = 16.dp
    val R_XL = 24.dp
    val R_PILL = 999.dp

    // 字阶体系
    val Display = 20.sp
    val TitleLg = 17.sp
    val TitleMd = 15.sp
    val Body = 13.sp
    val Caption = 11.sp
    val Micro = 10.sp

    // 间距栅格
    val SpaceXS = 4.dp
    val SpaceSM = 8.dp
    val SpaceMD = 12.dp
    val SpaceLG = 16.dp
    val SpaceXL = 24.dp

    // 动画时长（毫秒）
    const val AnimFast = 150
    const val AnimStd = 240
    const val AnimPulse = 900
}

/* ========================= 手机端品牌标识 ========================= */

/** 28dp 圆角暖金渐变播放徽标 + YG 影视 */
@Composable
fun PhoneBrandMark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.linearGradient(listOf(PhoneTokens.GoldLight, PhoneTokens.GoldDeep))),
            contentAlignment = Alignment.Center
        ) {
            PhonePlayIcon(PhoneTokens.OnGold, 13.dp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "YG",
                color = PhoneTokens.Gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.4.sp
            )
            Text(
                " 影视",
                color = PhoneTokens.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/* ========================= 手机端自绘矢量图标 =========================
 * 统一 24dp 视口比例，线宽 size.minDimension * 0.088f，圆头圆角收笔。
 */

/** 导航图标：点播（双态） */
@Composable
fun PhoneVodIcon(color: Color, filled: Boolean = false, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val r = CornerRadius(w * 0.16f, w * 0.16f)
        val topLeft = Offset(w * 0.12f, h * 0.18f)
        val rectSize = Size(w * 0.76f, h * 0.64f)
        if (filled) {
            drawRoundRect(color = color, topLeft = topLeft, size = rectSize, cornerRadius = r, style = Fill)
        } else {
            drawRoundRect(
                color = color,
                topLeft = topLeft,
                size = rectSize,
                cornerRadius = r,
                style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        val p = Path().apply {
            moveTo(w * 0.43f, h * 0.36f)
            lineTo(w * 0.65f, h * 0.50f)
            lineTo(w * 0.43f, h * 0.64f)
            close()
        }
        drawPath(p, color = if (filled) PhoneTokens.OnGold else color, style = Fill)
    }
}

/** 导航图标：直播（双态） */
@Composable
fun PhoneLiveIcon(color: Color, filled: Boolean = false, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        drawLine(color, Offset(w * 0.36f, h * 0.13f), Offset(w * 0.50f, h * 0.27f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.64f, h * 0.13f), Offset(w * 0.50f, h * 0.27f), strokeWidth = sw, cap = StrokeCap.Round)
        val r = CornerRadius(w * 0.15f, w * 0.15f)
        val topLeft = Offset(w * 0.12f, h * 0.27f)
        val rectSize = Size(w * 0.76f, h * 0.51f)
        if (filled) {
            drawRoundRect(color = color, topLeft = topLeft, size = rectSize, cornerRadius = r, style = Fill)
            drawCircle(color = PhoneTokens.OnGold, radius = w * 0.075f, center = Offset(w * 0.36f, h * 0.525f))
            drawLine(
                color = PhoneTokens.OnGold,
                start = Offset(w * 0.52f, h * 0.525f),
                end = Offset(w * 0.72f, h * 0.525f),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        } else {
            drawRoundRect(
                color = color,
                topLeft = topLeft,
                size = rectSize,
                cornerRadius = r,
                style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        drawLine(color, Offset(w * 0.34f, h * 0.88f), Offset(w * 0.66f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

/** 导航图标：搜索（双态） */
@Composable
fun PhoneSearchIcon(color: Color, filled: Boolean = false, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * (if (filled) 0.105f else 0.088f)
        val center = Offset(w * 0.44f, h * 0.44f)
        val radius = w * 0.28f
        if (filled) {
            drawCircle(color = color.copy(alpha = 0.22f), radius = radius, center = center)
        }
        drawCircle(
            color = color,
            radius = radius,
            center = center,
            style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawLine(
            color = color,
            start = Offset(w * 0.65f, h * 0.65f),
            end = Offset(w * 0.85f, h * 0.85f),
            strokeWidth = sw,
            cap = StrokeCap.Round
        )
    }
}

/** 导航图标：工具（双态四宫格） */
@Composable
fun PhoneToolsIcon(color: Color, filled: Boolean = false, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val boxSize = Size(w * 0.30f, h * 0.30f)
        val r = CornerRadius(w * 0.08f, w * 0.08f)
        val style = if (filled) Fill else Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val offsets = listOf(
            Offset(w * 0.14f, h * 0.14f),
            Offset(w * 0.56f, h * 0.14f),
            Offset(w * 0.14f, h * 0.56f),
            Offset(w * 0.56f, h * 0.56f)
        )
        offsets.forEach { topLeft ->
            drawRoundRect(color = color, topLeft = topLeft, size = boxSize, cornerRadius = r, style = style)
        }
    }
}

/** 功能图标：右箭头 */
@Composable
fun PhoneChevronRightIcon(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val p = Path().apply {
            moveTo(w * 0.38f, h * 0.22f)
            lineTo(w * 0.66f, h * 0.50f)
            lineTo(w * 0.38f, h * 0.78f)
        }
        drawPath(p, color = color, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** 功能图标：选集排序（正/倒序） */
@Composable
fun PhoneSortIcon(color: Color, ascending: Boolean = true, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.14f, h * 0.28f), Offset(w * 0.52f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.14f, h * 0.50f), Offset(w * 0.44f, h * 0.50f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.14f, h * 0.72f), Offset(w * 0.36f, h * 0.72f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.72f, h * 0.22f), Offset(w * 0.72f, h * 0.78f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            if (ascending) {
                moveTo(w * 0.58f, h * 0.64f)
                lineTo(w * 0.72f, h * 0.78f)
                lineTo(w * 0.86f, h * 0.64f)
            } else {
                moveTo(w * 0.58f, h * 0.36f)
                lineTo(w * 0.72f, h * 0.22f)
                lineTo(w * 0.86f, h * 0.36f)
            }
        }
        drawPath(arrow, color = color, style = stroke)
    }
}

/** 功能图标：继续观看历史时钟 */
@Composable
fun PhoneHistoryIcon(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val pad = w * 0.15f
        drawArc(
            color = color,
            startAngle = -140f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2f, h - pad * 2f),
            style = stroke
        )
        val arrow = Path().apply {
            moveTo(w * 0.14f, h * 0.22f)
            lineTo(w * 0.18f, h * 0.40f)
            lineTo(w * 0.36f, h * 0.36f)
        }
        drawPath(arrow, color = color, style = stroke)
        val hands = Path().apply {
            moveTo(w * 0.50f, h * 0.32f)
            lineTo(w * 0.50f, h * 0.52f)
            lineTo(w * 0.64f, h * 0.60f)
        }
        drawPath(hands, color = color, style = stroke)
    }
}

/** 功能图标：倍速仪表盘 */
@Composable
fun PhoneSpeedIcon(color: Color, size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val pad = w * 0.14f
        drawArc(
            color = color,
            startAngle = 150f,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2f, h - pad * 2f),
            style = stroke
        )
        drawLine(color, Offset(w * 0.50f, h * 0.58f), Offset(w * 0.70f, h * 0.38f), strokeWidth = sw, cap = StrokeCap.Round)
        drawCircle(color = color, radius = w * 0.06f, center = Offset(w * 0.50f, h * 0.58f))
    }
}

/** 功能图标：线路/信号 */
@Composable
fun PhoneSignalIcon(color: Color, size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        drawLine(color, Offset(w * 0.22f, h * 0.78f), Offset(w * 0.22f, h * 0.60f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.42f, h * 0.78f), Offset(w * 0.42f, h * 0.46f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.62f, h * 0.78f), Offset(w * 0.62f, h * 0.34f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.82f, h * 0.78f), Offset(w * 0.82f, h * 0.22f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

/** 功能图标：清除缓存 */
@Composable
fun PhoneTrashIcon(color: Color, size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.18f, h * 0.28f), Offset(w * 0.82f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
        val handle = Path().apply {
            moveTo(w * 0.36f, h * 0.28f)
            lineTo(w * 0.39f, h * 0.16f)
            lineTo(w * 0.61f, h * 0.16f)
            lineTo(w * 0.64f, h * 0.28f)
        }
        drawPath(handle, color = color, style = stroke)
        val body = Path().apply {
            moveTo(w * 0.25f, h * 0.28f)
            lineTo(w * 0.30f, h * 0.82f)
            lineTo(w * 0.70f, h * 0.82f)
            lineTo(w * 0.75f, h * 0.28f)
        }
        drawPath(body, color = color, style = stroke)
        drawLine(color, Offset(w * 0.43f, h * 0.44f), Offset(w * 0.44f, h * 0.68f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(color, Offset(w * 0.57f, h * 0.44f), Offset(w * 0.56f, h * 0.68f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

/** 功能图标：检查更新 */
@Composable
fun PhoneUpdateIcon(color: Color, size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(color, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.62f), strokeWidth = sw, cap = StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.32f, h * 0.46f)
            lineTo(w * 0.50f, h * 0.64f)
            lineTo(w * 0.68f, h * 0.46f)
        }
        drawPath(arrow, color = color, style = stroke)
        val tray = Path().apply {
            moveTo(w * 0.20f, h * 0.64f)
            lineTo(w * 0.20f, h * 0.80f)
            lineTo(w * 0.80f, h * 0.80f)
            lineTo(w * 0.80f, h * 0.64f)
        }
        drawPath(tray, color = color, style = stroke)
    }
}

/** 功能图标：刷新 */
@Composable
fun PhoneRefreshIcon(color: Color, size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = this.size.minDimension * 0.088f
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val pad = w * 0.16f
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            topLeft = Offset(pad, pad),
            size = Size(w - pad * 2f, h - pad * 2f),
            style = stroke
        )
        val arrow = Path().apply {
            moveTo(w * 0.66f, h * 0.15f)
            lineTo(w * 0.82f, h * 0.26f)
            lineTo(w * 0.64f, h * 0.36f)
        }
        drawPath(arrow, color = color, style = stroke)
    }
}

/** 功能图标：实心播放三角 */
@Composable
fun PhonePlayIcon(color: Color, size: Dp = 16.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.26f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.50f)
            lineTo(w * 0.26f, h * 0.84f)
            close()
        }
        drawPath(p, color = color, style = Fill)
    }
}

/** 轻量 3 柱直播均衡器动画指示器 */
@Composable
fun LiveWaveIndicator(color: Color, size: Dp = 14.dp) {
    val transition = rememberInfiniteTransition(label = "live_wave")
    val b1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 520, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b1"
    )
    val b2 by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 0.32f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 640, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b2"
    )
    val b3 by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 580, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "b3"
    )
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val barW = w * 0.22f
        val r = CornerRadius(barW * 0.5f, barW * 0.5f)
        val bars = listOf(0.08f to b1, 0.39f to b2, 0.70f to b3)
        bars.forEach { (xFrac, ratio) ->
            val bh = (h * ratio).coerceAtLeast(barW)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * xFrac, h - bh),
                size = Size(barW, bh),
                cornerRadius = r
            )
        }
    }
}
