package com.yg.vodtv

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/* ============================ 共享播放器画面 ============================ */

/**
 * 画面比例：0 自动 / 1 适应 / 2 铺满。
 * 自动沿用旧 Java 版判据：|视频AR-容器AR|/max ≤ 4% 就铺满，否则适应（4:3 老源两侧留黑）。
 */
fun resolveResize(mode: Int, vAr: Float, cAr: Float): Int = when (mode) {
    1 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    else -> if (vAr <= 0f || cAr <= 0f) AspectRatioFrameLayout.RESIZE_MODE_FIT
    else {
        val dev = Math.abs(vAr - cAr) / Math.max(vAr, cAr)
        if (dev <= 0.04f) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
}

@Composable
fun Video(p: ExoPlayer, mode: Int, vw: Int, vh: Int, par: Float) {
    val cfg = LocalConfiguration.current
    // 容器比例用控件实际像尺寸算：Configuration 拿到的是「可用区」，会和真正铺满的画面差几个百分点，
    // 恰好能把 16:9 片子误判成「不是同一比例」而留黑边
    var cw by remember { mutableIntStateOf(0) }
    var ch by remember { mutableIntStateOf(0) }
    val cAr = if (cw > 0 && ch > 0) cw.toFloat() / ch
    else if (cfg.screenWidthDp > 0 && cfg.screenHeightDp > 0)
        cfg.screenWidthDp.toFloat() / cfg.screenHeightDp else 16f / 9f
    val vAr = if (vw > 0 && vh > 0) vw * (if (par > 0f) par else 1f) / vh else 0f
    val rm = resolveResize(mode, vAr, cAr)
    AndroidView(
        factory = { c -> PlayerView(c).apply { useController = false; player = p; resizeMode = rm } },
        update = { v -> if (v.resizeMode != rm) v.resizeMode = rm },
        modifier = Modifier.fillMaxSize().onSizeChanged { cw = it.width; ch = it.height }
    )
    LaunchedEffect(mode, rm, vw, vh) {
        Diag.w("play", "画面 " + SCALE_SHORT[mode] + " 视频AR=" + (Math.round(vAr * 100) / 100f) +
            " 容器AR=" + (Math.round(cAr * 100) / 100f) + " resize=" + rm)
    }
}

/* ============================ TV 点播播放页（原样保留，零回归） ============================ */

private fun fmt(ms: Int): String {
    val t = ms / 1000
    return String.format(Locale.US, "%d:%02d", t / 60, t % 60)
}

@Composable
fun VodPlayer(s: UiState) {
    val p = s.live.player
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Video(p, s.scaleMode, s.live.vw, s.live.vh, s.live.par)

        var pos by remember { mutableIntStateOf(0) }
        var dur by remember { mutableIntStateOf(0) }
        LaunchedEffect(s.barShow) {
            if (!s.barShow) return@LaunchedEffect
            while (true) {
                pos = (runCatching { p.currentPosition }.getOrNull() ?: 0L).coerceIn(0L, 24L * 3600 * 1000).toInt()
                val d = (runCatching { p.duration }.getOrNull() ?: 0L)
                dur = if (d > 0) d.coerceAtMost(24L * 3600 * 1000).toInt() else 0
                delay(500)
            }
        }

        AnimatedVisibility(
            s.barShow, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent)))
                    .padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 26.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s.playing?.name ?: "", color = TextHi, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (s.epNow.isNotEmpty()) Text(
                        s.epNow + (if (s.epTotal > 1) "   第 " + (s.epIdx + 1) + "/" + s.epTotal + " 集" else ""),
                        color = Muted, fontSize = 11.sp
                    )
                }
                Text(
                    "画面 " + SCALE_SHORT[s.scaleMode], color = Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Accent)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        AnimatedVisibility(
            s.barShow, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                    .padding(horizontal = 26.dp, vertical = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(fmt(pos), color = TextHi, fontSize = 10.sp)
                    Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x33FFFFFF))) {
                        val f = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
                        if (f > 0.001f) Box(
                            Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(Accent)
                        )
                    }
                    Text(if (dur > 0) fmt(dur) else "--:--", color = Muted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("OK 暂停/播放   ◀▶ 快退/快进   ▲▼ 上/下一集   返回 退出", color = Muted, fontSize = 11.sp)
                    Text("MENU 切换画面比例", color = Accent, fontSize = 11.sp)
                }
            }
        }
    }
}

/* ============================ 手机点播播放页（完整手势、HUD 与弹层） ============================ */

private enum class PlayerSheet { NONE, SPEED, EPISODES, LINES }
private enum class PlayerDragMode { NONE, IGNORED, SEEK, BRIGHTNESS, VOLUME }
private enum class PlayerHudKind { PLAY_PAUSE, BRIGHTNESS, VOLUME, SEEK }

private data class PlayerHud(
    val kind: PlayerHudKind,
    val title: String,
    val subtitle: String = "",
    val progress: Float? = null,
    val isPlayingIcon: Boolean = false,
)

private val PLAYER_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

private fun formatSpeed(speed: Float): String {
    val rounded = (speed * 100f).roundToInt() / 100f
    return when {
        abs(rounded - rounded.roundToInt()) < 0.01f -> "${rounded.roundToInt()}.0x"
        abs(rounded * 10f - (rounded * 10f).roundToInt()) < 0.01f -> String.format(Locale.US, "%.1fx", rounded)
        else -> String.format(Locale.US, "%.2fx", rounded)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun readWindowBrightness(ctx: Context, activity: Activity?): Float {
    val cur = runCatching { activity?.window?.attributes?.screenBrightness ?: -1f }.getOrDefault(-1f)
    if (cur in 0f..1f) return cur.coerceIn(0.05f, 1.0f)
    val sys = runCatching {
        Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f
    }.getOrDefault(0.5f)
    return sys.coerceIn(0.05f, 1.0f)
}

@Composable
private fun PlayerLockIcon(c: Color, locked: Boolean, s: Dp = 18.dp) {
    Canvas(Modifier.size(s)) {
        val w = size.width
        val h = size.height
        val sw = size.minDimension * 0.10f
        val shackleLeft = w * 0.30f
        val shackleWidth = w * 0.40f
        val shackleTop = h * 0.14f
        val shackleHeight = h * 0.42f
        if (locked) {
            drawArc(
                color = c,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(shackleLeft, shackleTop),
                size = Size(shackleWidth, shackleHeight),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            drawLine(c, Offset(shackleLeft, h * 0.35f), Offset(shackleLeft, h * 0.46f), strokeWidth = sw, cap = StrokeCap.Round)
            drawLine(c, Offset(shackleLeft + shackleWidth, h * 0.35f), Offset(shackleLeft + shackleWidth, h * 0.46f), strokeWidth = sw, cap = StrokeCap.Round)
        } else {
            drawArc(
                color = c,
                startAngle = 180f,
                sweepAngle = 165f,
                useCenter = false,
                topLeft = Offset(shackleLeft, shackleTop),
                size = Size(shackleWidth, shackleHeight),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            drawLine(c, Offset(shackleLeft, h * 0.35f), Offset(shackleLeft, h * 0.46f), strokeWidth = sw, cap = StrokeCap.Round)
        }
        drawRoundRect(
            color = c,
            topLeft = Offset(w * 0.20f, h * 0.45f),
            size = Size(w * 0.60f, h * 0.41f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = Stroke(width = sw)
        )
        drawCircle(c, radius = size.minDimension * 0.06f, center = Offset(w * 0.50f, h * 0.65f))
    }
}

@Composable
private fun PlayerRotateIcon(c: Color, s: Dp = 18.dp) {
    Canvas(Modifier.size(s)) {
        val w = size.width
        val h = size.height
        val sw = size.minDimension * 0.095f
        drawRoundRect(
            color = c,
            topLeft = Offset(w * 0.18f, h * 0.34f),
            size = Size(w * 0.56f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f),
            style = Stroke(width = sw)
        )
        drawArc(
            color = c,
            startAngle = -70f,
            sweepAngle = 105f,
            useCenter = false,
            topLeft = Offset(w * 0.32f, h * 0.14f),
            size = Size(w * 0.52f, h * 0.52f),
            style = Stroke(width = sw, cap = StrokeCap.Round)
        )
        val arrow = Path().apply {
            moveTo(w * 0.72f, h * 0.14f)
            lineTo(w * 0.85f, h * 0.24f)
            lineTo(w * 0.71f, h * 0.30f)
        }
        drawPath(arrow, color = c, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** 手机播放器统一暗玻璃胶囊：热区 ≥ 44dp；视觉为 GlassDark 底 + 0.5dp Hairline 描边 + 全圆角 */
@Composable
private fun PlayerGlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconOnly: Boolean = false,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(PhoneTokens.R_PILL)
    Box(
        modifier
            .then(if (iconOnly) Modifier.size(44.dp) else Modifier.height(44.dp).widthIn(min = 44.dp))
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .then(if (iconOnly) Modifier.size(40.dp) else Modifier.height(34.dp))
                .clip(shape)
                .background(PhoneTokens.GlassDark)
                .border(0.5.dp, PhoneTokens.Hairline, shape)
                .padding(horizontal = if (iconOnly) 0.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            content()
        }
    }
}

/** 底部弹层顶部拖拽把手（上方留白由容器 top padding 10dp 提供） */
@Composable
private fun PlayerSheetHandle() {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0x33FFFFFF))
        )
    }
}

/** 底部弹层容器：Surface1 + 顶部 R_XL 圆角，无硬边框 */
private fun Modifier.playerSheetContainer(): Modifier = this
    .clip(RoundedCornerShape(topStart = PhoneTokens.R_XL, topEnd = PhoneTokens.R_XL))
    .background(PhoneTokens.Surface1)

/** 弹层选项块：选中 GoldSoft 底 + 0.5dp GoldBorder；未选中 Surface2 底，无硬边框；热区 44dp */
private fun Modifier.playerSheetChip(selected: Boolean): Modifier {
    val shape = RoundedCornerShape(PhoneTokens.R_SM)
    return this
        .height(44.dp)
        .clip(shape)
        .background(if (selected) PhoneTokens.GoldSoft else PhoneTokens.Surface2)
        .then(if (selected) Modifier.border(0.5.dp, PhoneTokens.GoldBorder, shape) else Modifier)
}

@Composable
fun PhoneVodPlayer(s: UiState) {
    val p = s.live.player
    val ctx = LocalContext.current
    val cfg = LocalConfiguration.current
    val activity = remember(ctx) { runCatching { ctx.findActivity() }.getOrNull() }
    val audioManager = remember(ctx) {
        runCatching { ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }.getOrNull()
    }
    val isLandscape = cfg.orientation == Configuration.ORIENTATION_LANDSCAPE

    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    var bufMs by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragPosMs by remember { mutableLongStateOf(0L) }
    var activeSheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var epReverse by remember { mutableStateOf(false) }
    var lockBtnShow by remember { mutableStateOf(true) }
    var barTouchSeq by remember { mutableIntStateOf(0) }
    var gestureHud by remember { mutableStateOf<PlayerHud?>(null) }
    var gestureDragging by remember { mutableStateOf(false) }
    var hudSeq by remember { mutableIntStateOf(0) }
    var boxW by remember { mutableIntStateOf(1) }
    var boxH by remember { mutableIntStateOf(1) }

    // 弹层打开期间按系统返回键优先关闭弹层
    BackHandler(enabled = activeSheet != PlayerSheet.NONE) {
        activeSheet = PlayerSheet.NONE
    }

    // 锁屏时自动关闭所有弹层并展示一次解锁按钮
    LaunchedEffect(s.playerLocked) {
        if (s.playerLocked) {
            activeSheet = PlayerSheet.NONE
            lockBtnShow = true
        }
    }

    // 锁屏态左侧解锁按钮 3 秒自动隐藏
    LaunchedEffect(s.playerLocked, lockBtnShow) {
        if (s.playerLocked && lockBtnShow) {
            delay(3000)
            lockBtnShow = false
        }
    }

    // 非锁屏态无弹层/无拖动时，控制栏 4 秒自动收起
    LaunchedEffect(s.barShow, activeSheet, dragging, s.playerLocked, s.live.isPlaying, barTouchSeq) {
        if (s.barShow && activeSheet == PlayerSheet.NONE && !dragging && !s.playerLocked && s.live.isPlaying) {
            delay(4000)
            s.barShow = false
        }
    }

    // 中央手势 HUD 自动消失
    LaunchedEffect(hudSeq, gestureDragging) {
        if (!gestureDragging && gestureHud != null) {
            val wait = if (gestureHud?.kind == PlayerHudKind.PLAY_PAUSE) 900L else 600L
            delay(wait)
            gestureHud = null
        }
    }

    // 播放进度轮询（拖动 Slider 时暂停回写位置；缓冲位置始终回写）
    LaunchedEffect(s.barShow, s.playing?.id, s.epLine, s.epIdx) {
        while (true) {
            val d = (runCatching { p.duration }.getOrNull() ?: 0L).coerceIn(0L, 24L * 3600 * 1000)
            durMs = d
            bufMs = (runCatching { p.bufferedPosition }.getOrNull() ?: 0L).coerceIn(0L, durMs)
            if (!dragging) {
                posMs = (runCatching { p.currentPosition }.getOrNull() ?: 0L).coerceIn(0L, 24L * 3600 * 1000)
            }
            delay(if (s.barShow) 500L else 1000L)
        }
    }

    val shownPos = if (dragging) dragPosMs else posMs
    val sliderFraction = if (durMs > 0L) (shownPos.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f

    val curLocked by rememberUpdatedState(s.playerLocked)
    val curSheet by rememberUpdatedState(activeSheet)
    val curBoxW by rememberUpdatedState(boxW)
    val curBoxH by rememberUpdatedState(boxH)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                if (it.width > 0) boxW = it.width
                if (it.height > 0) boxH = it.height
            }
    ) {
        Video(p, s.scaleMode, s.live.vw, s.live.vh, s.live.par)

        // 完整手势层：位于 Video 之上、上下控制栏与弹层之下，避免与按钮/Slider 冲突
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            if (curSheet != PlayerSheet.NONE) {
                                activeSheet = PlayerSheet.NONE
                                return@detectTapGestures
                            }
                            if (curLocked) {
                                lockBtnShow = !lockBtnShow
                            } else {
                                val next = !s.barShow
                                s.barShow = next
                                if (next) barTouchSeq++
                            }
                        },
                        onDoubleTap = {
                            if (curLocked || curSheet != PlayerSheet.NONE) return@detectTapGestures
                            s.togglePlayPause()
                            val willPlay = runCatching { p.playWhenReady }.getOrDefault(s.live.isPlaying)
                            gestureHud = PlayerHud(
                                kind = PlayerHudKind.PLAY_PAUSE,
                                title = if (willPlay) "播放" else "暂停",
                                isPlayingIcon = willPlay
                            )
                            hudSeq++
                        }
                    )
                }
                .pointerInput(Unit) {
                    var dragMode = PlayerDragMode.NONE
                    var downX = 0f
                    var totalDx = 0f
                    var totalDy = 0f
                    var startPosMs = 0L
                    var startDurMs = 0L
                    var previewSeekMs = -1L
                    var startBrightness = 0.5f
                    var startVolRatio = 0.5f
                    var maxVol = 15
                    var lastAppliedVol = -1

                    detectDragGestures(
                        onDragStart = { offset ->
                            if (curLocked || curSheet != PlayerSheet.NONE) {
                                dragMode = PlayerDragMode.IGNORED
                                return@detectDragGestures
                            }
                            dragMode = PlayerDragMode.NONE
                            downX = offset.x
                            totalDx = 0f
                            totalDy = 0f
                            startPosMs = (runCatching { p.currentPosition }.getOrNull() ?: posMs).coerceAtLeast(0L)
                            startDurMs = (runCatching { p.duration }.getOrNull() ?: durMs).coerceAtLeast(0L)
                            previewSeekMs = -1L
                            startBrightness = readWindowBrightness(ctx, activity)
                            maxVol = runCatching {
                                audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15
                            }.getOrDefault(15).coerceAtLeast(1)
                            val curVol = runCatching {
                                audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
                            }.getOrDefault(maxVol / 2)
                            startVolRatio = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                            lastAppliedVol = curVol
                        },
                        onDragEnd = {
                            if (dragMode == PlayerDragMode.SEEK && startDurMs > 0L && previewSeekMs >= 0L) {
                                val target = previewSeekMs
                                posMs = target
                                s.seekTo(target)
                            }
                            dragMode = PlayerDragMode.NONE
                            if (gestureDragging) {
                                gestureDragging = false
                                hudSeq++
                            }
                        },
                        onDragCancel = {
                            dragMode = PlayerDragMode.NONE
                            previewSeekMs = -1L
                            gestureDragging = false
                            gestureHud = null
                        },
                        onDrag = { change, dragAmount ->
                            if (dragMode == PlayerDragMode.IGNORED) return@detectDragGestures
                            change.consume()
                            totalDx += dragAmount.x
                            totalDy += dragAmount.y
                            if (dragMode == PlayerDragMode.NONE) {
                                val slop = 18f
                                if (abs(totalDx) < slop && abs(totalDy) < slop) return@detectDragGestures
                                dragMode = if (abs(totalDx) >= abs(totalDy)) {
                                    PlayerDragMode.SEEK
                                } else if (downX < curBoxW / 2f) {
                                    PlayerDragMode.BRIGHTNESS
                                } else {
                                    PlayerDragMode.VOLUME
                                }
                            }
                            when (dragMode) {
                                PlayerDragMode.BRIGHTNESS -> {
                                    gestureDragging = true
                                    val h = curBoxH.coerceAtLeast(1).toFloat()
                                    val delta = -totalDy / (h * 0.65f)
                                    val next = (startBrightness + delta).coerceIn(0.05f, 1.0f)
                                    runCatching {
                                        activity?.window?.let { w ->
                                            val lp = w.attributes
                                            lp.screenBrightness = next
                                            w.attributes = lp
                                        }
                                    }
                                    gestureHud = PlayerHud(
                                        kind = PlayerHudKind.BRIGHTNESS,
                                        title = "亮度 ${(next * 100f).roundToInt().coerceIn(5, 100)}%",
                                        progress = next
                                    )
                                }
                                PlayerDragMode.VOLUME -> {
                                    gestureDragging = true
                                    val h = curBoxH.coerceAtLeast(1).toFloat()
                                    val delta = -totalDy / (h * 0.65f)
                                    val nextRatio = (startVolRatio + delta).coerceIn(0f, 1f)
                                    val targetVol = (nextRatio * maxVol).roundToInt().coerceIn(0, maxVol)
                                    if (targetVol != lastAppliedVol) {
                                        lastAppliedVol = targetVol
                                        runCatching {
                                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                        }
                                    }
                                    gestureHud = PlayerHud(
                                        kind = PlayerHudKind.VOLUME,
                                        title = "音量 ${(nextRatio * 100f).roundToInt().coerceIn(0, 100)}%",
                                        progress = nextRatio
                                    )
                                }
                                PlayerDragMode.SEEK -> {
                                    if (startDurMs <= 0L) return@detectDragGestures
                                    gestureDragging = true
                                    val w = curBoxW.coerceAtLeast(1).toFloat()
                                    val spanMs = minOf(startDurMs, 150_000L).coerceAtLeast(30_000L)
                                    val deltaMs = ((totalDx / w) * spanMs).toLong()
                                    val target = (startPosMs + deltaMs).coerceIn(0L, startDurMs)
                                    previewSeekMs = target
                                    val diffSec = (target - startPosMs) / 1000L
                                    val sign = if (diffSec >= 0L) "+${diffSec}s" else "${diffSec}s"
                                    gestureHud = PlayerHud(
                                        kind = PlayerHudKind.SEEK,
                                        title = "${History.mmss(target)} / ${History.mmss(startDurMs)}",
                                        subtitle = sign,
                                        progress = (target.toFloat() / startDurMs.toFloat()).coerceIn(0f, 1f)
                                    )
                                }
                                else -> {}
                            }
                        }
                    )
                }
        )

        // 缓冲中轻量提示（手势 HUD 显示期间退让，避免重叠）
        if (s.live.playState == Player.STATE_BUFFERING && !s.live.failed && gestureHud == null) {
            val hintShape = RoundedCornerShape(PhoneTokens.R_PILL)
            Row(
                Modifier
                    .align(Alignment.Center)
                    .clip(hintShape)
                    .background(PhoneTokens.GlassDark)
                    .border(0.5.dp, PhoneTokens.Hairline, hintShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = PhoneTokens.Gold,
                    strokeWidth = 2.dp
                )
                Text("正在缓冲…", color = PhoneTokens.TextPrimary, fontSize = 12.sp)
            }
        }

        // 中央手势 HUD（亮/音/Seek/双击播停）
        AnimatedVisibility(
            gestureHud != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            gestureHud?.let { hud ->
                val hudShape = RoundedCornerShape(PhoneTokens.R_LG)
                Column(
                    Modifier
                        .widthIn(min = 144.dp, max = 240.dp)
                        .clip(hudShape)
                        .background(PhoneTokens.GlassDark)
                        .border(0.5.dp, PhoneTokens.Hairline, hudShape)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hud.kind == PlayerHudKind.PLAY_PAUSE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (hud.isPlayingIcon) PlayIcon(PhoneTokens.Gold, 18.dp) else PauseIcon(PhoneTokens.Gold, 18.dp)
                            Text(hud.title, color = PhoneTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            hud.title,
                            color = PhoneTokens.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        if (hud.subtitle.isNotEmpty()) {
                            Text(
                                hud.subtitle,
                                color = PhoneTokens.Gold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        hud.progress?.let { frac ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(Color(0x26FFFFFF))
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(frac.coerceIn(0f, 1f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(1.5.dp))
                                        .background(PhoneTokens.Gold)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 播放失败重试覆盖层
        if (s.live.failed) {
            val failShape = RoundedCornerShape(PhoneTokens.R_XL)
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.8f)
                    .widthIn(max = 360.dp)
                    .clip(failShape)
                    .background(PhoneTokens.Surface1)
                    .border(0.5.dp, PhoneTokens.ErrRed.copy(alpha = 0.35f), failShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("当前视频暂时无法播放", color = PhoneTokens.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("可尝试重新加载，或切换其他线路", color = PhoneTokens.TextSecondary, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .height(44.dp)
                            .widthIn(min = 44.dp)
                            .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                            .background(PhoneTokens.Surface2)
                            .clickable { s.closeVodPlayer() }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("返回", color = PhoneTokens.TextPrimary, fontSize = 13.sp)
                    }
                    Box(
                        Modifier
                            .height(44.dp)
                            .widthIn(min = 44.dp)
                            .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                            .background(Brush.linearGradient(listOf(PhoneTokens.GoldLight, PhoneTokens.GoldDeep)))
                            .clickable {
                                if (s.epTotal > 0) s.switchEpisode(s.epIdx) else s.playDetailResume()
                            }
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("重试播放", color = PhoneTokens.OnGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 锁屏态：左侧圆角解锁浮钮
        AnimatedVisibility(
            s.playerLocked && lockBtnShow,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .displayCutoutPadding()
                .padding(start = 16.dp)
        ) {
            val lockShape = RoundedCornerShape(PhoneTokens.R_PILL)
            Row(
                Modifier
                    .height(44.dp)
                    .widthIn(min = 44.dp)
                    .clip(lockShape)
                    .background(PhoneTokens.GlassDark)
                    .border(0.5.dp, PhoneTokens.GoldBorder, lockShape)
                    .clickable {
                        s.setPlayerLocked(false)
                        barTouchSeq++
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlayerLockIcon(PhoneTokens.Gold, locked = true, s = 17.dp)
                Text("解锁", color = PhoneTokens.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        // 顶部控制栏
        AnimatedVisibility(
            s.barShow && !s.playerLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xE0050508), Color(0x80050508), Color.Transparent)))
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { barTouchSeq++ }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlayerGlassPill(
                    onClick = { s.closeVodPlayer() },
                    iconOnly = true
                ) {
                    BackIcon(PhoneTokens.TextPrimary, 20.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        s.playing?.name ?: "",
                        color = PhoneTokens.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = buildString {
                        if (s.epNow.isNotEmpty()) append(s.epNow)
                        if (s.epTotal > 1) {
                            if (isNotEmpty()) append(" · ")
                            append("第 ${s.epIdx + 1}/${s.epTotal} 集")
                        }
                    }
                    if (sub.isNotEmpty()) {
                        Text(sub, color = PhoneTokens.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                // 倍速胶囊（非 1.0x 用暖金强调）
                PlayerGlassPill(
                    onClick = {
                        barTouchSeq++
                        activeSheet = PlayerSheet.SPEED
                    }
                ) {
                    Text(
                        formatSpeed(s.playbackSpeed),
                        color = if (abs(s.playbackSpeed - 1f) > 0.01f) PhoneTokens.Gold else PhoneTokens.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                // 画面比例胶囊（暖金强调当前比例）
                PlayerGlassPill(
                    onClick = {
                        barTouchSeq++
                        s.cycleScale()
                    }
                ) {
                    Text(
                        if (isLandscape) "画面 ${SCALE_SHORT[s.scaleMode]}" else SCALE_SHORT[s.scaleMode],
                        color = PhoneTokens.Gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                // 锁屏按钮
                PlayerGlassPill(
                    onClick = {
                        activeSheet = PlayerSheet.NONE
                        s.setPlayerLocked(true)
                    },
                    iconOnly = true
                ) {
                    PlayerLockIcon(PhoneTokens.TextPrimary, locked = false, s = 18.dp)
                }
            }
        }

        // 底部控制栏
        AnimatedVisibility(
            s.barShow && !s.playerLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val lineCount = s.playing?.lines?.size ?: 0
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x80050508), Color(0xE0050508))))
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { barTouchSeq++ }
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        History.mmss(shownPos),
                        color = PhoneTokens.TextPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier.widthIn(min = 42.dp)
                    )
                    Box(
                        Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val bufFrac = if (durMs > 0L) (bufMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f
                        // 缓冲进度底条：在 Slider 下方（底层）叠加，与轨道同宽同高
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0x26FFFFFF))
                        ) {
                            if (bufFrac > 0.001f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(bufFrac)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color(0x4DFFFFFF))
                                )
                            }
                        }
                        Slider(
                            value = sliderFraction,
                            onValueChange = { f ->
                                if (durMs > 0L) {
                                    dragging = true
                                    dragPosMs = (f * durMs).toLong().coerceIn(0L, durMs)
                                }
                            },
                            onValueChangeFinished = {
                                if (dragging) {
                                    val target = dragPosMs
                                    dragging = false
                                    posMs = target
                                    barTouchSeq++
                                    s.seekTo(target)
                                }
                            },
                            enabled = durMs > 0L,
                            modifier = Modifier.fillMaxWidth(),
                            colors = SliderDefaults.colors(
                                thumbColor = PhoneTokens.Gold,
                                activeTrackColor = PhoneTokens.Gold,
                                inactiveTrackColor = Color(0x26FFFFFF),
                                disabledThumbColor = PhoneTokens.TextMuted,
                                disabledActiveTrackColor = PhoneTokens.TextMuted,
                                disabledInactiveTrackColor = Color(0x14FFFFFF)
                            )
                        )
                    }
                    Text(
                        if (durMs > 0L) History.mmss(durMs) else "--:--",
                        color = PhoneTokens.TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PlayerGlassPill(
                            onClick = {
                                barTouchSeq++
                                s.togglePlayPause()
                            },
                            iconOnly = true
                        ) {
                            if (s.live.isPlaying) PauseIcon(PhoneTokens.TextPrimary, 18.dp) else PlayIcon(PhoneTokens.TextPrimary, 18.dp)
                        }
                        if (s.epTotal > 1) {
                            PlayerGlassPill(
                                onClick = {
                                    barTouchSeq++
                                    s.prevEpisode()
                                }
                            ) {
                                SkipIcon(PhoneTokens.TextPrimary, next = false, s = 16.dp)
                                if (isLandscape) Text("上一集", color = PhoneTokens.TextPrimary, fontSize = 12.sp)
                            }
                            PlayerGlassPill(
                                onClick = {
                                    barTouchSeq++
                                    s.nextEpisode()
                                }
                            ) {
                                if (isLandscape) Text("下一集", color = PhoneTokens.TextPrimary, fontSize = 12.sp)
                                SkipIcon(PhoneTokens.TextPrimary, next = true, s = 16.dp)
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (s.epTotal > 1) {
                            PlayerGlassPill(
                                onClick = {
                                    barTouchSeq++
                                    activeSheet = PlayerSheet.EPISODES
                                }
                            ) {
                                Text(
                                    "选集",
                                    color = PhoneTokens.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        if (lineCount > 1) {
                            PlayerGlassPill(
                                onClick = {
                                    barTouchSeq++
                                    activeSheet = PlayerSheet.LINES
                                }
                            ) {
                                Text(
                                    "线路",
                                    color = PhoneTokens.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        PlayerGlassPill(
                            onClick = {
                                barTouchSeq++
                                runCatching {
                                    activity?.requestedOrientation = if (isLandscape) {
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    }
                                }
                            },
                            iconOnly = true
                        ) {
                            PlayerRotateIcon(PhoneTokens.TextPrimary, 18.dp)
                        }
                    }
                }
            }
        }

        // 弹层半透明遮罩（拦截事件，不触发播放器手势）
        AnimatedVisibility(
            activeSheet != PlayerSheet.NONE && !s.playerLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(PhoneTokens.Scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { activeSheet = PlayerSheet.NONE }
            )
        }

        // 倍速选择弹层
        AnimatedVisibility(
            activeSheet == PlayerSheet.SPEED && !s.playerLocked,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .playerSheetContainer()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PlayerSheetHandle()
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("播放倍速", color = PhoneTokens.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { activeSheet = PlayerSheet.NONE },
                            contentAlignment = Alignment.Center
                        ) {
                            CloseIcon(PhoneTokens.TextSecondary, 16.dp)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PLAYER_SPEEDS.forEach { spd ->
                            val sel = abs(s.playbackSpeed - spd) < 0.01f
                            Box(
                                Modifier
                                    .weight(1f)
                                    .playerSheetChip(sel)
                                    .clickable {
                                        s.setSpeed(spd)
                                        activeSheet = PlayerSheet.NONE
                                        barTouchSeq++
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    formatSpeed(spd),
                                    color = if (sel) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }

        // 选集选择弹层（支持纯本地正序/倒序，下标始终映射回原始集索引）
        AnimatedVisibility(
            activeSheet == PlayerSheet.EPISODES && !s.playerLocked,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            val eps = s.playing?.lines?.getOrNull(s.epLine)?.eps ?: emptyList()
            val gridState = rememberLazyGridState()
            LaunchedEffect(activeSheet, s.epIdx, epReverse) {
                if (activeSheet == PlayerSheet.EPISODES && s.epIdx in eps.indices) {
                    val displayIdx = if (epReverse) eps.lastIndex - s.epIdx else s.epIdx
                    runCatching { gridState.scrollToItem((displayIdx - 4).coerceAtLeast(0)) }
                }
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .fillMaxHeight(if (isLandscape) 0.72f else 0.56f)
                        .playerSheetContainer()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlayerSheetHandle()
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "选集（共 ${eps.size} 集）",
                            color = PhoneTokens.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PlayerGlassPill(onClick = { epReverse = !epReverse }) {
                                PhoneSortIcon(
                                    color = if (epReverse) PhoneTokens.Gold else PhoneTokens.TextPrimary,
                                    ascending = !epReverse,
                                    size = 15.dp
                                )
                                Text(
                                    if (epReverse) "倒序" else "正序",
                                    color = if (epReverse) PhoneTokens.Gold else PhoneTokens.TextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable { activeSheet = PlayerSheet.NONE },
                                contentAlignment = Alignment.Center
                            ) {
                                CloseIcon(PhoneTokens.TextSecondary, 16.dp)
                            }
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        state = gridState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(eps.size) { displayIdx ->
                            val origIdx = if (epReverse) eps.lastIndex - displayIdx else displayIdx
                            val sel = s.epIdx == origIdx
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .playerSheetChip(sel)
                                    .clickable {
                                        s.switchEpisode(origIdx)
                                        activeSheet = PlayerSheet.NONE
                                        barTouchSeq++
                                    }
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    eps[origIdx].name.ifEmpty { "第${origIdx + 1}集" },
                                    color = if (sel) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        // 线路选择弹层
        AnimatedVisibility(
            activeSheet == PlayerSheet.LINES && !s.playerLocked,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            val v = s.playing
            val lines = v?.lines ?: emptyList()
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .playerSheetContainer()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlayerSheetHandle()
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "切换播放线路",
                            color = PhoneTokens.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { activeSheet = PlayerSheet.NONE },
                            contentAlignment = Alignment.Center
                        ) {
                            CloseIcon(PhoneTokens.TextSecondary, 16.dp)
                        }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 110.dp),
                        modifier = Modifier.fillMaxWidth().height(if (lines.size > 4) 150.dp else 96.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(lines.size) { i ->
                            val sel = i == s.epLine
                            val label = v?.lineLabel(i) ?: "线路${i + 1}"
                            val epCnt = lines[i].eps.size
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .playerSheetChip(sel)
                                    .clickable {
                                        s.switchVodLine(i)
                                        activeSheet = PlayerSheet.NONE
                                        barTouchSeq++
                                    }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (epCnt > 1) "$label ($epCnt)" else label,
                                    color = if (sel) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
