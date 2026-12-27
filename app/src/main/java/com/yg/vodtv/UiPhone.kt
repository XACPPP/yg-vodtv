package com.yg.vodtv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/* ============================ 手机端外壳 ============================ */

@Composable
fun PhoneApp(s: UiState) {
    val ctx = LocalContext.current
    val cfg = LocalConfiguration.current
    val isWide = cfg.screenWidthDp >= 600
    val ver = remember(ctx) {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "2.38"
    }

    val isVodPlay = s.zone == Zone.VOD_PLAY
    val isLiveFull = s.mode == "live" && s.liveFullscreen
    val isDetail = s.zone == Zone.DETAIL
    val isSearch = s.zone == Zone.SEARCH_PAGE || s.zone == Zone.RESULTS
    val isBrowsePortrait = !isVodPlay && !isLiveFull && !isDetail && !isSearch && !isWide

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(PhoneTokens.BgBase)
                drawRect(
                    Brush.radialGradient(
                        listOf(
                            PhoneTokens.Gold.copy(alpha = 0.11f),
                            PhoneTokens.Gold.copy(alpha = 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.50f, -size.height * 0.06f),
                        radius = size.width * 0.95f
                    )
                )
            }
    ) {
        when {
            isVodPlay -> PhoneVodPlayer(s)
            isLiveFull -> PhoneLiveFullscreen(s)
            isDetail -> PhoneDetailScreen(s, isWide)
            isSearch -> PhoneSearchPage(s, isWide)
            isWide -> {
                Row(Modifier.fillMaxSize()) {
                    PhoneSideRail(s)
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                    ) {
                        if (s.mode == "live") PhoneLivePortrait(s, isWide = true) else PhoneVodHome(s, isWide = true)
                    }
                }
            }
            else -> {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        PhoneTopBar(s)
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            if (s.mode == "live") PhoneLivePortrait(s, isWide = false) else PhoneVodHome(s, isWide = false)
                        }
                    }
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    ) {
                        PhoneBottomNav(s)
                    }
                }
            }
        }

        // 手机 Toast：浮在悬浮底栏或导航条上方，不遮挡系统导航栏
        if (s.toast.isNotEmpty() && s.upd == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = if (isBrowsePortrait) 86.dp else 24.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Text(
                    s.toast,
                    color = PhoneTokens.TextPrimary,
                    fontSize = PhoneTokens.Body,
                    modifier = Modifier
                        .clip(RoundedCornerShape(PhoneTokens.R_LG))
                        .background(PhoneTokens.GlassDark)
                        .border(0.5.dp, PhoneTokens.Hairline, RoundedCornerShape(PhoneTokens.R_LG))
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        // 工具底部抽屉
        PhoneToolsSheet(s, ver)

        // 响应式更新浮层
        val u = s.upd
        if (u != null) {
            UpdDialog(
                u = u,
                isTv = false,
                onRetry = { s.retryUpdate() },
                onDismiss = { s.dismissUpdate() }
            )
        }
    }
}

@Composable
private fun PhoneTopBar(s: UiState) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
            .height(54.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PhoneBrandMark()
        Spacer(Modifier.weight(1f))
        if (s.mode == "live") {
            val (statusText, dotColor) = when {
                s.live.intranetReachable == true -> "内网直连" to PhoneTokens.OkGreen
                s.live.intranetReachable == false && s.livePreferPublic -> "公共源优先" to PhoneTokens.Gold
                else -> "自动探活" to PhoneTokens.TextSecondary
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                    .background(PhoneTokens.Surface2)
                    .border(0.5.dp, PhoneTokens.Hairline, RoundedCornerShape(PhoneTokens.R_PILL))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                Text(
                    statusText,
                    color = PhoneTokens.TextSecondary,
                    fontSize = PhoneTokens.Caption,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        } else {
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                    .clickable { s.openSearch() },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    Modifier
                        .width(148.dp)
                        .height(36.dp)
                        .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                        .background(PhoneTokens.Surface2)
                        .border(0.5.dp, PhoneTokens.Hairline, RoundedCornerShape(PhoneTokens.R_PILL))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PhoneSearchIcon(PhoneTokens.TextSecondary, filled = false, size = 14.dp)
                    Text(
                        "搜索片名 / 拼音",
                        color = PhoneTokens.TextSecondary,
                        fontSize = PhoneTokens.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneBottomNav(s: UiState) {
    val vodActive = s.mode == "vod" && !s.phoneToolsOpen
    val liveActive = s.mode == "live" && !s.phoneToolsOpen
    val toolsActive = s.phoneToolsOpen
    val shape = RoundedCornerShape(PhoneTokens.R_XL)
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(shape)
                .background(PhoneTokens.GlassBar)
                .border(0.5.dp, PhoneTokens.Hairline, shape)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PhoneBottomTab(
                label = "点播",
                active = vodActive,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = {
                    PhoneVodIcon(
                        color = if (vodActive) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                        filled = vodActive,
                        size = 20.dp
                    )
                },
                onClick = { s.switchMode("vod") }
            )
            PhoneBottomTab(
                label = "直播",
                active = liveActive,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = {
                    PhoneLiveIcon(
                        color = if (liveActive) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                        filled = liveActive,
                        size = 20.dp
                    )
                },
                onClick = { s.switchMode("live") }
            )
            PhoneBottomTab(
                label = "搜索",
                active = false,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = {
                    PhoneSearchIcon(
                        color = PhoneTokens.TextSecondary,
                        filled = false,
                        size = 20.dp
                    )
                },
                onClick = { s.openSearch() }
            )
            PhoneBottomTab(
                label = "工具",
                active = toolsActive,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                icon = {
                    PhoneToolsIcon(
                        color = if (toolsActive) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                        filled = toolsActive,
                        size = 20.dp
                    )
                },
                onClick = { s.openTools() }
            )
        }
    }
}

@Composable
private fun PhoneBottomTab(
    label: String,
    active: Boolean,
    modifier: Modifier,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .padding(horizontal = 2.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) PhoneTokens.GoldSoft else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            icon()
            Text(
                label,
                color = if (active) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                fontSize = PhoneTokens.Micro,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PhoneSideRail(s: UiState) {
    val vodActive = s.mode == "vod" && !s.phoneToolsOpen
    val liveActive = s.mode == "live" && !s.phoneToolsOpen
    val toolsActive = s.phoneToolsOpen
    Column(
        Modifier
            .width(72.dp)
            .fillMaxHeight()
            .background(PhoneTokens.BgElevated)
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(PhoneTokens.GoldLight, PhoneTokens.GoldDeep))),
            contentAlignment = Alignment.Center
        ) {
            PhonePlayIcon(PhoneTokens.OnGold, 14.dp)
        }
        Spacer(Modifier.height(6.dp))
        PhoneRailItem(
            label = "点播",
            active = vodActive,
            icon = {
                PhoneVodIcon(
                    color = if (vodActive) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                    filled = vodActive,
                    size = 20.dp
                )
            },
            onClick = { s.switchMode("vod") }
        )
        PhoneRailItem(
            label = "直播",
            active = liveActive,
            icon = {
                PhoneLiveIcon(
                    color = if (liveActive) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                    filled = liveActive,
                    size = 20.dp
                )
            },
            onClick = { s.switchMode("live") }
        )
        Spacer(Modifier.weight(1f))
        PhoneRailItem(
            label = "搜索",
            active = false,
            icon = { PhoneSearchIcon(PhoneTokens.TextSecondary, filled = false, size = 20.dp) },
            onClick = { s.openSearch() }
        )
        PhoneRailItem(
            label = "工具",
            active = toolsActive,
            icon = {
                PhoneToolsIcon(
                    color = if (toolsActive) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                    filled = toolsActive,
                    size = 20.dp
                )
            },
            onClick = { s.openTools() }
        )
    }
}

@Composable
private fun PhoneRailItem(
    label: String,
    active: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .width(56.dp)
            .height(52.dp)
            .clip(RoundedCornerShape(PhoneTokens.R_LG))
            .background(if (active) PhoneTokens.GoldSoft else Color.Transparent)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = if (active) PhoneTokens.Gold else PhoneTokens.TextSecondary,
            fontSize = PhoneTokens.Micro,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

/* ============================ 手机影视点播首页 ============================ */

@Composable
fun PhoneVodHome(s: UiState, isWide: Boolean) {
    val ctx = LocalContext.current
    val curCatName = s.cats.getOrNull(s.tab)?.name ?: ""
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize()) {
        // ① 无框分类条（高 44dp）+ 右侧圆形刷新按钮
        val ts = rememberLazyListState()
        LaunchedEffect(s.tab) {
            if (s.tab >= 0 && s.cats.isNotEmpty()) {
                ts.animateScrollToItem((s.tab - 1).coerceAtLeast(0))
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                Modifier.weight(1f),
                state = ts,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(s.cats) { i, c ->
                    val sel = s.tab == i
                    val indW by animateDpAsState(
                        targetValue = if (sel) 18.dp else 0.dp,
                        animationSpec = tween(PhoneTokens.AnimFast),
                        label = "cat_ind"
                    )
                    Box(
                        Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(PhoneTokens.R_SM))
                            .clickable { s.selectCat(i) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                c.name,
                                color = if (sel) PhoneTokens.TextPrimary else PhoneTokens.TextSecondary,
                                fontSize = if (sel) 15.sp else 14.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .width(indW)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                                    .background(PhoneTokens.Gold)
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { s.refreshCurrentTab() },
                contentAlignment = Alignment.Center
            ) {
                PhoneRefreshIcon(PhoneTokens.TextSecondary, 18.dp)
            }
        }

        // 海报网格 / 骨架 / 空态
        if (s.items.isEmpty()) {
            if (s.emptyMsg.isNotEmpty()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(
                            start = 24.dp,
                            end = 24.dp,
                            top = 24.dp,
                            bottom = if (isWide) 24.dp else 92.dp + navBottom
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            s.emptyMsg,
                            color = PhoneTokens.TextSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                        Box(
                            Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                                .background(PhoneTokens.GoldSoft)
                                .clickable { s.refreshCurrentTab() }
                                .padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "刷新重试",
                                color = PhoneTokens.Gold,
                                fontSize = PhoneTokens.Body,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            } else {
                PhoneSkeletonGrid(isWide = isWide, showHero = curCatName == "推荐")
            }
        } else {
            val gs = rememberLazyGridState()
            LaunchedEffect(s.tab) { gs.scrollToItem(0) }

            val heroList = remember(s.items, curCatName) {
                if (curCatName != "推荐" || s.items.isEmpty()) {
                    emptyList()
                } else {
                    val withPic = s.items.filter { it.pic.isNotEmpty() }
                    val scored = withPic.filter { (it.score.toFloatOrNull() ?: 0f) > 0f }
                    val rest = withPic.filter { (it.score.toFloatOrNull() ?: 0f) <= 0f }
                    (scored + rest).take(5)
                }
            }

            val histItems = remember(s.zone, s.playing, s.phoneToolsOpen, s.tab) {
                History.vodAll(ctx)
            }
            val showContinue = curCatName != UiState.CONTINUE && histItems.isNotEmpty()

            val cells = if (isWide) GridCells.Adaptive(116.dp) else GridCells.Fixed(3)
            LazyVerticalGrid(
                columns = cells,
                state = gs,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 6.dp,
                    bottom = if (isWide) 24.dp else 92.dp + navBottom
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // ② Hero 精选焦点卡（严格按 curCatName == "推荐" 判断）
                if (heroList.isNotEmpty()) {
                    item(key = "hero_spotlight", span = { GridItemSpan(maxLineSpan) }) {
                        PhoneHeroSpotlight(
                            items = heroList,
                            isWide = isWide,
                            onWatch = { s.openDetail(it) }
                        )
                    }
                }

                // ③ 「继续观看」横滑续播条
                if (showContinue) {
                    item(key = "continue_row", span = { GridItemSpan(maxLineSpan) }) {
                        PhoneContinueRow(
                            hits = histItems.take(8),
                            onAll = {
                                val idx = s.cats.indexOfFirst { it.name == UiState.CONTINUE }
                                if (idx >= 0) s.selectCat(idx)
                            },
                            onResume = { s.resumeVodHistory(it) }
                        )
                    }
                }

                // ④ 无框海报墙
                items(s.items.size, key = { idx -> "${s.items[idx].src}_${s.items[idx].id}_$idx" }) { i ->
                    val v = s.items[i]
                    PhonePosterCard(v) { s.openVodCard(v) }
                }
            }
        }
    }
}

@Composable
private fun PhoneHeroSpotlight(
    items: List<Vod>,
    isWide: Boolean,
    onWatch: (Vod) -> Unit,
) {
    if (items.isEmpty()) return
    val ctx = LocalContext.current
    var curIdx by remember(items) { mutableIntStateOf(0) }
    val safeIdx = curIdx.coerceIn(0, items.lastIndex)
    val v = items[safeIdx]

    LaunchedEffect(items, safeIdx) {
        if (items.size > 1) {
            delay(6000L)
            curIdx = (safeIdx + 1) % items.size
        }
    }

    val req = remember(v.pic) {
        coil.request.ImageRequest.Builder(ctx)
            .data(v.pic)
            .size(640, 360)
            .crossfade(true)
            .build()
    }
    val shape = RoundedCornerShape(PhoneTokens.R_LG)
    val subText = v.meta.ifEmpty { v.remark }

    Box(
        Modifier
            .fillMaxWidth()
            .height(if (isWide) 244.dp else 208.dp)
            .clip(shape)
            .background(PhoneTokens.Surface1)
            .clickable { onWatch(v) }
    ) {
        AsyncImage(
            model = req,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            onError = { Diag.w("img", "Hero海报失败 " + v.name + " " + v.pic) }
        )

        // 双层暗角渐变：底部深邃压暗 + 左侧轻压角，保障白字高可读性
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x1E09090B),
                        0.45f to Color(0x4509090B),
                        1.0f to Color(0xF009090B)
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0x8A09090B),
                        0.60f to Color.Transparent
                    )
                )
        )

        // 底部信息与行动胶囊
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(
                    start = 14.dp,
                    end = 14.dp,
                    bottom = if (items.size > 1) 24.dp else 14.dp
                ),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "精选",
                        color = PhoneTokens.Gold,
                        fontSize = PhoneTokens.Micro,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(PhoneTokens.R_XS))
                            .background(PhoneTokens.GoldSoft)
                            .border(0.5.dp, PhoneTokens.GoldBorder, RoundedCornerShape(PhoneTokens.R_XS))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    val scoreOn = (v.score.toFloatOrNull() ?: 0f) > 0f
                    if (scoreOn) {
                        Text(
                            v.score,
                            color = PhoneTokens.GoldLight,
                            fontSize = PhoneTokens.Caption,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    v.name,
                    color = PhoneTokens.TextPrimary,
                    fontSize = PhoneTokens.Display,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subText.isNotEmpty()) {
                    Text(
                        subText,
                        color = PhoneTokens.TextSecondary,
                        fontSize = PhoneTokens.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 右下暖金渐变「观看」胶囊（外包 >=44dp 热区）
            Box(
                Modifier
                    .heightIn(min = 44.dp)
                    .clickable { onWatch(v) },
                contentAlignment = Alignment.BottomCenter
            ) {
                Row(
                    Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                        .background(
                            Brush.horizontalGradient(
                                listOf(PhoneTokens.GoldLight, PhoneTokens.GoldDeep)
                            )
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PhonePlayIcon(PhoneTokens.OnGold, 11.dp)
                    Text(
                        "观看",
                        color = PhoneTokens.OnGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // 底部轮播圆点指示器（支持点击切换）
        if (items.size > 1) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                items.indices.forEach { i ->
                    val sel = i == safeIdx
                    val dotW by animateDpAsState(
                        targetValue = if (sel) 16.dp else 5.dp,
                        animationSpec = tween(PhoneTokens.AnimFast),
                        label = "hero_dot"
                    )
                    Box(
                        Modifier
                            .height(24.dp)
                            .widthIn(min = 20.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { curIdx = i },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier
                                .width(dotW)
                                .height(4.dp)
                                .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                                .background(if (sel) PhoneTokens.Gold else Color(0x59FFFFFF))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneContinueRow(
    hits: List<History.VHit>,
    onAll: () -> Unit,
    onResume: (History.VHit) -> Unit,
) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PhoneHistoryIcon(PhoneTokens.Gold, 16.dp)
                Text(
                    "继续观看",
                    color = PhoneTokens.TextPrimary,
                    fontSize = PhoneTokens.TitleMd,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                Modifier
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(PhoneTokens.R_SM))
                    .clickable(onClick = onAll)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    "全部",
                    color = PhoneTokens.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                PhoneChevronRightIcon(PhoneTokens.TextSecondary, 14.dp)
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(
                items = hits,
                key = { idx, h -> "${h.src}_${h.id}_$idx" }
            ) { _, hit ->
                val req = remember(hit.pic) {
                    if (hit.pic.isEmpty()) null
                    else coil.request.ImageRequest.Builder(ctx).data(hit.pic).size(320, 180).build()
                }
                val progress = if (hit.durMs > 0L) {
                    (hit.posMs.toFloat() / hit.durMs.toFloat()).coerceIn(0.05f, 1f)
                } else {
                    0.15f
                }
                val sub = listOfNotNull(
                    hit.epName.ifEmpty { null },
                    if (hit.posMs > 3000L) History.mmss(hit.posMs) else null
                ).joinToString(" · ").ifEmpty { "继续播放" }

                Column(
                    Modifier
                        .width(152.dp)
                        .clip(RoundedCornerShape(PhoneTokens.R_MD))
                        .background(PhoneTokens.Surface1)
                        .clickable { onResume(hit) }
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .background(PhoneTokens.Surface2)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                hit.name.take(2),
                                color = Color(0x22FFFFFF),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .fillMaxHeight(0.45f)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xB809090B))
                                    )
                                )
                        )
                        // 右下角半透明播放圆标
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 6.dp, bottom = 7.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(PhoneTokens.GlassDark)
                                .border(0.5.dp, PhoneTokens.Hairline, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            PhonePlayIcon(PhoneTokens.Gold, 10.dp)
                        }
                        // 底部 3dp 进度条
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color(0x38FFFFFF))
                        ) {
                            Box(
                                Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(progress)
                                    .background(PhoneTokens.Gold)
                            )
                        }
                    }

                    Column(
                        Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            hit.name,
                            color = PhoneTokens.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            sub,
                            color = PhoneTokens.TextSecondary,
                            fontSize = PhoneTokens.Caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneSkeletonGrid(isWide: Boolean, showHero: Boolean = false) {
    val transition = rememberInfiniteTransition(label = "phone_skeleton")
    val ph by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = PhoneTokens.AnimPulse, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val cols = if (isWide) 5 else 3
    val blockBrush = Brush.verticalGradient(listOf(PhoneTokens.Surface2, PhoneTokens.Surface1))

    Box(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (showHero) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(if (isWide) 220.dp else 188.dp)
                        .graphicsLayer(alpha = ph)
                        .clip(RoundedCornerShape(PhoneTokens.R_LG))
                        .background(blockBrush)
                )
            }
            repeat(3) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(cols) {
                        Column(Modifier.weight(1f)) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                                    .graphicsLayer(alpha = ph)
                                    .clip(RoundedCornerShape(PhoneTokens.R_MD))
                                    .background(blockBrush)
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth(0.72f)
                                    .height(11.dp)
                                    .graphicsLayer(alpha = ph)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PhoneTokens.Surface2)
                            )
                        }
                    }
                }
            }
        }
        Text(
            "正在加载片单…",
            color = PhoneTokens.TextSecondary,
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.Center)
                .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                .background(PhoneTokens.GlassDark)
                .border(0.5.dp, PhoneTokens.Hairline, RoundedCornerShape(PhoneTokens.R_PILL))
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun PhonePosterCard(v: Vod, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val req = remember(v.pic) {
        if (v.pic.isEmpty()) null
        else coil.request.ImageRequest.Builder(ctx).data(v.pic).size(PostW, PostH).build()
    }
    val scoreOn = v.score.toFloatOrNull()?.let { it > 0f } == true
    val shape = RoundedCornerShape(PhoneTokens.R_MD)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(shape)
                .background(PhoneTokens.Surface1)
                .border(0.5.dp, Color(0x0EFFFFFF), shape)
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    v.name.take(2),
                    color = Color(0x22FFFFFF),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            AsyncImage(
                model = req,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { Diag.w("img", "手机海报失败 " + v.name + " " + v.pic) }
            )

            // 底部 42% 高度柔和暗角渐变
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.42f)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xD909090B))
                        )
                    )
            )

            // 右上角精致黑金评分标（仅 score > 0 时显示）
            if (scoreOn) {
                Text(
                    v.score,
                    color = PhoneTokens.Gold,
                    fontSize = PhoneTokens.Micro,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(PhoneTokens.R_XS))
                        .background(PhoneTokens.GlassDark)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }

            // 底部暗角渐变内右对齐展示 remark
            if (v.remark.isNotEmpty()) {
                Text(
                    v.remark,
                    color = PhoneTokens.TextPrimary,
                    fontSize = PhoneTokens.Micro,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .fillMaxWidth()
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                )
            }
        }
        Text(
            v.name,
            color = PhoneTokens.TextPrimary,
            fontSize = PhoneTokens.Body,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp)
        )
    }
}

/* ============================ 手机详情页 ============================ */

@Composable
fun PhoneDetailScreen(s: UiState, isWide: Boolean) {
    val d = s.detail ?: return
    val eps = s.dEps
    val ctx = LocalContext.current
    val hit = remember(d.src, d.id, s.dLine, s.dEp) { History.vodGet(ctx, d.src, d.id) }
    val playBtnText = remember(hit) {
        if (hit != null) {
            val epLabel = hit.epName.ifEmpty { "第${hit.ei + 1}集" }
            val posPart = if (hit.posMs > 3000L) " ${History.mmss(hit.posMs)}" else ""
            "继续播放 · $epLabel$posPart"
        } else {
            "立即播放"
        }
    }
    val heroReq = remember(d.pic) {
        if (d.pic.isEmpty()) null
        else coil.request.ImageRequest.Builder(ctx).data(d.pic).size(640, 360).build()
    }
    var introExpanded by remember(d.id) { mutableStateOf(false) }
    var reverseOrder by remember(d.id) { mutableStateOf(false) }
    var epsExpanded by remember(d.id, s.dLine) {
        val initDisplay = if (s.dEp in eps.indices) s.dEp else -1
        mutableStateOf(eps.size > 24 && initDisplay >= 20)
    }

    LaunchedEffect(d.id, s.dLine, s.dEp, reverseOrder, eps.size) {
        if (eps.size > 24 && s.dEp in eps.indices) {
            val activeDisplayIdx = if (reverseOrder) eps.lastIndex - s.dEp else s.dEp
            if (activeDisplayIdx >= 20) {
                epsExpanded = true
            }
        }
    }

    val canCollapse = eps.size > 24
    val visibleCount = if (canCollapse && !epsExpanded) 20 else eps.size
    val epCols = if (eps.size <= 3) 2 else 4

    Box(Modifier.fillMaxSize().background(PhoneTokens.BgBase)) {
        // 低 API 安全沉浸头图（纯透明叠加与双层渐变，兼容 minSdk = 21）
        Box(
            Modifier
                .fillMaxWidth()
                .height(310.dp)
                .align(Alignment.TopCenter)
        ) {
            AsyncImage(
                model = heroReq,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = 0.40f
            )
            // 顶部轻微压暗保护状态栏图标
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xA8050508), Color.Transparent)
                        )
                    )
            )
            // 底部平滑融进 PhoneTokens.BgBase
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.38f to PhoneTokens.BgBase.copy(alpha = 0.28f),
                            0.74f to PhoneTokens.BgBase.copy(alpha = 0.84f),
                            1.0f to PhoneTokens.BgBase
                        )
                    )
            )
        }

        Column(Modifier.fillMaxSize()) {
            // 悬浮暗玻璃返回顶栏
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .height(56.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(PhoneTokens.GlassDark)
                        .border(0.5.dp, PhoneTokens.Hairline, CircleShape)
                        .clickable { s.closeDetail() },
                    contentAlignment = Alignment.Center
                ) {
                    BackIcon(PhoneTokens.TextPrimary, 20.dp)
                }
                Text(
                    d.name,
                    color = PhoneTokens.TextPrimary,
                    fontSize = PhoneTokens.TitleLg,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                )
            }

            if (isWide) {
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        Modifier
                            .weight(0.38f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PhoneDetailHeaderCard(d)
                        PhoneDetailPlayButton(playBtnText) { s.playDetailResume() }
                        PhoneDetailIntro(d.content, s.dLoading, introExpanded) { introExpanded = !introExpanded }
                        Spacer(Modifier.height(12.dp))
                    }
                    Column(
                        Modifier
                            .weight(0.62f)
                            .fillMaxHeight()
                    ) {
                        if (d.lines.size > 1) {
                            PhoneDetailLineRow(d, s.dLine) { s.selectDetailLine(it) }
                            Spacer(Modifier.height(12.dp))
                        }
                        PhoneDetailEpisodeHeader(
                            totalCount = eps.size,
                            reverseOrder = reverseOrder,
                            onToggleOrder = { reverseOrder = !reverseOrder }
                        )
                        Spacer(Modifier.height(8.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(epCols),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(visibleCount) { displayIdx ->
                                val origIdx = if (reverseOrder) eps.lastIndex - displayIdx else displayIdx
                                PhoneEpisodeCell(
                                    name = eps[origIdx].name,
                                    selected = s.dEp == origIdx
                                ) { s.playDetailEpisode(origIdx) }
                            }
                            if (canCollapse) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    PhoneDetailEpisodeToggle(
                                        totalCount = eps.size,
                                        expanded = epsExpanded,
                                        onToggle = { epsExpanded = !epsExpanded }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    PhoneDetailHeaderCard(d)
                    PhoneDetailPlayButton(playBtnText) { s.playDetailResume() }
                    PhoneDetailIntro(d.content, s.dLoading, introExpanded) { introExpanded = !introExpanded }
                    if (d.lines.size > 1) {
                        PhoneDetailLineRow(d, s.dLine) { s.selectDetailLine(it) }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PhoneDetailEpisodeHeader(
                            totalCount = eps.size,
                            reverseOrder = reverseOrder,
                            onToggleOrder = { reverseOrder = !reverseOrder }
                        )
                        // 手工按行排布，避免与外层 verticalScroll 嵌套滚动崩溃
                        (0 until visibleCount).toList().chunked(epCols).forEach { rowIndices ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowIndices.forEach { displayIdx ->
                                    val origIdx = if (reverseOrder) eps.lastIndex - displayIdx else displayIdx
                                    PhoneEpisodeCell(
                                        name = eps[origIdx].name,
                                        selected = s.dEp == origIdx,
                                        modifier = Modifier.weight(1f)
                                    ) { s.playDetailEpisode(origIdx) }
                                }
                                repeat(epCols - rowIndices.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        if (canCollapse) {
                            PhoneDetailEpisodeToggle(
                                totalCount = eps.size,
                                expanded = epsExpanded,
                                onToggle = { epsExpanded = !epsExpanded }
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun PhoneDetailEpisodeHeader(
    totalCount: Int,
    reverseOrder: Boolean,
    onToggleOrder: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "选集",
                color = PhoneTokens.TextPrimary,
                fontSize = PhoneTokens.TitleMd,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (totalCount == 0) "加载中…" else "共 $totalCount 集",
                color = PhoneTokens.TextMuted,
                fontSize = PhoneTokens.Caption
            )
        }
        if (totalCount > 1) {
            Row(
                Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                    .clickable(onClick = onToggleOrder)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val tint = if (reverseOrder) PhoneTokens.Gold else PhoneTokens.TextSecondary
                PhoneSortIcon(color = tint, ascending = !reverseOrder, size = 15.dp)
                Text(
                    if (reverseOrder) "倒序" else "正序",
                    color = tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun PhoneDetailEpisodeToggle(
    totalCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                .background(PhoneTokens.Surface2)
                .clickable(onClick = onToggle)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (expanded) "收起选集" else "展开全部 $totalCount 集",
                color = PhoneTokens.TextPrimary,
                fontSize = PhoneTokens.Body,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhoneDetailHeaderCard(d: Vod) {
    val ctx = LocalContext.current
    val req = remember(d.pic) {
        if (d.pic.isEmpty()) null
        else coil.request.ImageRequest.Builder(ctx).data(d.pic).size(PostW, PostH).build()
    }
    val scoreNum = remember(d.score) { d.score.trim().toDoubleOrNull() ?: 0.0 }
    val metaPills = remember(d.year, d.area, d.remark) {
        listOf(d.year.trim(), d.area.trim(), d.remark.trim()).filter { it.isNotEmpty() }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier
                .width(114.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(PhoneTokens.R_MD))
                .background(PhoneTokens.Surface1)
                .border(0.5.dp, Color(0x0EFFFFFF), RoundedCornerShape(PhoneTokens.R_MD))
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    d.name.take(2),
                    color = Color(0x2EFFFFFF),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            AsyncImage(
                model = req,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { Diag.w("img", "手机详情海报失败 " + d.name) }
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                d.name,
                color = PhoneTokens.TextPrimary,
                fontSize = PhoneTokens.Display,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                lineHeight = 25.sp,
                overflow = TextOverflow.Ellipsis
            )
            if (scoreNum > 0.0 || metaPills.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (scoreNum > 0.0) {
                        Text(
                            "★ ${d.score.trim()}",
                            color = PhoneTokens.Gold,
                            fontSize = PhoneTokens.Caption,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(PhoneTokens.R_XS))
                                .background(PhoneTokens.GoldSoft)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    metaPills.forEach { tag ->
                        Text(
                            tag,
                            color = PhoneTokens.TextSecondary,
                            fontSize = PhoneTokens.Caption,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(PhoneTokens.R_XS))
                                .background(PhoneTokens.Surface2)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            if (d.director.isNotEmpty()) {
                Text(
                    "导演：" + d.director.replace(",", " / "),
                    color = PhoneTokens.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (d.actor.isNotEmpty()) {
                Text(
                    "主演：" + d.actor.replace(",", " / "),
                    color = PhoneTokens.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PhoneDetailPlayButton(text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(PhoneTokens.R_PILL))
            .background(Brush.horizontalGradient(listOf(PhoneTokens.GoldLight, PhoneTokens.GoldDeep)))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        PhonePlayIcon(PhoneTokens.OnGold, 16.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            color = PhoneTokens.OnGold,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PhoneDetailIntro(content: String, loading: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    val body = content.ifEmpty { if (loading) "正在获取简介…" else "该片源暂未提供简介。" }
    val canExpand = content.length > 60
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "剧情简介",
                color = PhoneTokens.TextPrimary,
                fontSize = PhoneTokens.TitleMd,
                fontWeight = FontWeight.Bold
            )
            if (canExpand) {
                Box(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (expanded) "收起" else "展开",
                        color = PhoneTokens.Gold,
                        fontSize = PhoneTokens.Caption,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
        Text(
            body,
            color = PhoneTokens.TextSecondary,
            fontSize = PhoneTokens.Body,
            lineHeight = 21.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            modifier = if (canExpand) {
                Modifier.fillMaxWidth().clickable(onClick = onToggle)
            } else {
                Modifier.fillMaxWidth()
            }
        )
    }
}

@Composable
private fun PhoneDetailLineRow(d: Vod, selectedLine: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "播放线路",
            color = PhoneTokens.TextPrimary,
            fontSize = PhoneTokens.TitleMd,
            fontWeight = FontWeight.Bold
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(d.lines) { i, _ ->
                val sel = i == selectedLine
                val pillShape = RoundedCornerShape(PhoneTokens.R_PILL)
                Box(
                    Modifier
                        .height(44.dp)
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        d.lineLabel(i),
                        color = if (sel) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier
                            .clip(pillShape)
                            .background(if (sel) PhoneTokens.GoldSoft else PhoneTokens.Surface2)
                            .then(
                                if (sel) Modifier.border(0.5.dp, PhoneTokens.GoldBorder, pillShape)
                                else Modifier
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneEpisodeCell(
    name: String,
    selected: Boolean,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(PhoneTokens.R_SM)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(if (selected) PhoneTokens.GoldSoft else PhoneTokens.Surface1)
            .then(
                if (selected) Modifier.border(0.5.dp, PhoneTokens.GoldBorder, shape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 4.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(PhoneTokens.Gold)
            )
        }
        Text(
            name,
            color = if (selected) PhoneTokens.Gold else PhoneTokens.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/* ============================ 手机搜索页 ============================ */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneSearchPage(s: UiState, isWide: Boolean) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (s.q.isEmpty()) runCatching { focusRequester.requestFocus() }
    }

    val inputActive = focused || s.q.isNotEmpty()
    val pillShape = RoundedCornerShape(PhoneTokens.R_PILL)

    Column(
        Modifier
            .fillMaxSize()
            .background(PhoneTokens.BgBase)
            .statusBarsPadding()
            .displayCutoutPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // 顶部无硬框搜索栏
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable {
                        focusManager.clearFocus()
                        s.closeSearch()
                    },
                contentAlignment = Alignment.Center
            ) {
                BackIcon(PhoneTokens.TextPrimary, 20.dp)
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(pillShape)
                    .background(PhoneTokens.Surface2)
                    .then(
                        if (inputActive) Modifier.border(1.dp, PhoneTokens.GoldBorder, pillShape)
                        else Modifier
                    )
                    .padding(start = 14.dp, end = if (s.q.isNotEmpty()) 0.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PhoneSearchIcon(
                    color = if (inputActive) PhoneTokens.Gold else PhoneTokens.TextMuted,
                    filled = false,
                    size = 16.dp
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (s.q.isEmpty()) {
                        Text(
                            "搜索片名或拼音首字母",
                            color = PhoneTokens.TextMuted,
                            fontSize = PhoneTokens.Body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = s.q,
                        onValueChange = { s.updateQuery(it) },
                        singleLine = true,
                        textStyle = TextStyle(color = PhoneTokens.TextPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(PhoneTokens.Gold),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                s.submitSearch()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { focused = it.isFocused }
                    )
                }
                if (s.q.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable { s.clearQuery() },
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(PhoneTokens.TextMuted, 14.dp)
                    }
                }
            }
            Box(
                Modifier
                    .height(44.dp)
                    .widthIn(min = 44.dp)
                    .clip(RoundedCornerShape(PhoneTokens.R_SM))
                    .clickable {
                        focusManager.clearFocus()
                        s.submitSearch()
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("搜索", color = PhoneTokens.Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 内容区
        if (s.q.trim().isEmpty()) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (s.searchHistory.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PhoneHistoryIcon(PhoneTokens.Gold, 16.dp)
                                Text(
                                    "最近搜索",
                                    color = PhoneTokens.TextPrimary,
                                    fontSize = PhoneTokens.TitleMd,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Box(
                                Modifier
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(PhoneTokens.R_SM))
                                    .clickable { s.clearSearchHistory() }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("清空", color = PhoneTokens.TextMuted, fontSize = 12.sp)
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            s.searchHistory.take(10).forEach { kw ->
                                Box(
                                    Modifier
                                        .height(44.dp)
                                        .clickable {
                                            focusManager.clearFocus()
                                            s.pickSearchHistory(kw)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        kw,
                                        color = PhoneTokens.TextPrimary,
                                        fontSize = PhoneTokens.Body,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .clip(pillShape)
                                            .background(PhoneTokens.Surface1)
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "支持中文片名或拼音首字母，如「庆余年」或「qyn」",
                        color = PhoneTokens.TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            // 搜索状态行 + 结果网格
            val isNotFound = s.searchNote.startsWith("没搜到")
            val isSearching = s.searchNote.startsWith("搜索中") || s.searchNote.isEmpty()
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    s.searchNote.ifEmpty { "正在搜索…" },
                    color = if (isNotFound) PhoneTokens.Gold else PhoneTokens.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (s.results.isNotEmpty()) {
                    Text(
                        "${s.results.size} 条",
                        color = PhoneTokens.Gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (s.results.isEmpty()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (isSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = PhoneTokens.Gold,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    Text(
                        when {
                            s.searchNote.startsWith("搜索中") -> "正在并发查询片源，结果会陆续显示…"
                            s.searchNote.isNotEmpty() -> s.searchNote
                            else -> "输入片名或拼音首字母开始搜索"
                        },
                        color = PhoneTokens.TextMuted,
                        fontSize = PhoneTokens.Body,
                        textAlign = TextAlign.Center
                    )
                    if (!isSearching) {
                        Spacer(Modifier.height(16.dp))
                        Box(
                            Modifier
                                .height(44.dp)
                                .clip(pillShape)
                                .background(PhoneTokens.Surface2)
                                .clickable {
                                    focusManager.clearFocus()
                                    s.submitSearch()
                                }
                                .padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "重新搜索",
                                color = PhoneTokens.TextPrimary,
                                fontSize = PhoneTokens.Body,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            } else {
                val cols = if (isWide) 5 else 3
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(s.results.size, key = { idx -> "${s.results[idx].src}_${s.results[idx].id}_$idx" }) { i ->
                        val v = s.results[i]
                        PhonePosterCard(v) {
                            focusManager.clearFocus()
                            s.openDetail(v)
                        }
                    }
                }
            }
        }
    }
}

/* ============================ 手机电视直播 ============================ */

@Composable
fun PhoneLivePortrait(s: UiState, isWide: Boolean) {
    if (isWide) {
        Row(Modifier.fillMaxSize().background(PhoneTokens.BgBase)) {
            Column(
                Modifier
                    .weight(0.58f)
                    .fillMaxHeight()
                    .background(PhoneTokens.BgBase)
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    PhoneLiveVideoArea(s, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                }
                PhoneLiveStatusBar(s)
            }
            Box(Modifier.width(0.5.dp).fillMaxHeight().background(PhoneTokens.Hairline))
            PhoneLiveChannelList(
                s = s,
                modifier = Modifier.weight(0.42f).fillMaxHeight(),
                bottomPadding = 16.dp
            )
        }
    } else {
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Column(Modifier.fillMaxSize().background(PhoneTokens.BgBase)) {
            PhoneLiveVideoArea(s, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            PhoneLiveStatusBar(s)
            PhoneLiveChannelList(
                s = s,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                bottomPadding = 92.dp + navBottom
            )
        }
    }
}

@Composable
private fun PhoneLiveStatusBar(s: UiState) {
    val c = s.live.channels.getOrNull(s.live.cur)
    val srcTotal = s.live.srcCount.coerceAtLeast(1)
    val srcNum = (s.live.srcIndex + 1).coerceIn(1, srcTotal)
    val pillShape = RoundedCornerShape(PhoneTokens.R_PILL)

    Column(Modifier.fillMaxWidth().background(PhoneTokens.Surface1)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(start = 14.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(PhoneTokens.LiveDot)
            )
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        c?.name ?: "正在加载频道…",
                        color = PhoneTokens.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (c != null && c.isIntranetOnly && s.live.publicFirstActive) {
                        Text(
                            "内网",
                            color = PhoneTokens.TextSecondary,
                            fontSize = PhoneTokens.Micro,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(PhoneTokens.R_XS))
                                .background(PhoneTokens.Surface3)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (c != null) {
                    Text(
                        "${c.group} · 线路 $srcNum/$srcTotal",
                        color = PhoneTokens.TextSecondary,
                        fontSize = PhoneTokens.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(
                Modifier
                    .height(44.dp)
                    .clickable { s.nextLiveSource() },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    Modifier
                        .height(34.dp)
                        .clip(pillShape)
                        .background(PhoneTokens.Surface2)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PhoneSignalIcon(PhoneTokens.Gold, 13.dp)
                    Text(
                        "换源",
                        color = PhoneTokens.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { s.setLiveFullscreen(true) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(PhoneTokens.Surface2),
                    contentAlignment = Alignment.Center
                ) {
                    FullscreenIcon(PhoneTokens.TextPrimary, exit = false, s = 16.dp)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(PhoneTokens.Hairline))
    }
}

@Composable
private fun PhoneLiveVideoArea(s: UiState, modifier: Modifier) {
    val c = s.live.channels.getOrNull(s.live.cur)
    var ctrlShow by remember { mutableStateOf(true) }
    val pillShape = RoundedCornerShape(PhoneTokens.R_PILL)

    LaunchedEffect(ctrlShow, s.live.cur, s.live.isPlaying) {
        if (ctrlShow && s.live.isPlaying && !s.live.failed) {
            delay(4000)
            ctrlShow = false
        }
    }

    Box(
        modifier
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { ctrlShow = !ctrlShow }
    ) {
        Video(s.live.player, s.scaleMode, s.live.vw, s.live.vh, s.live.par)

        if (s.live.playState == Player.STATE_BUFFERING && !s.live.failed) {
            Row(
                Modifier
                    .align(Alignment.Center)
                    .clip(pillShape)
                    .background(PhoneTokens.GlassDark)
                    .border(0.5.dp, PhoneTokens.Hairline, pillShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    color = PhoneTokens.Gold,
                    strokeWidth = 2.dp
                )
                Text("正在缓冲…", color = PhoneTokens.TextPrimary, fontSize = 12.sp)
            }
        }

        if (s.live.failed || s.live.liveError.isNotEmpty()) {
            val cardShape = RoundedCornerShape(PhoneTokens.R_MD)
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 16.dp)
                    .clip(cardShape)
                    .background(PhoneTokens.Surface1.copy(alpha = 0.94f))
                    .border(0.5.dp, PhoneTokens.Hairline, cardShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    s.live.liveError.ifEmpty { "当前频道暂时无法播放" },
                    color = PhoneTokens.TextPrimary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .height(44.dp)
                            .clip(pillShape)
                            .background(PhoneTokens.Gold)
                            .clickable { s.retryLive() }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("重试", color = PhoneTokens.OnGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier
                            .height(44.dp)
                            .clip(pillShape)
                            .background(PhoneTokens.Surface2)
                            .clickable { s.nextLiveSource() }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("下一线路", color = PhoneTokens.TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        AnimatedVisibility(
            ctrlShow,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color(0xD8050508), Color(0x55050508), Color.Transparent))
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    c?.name ?: "正在加载频道…",
                    color = PhoneTokens.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val srcLabel = if (s.live.srcCount > 1) "线路 ${s.live.srcIndex + 1}/${s.live.srcCount}" else "换线"
                Box(
                    Modifier
                        .height(44.dp)
                        .clickable { s.nextLiveSource() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        srcLabel,
                        color = PhoneTokens.TextPrimary,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(pillShape)
                            .background(PhoneTokens.GlassDark)
                            .border(0.5.dp, PhoneTokens.Hairline, pillShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Box(
                    Modifier
                        .height(44.dp)
                        .clickable { s.cycleScale() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        SCALE_SHORT[s.scaleMode],
                        color = PhoneTokens.Gold,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(pillShape)
                            .background(PhoneTokens.GlassDark)
                            .border(0.5.dp, PhoneTokens.Hairline, pillShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        AnimatedVisibility(
            ctrlShow,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd)
        ) {
            Box(
                Modifier
                    .padding(8.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(PhoneTokens.GlassDark)
                    .border(0.5.dp, PhoneTokens.Hairline, CircleShape)
                    .clickable { s.setLiveFullscreen(true) },
                contentAlignment = Alignment.Center
            ) {
                FullscreenIcon(PhoneTokens.TextPrimary, exit = false, s = 18.dp)
            }
        }
    }
}

@Composable
fun PhoneLiveFullscreen(s: UiState) {
    val c = s.live.channels.getOrNull(s.live.cur)
    var ctrlShow by remember { mutableStateOf(true) }
    var drawerOpen by remember { mutableStateOf(false) }
    val pillShape = RoundedCornerShape(PhoneTokens.R_PILL)

    LaunchedEffect(ctrlShow, drawerOpen, s.live.cur, s.live.isPlaying) {
        if (ctrlShow && !drawerOpen && s.live.isPlaying && !s.live.failed) {
            delay(4000)
            ctrlShow = false
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (drawerOpen) drawerOpen = false else ctrlShow = !ctrlShow
            }
    ) {
        Video(s.live.player, s.scaleMode, s.live.vw, s.live.vh, s.live.par)

        if (s.live.playState == Player.STATE_BUFFERING && !s.live.failed) {
            Row(
                Modifier
                    .align(Alignment.Center)
                    .clip(pillShape)
                    .background(PhoneTokens.GlassDark)
                    .border(0.5.dp, PhoneTokens.Hairline, pillShape)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = PhoneTokens.Gold,
                    strokeWidth = 2.dp
                )
                Text("正在缓冲…", color = PhoneTokens.TextPrimary, fontSize = 12.sp)
            }
        }

        if (s.live.failed || s.live.liveError.isNotEmpty()) {
            val cardShape = RoundedCornerShape(PhoneTokens.R_LG)
            Column(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(0.76f)
                    .widthIn(max = 360.dp)
                    .clip(cardShape)
                    .background(PhoneTokens.Surface1.copy(alpha = 0.95f))
                    .border(0.5.dp, PhoneTokens.Hairline, cardShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    s.live.liveError.ifEmpty { "当前频道暂时无法播放" },
                    color = PhoneTokens.TextPrimary,
                    fontSize = PhoneTokens.Body,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .height(44.dp)
                            .clip(pillShape)
                            .background(PhoneTokens.Gold)
                            .clickable { s.retryLive() }
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("重试", color = PhoneTokens.OnGold, fontSize = PhoneTokens.Body, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier
                            .height(44.dp)
                            .clip(pillShape)
                            .background(PhoneTokens.Surface2)
                            .clickable { s.nextLiveSource() }
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("下一线路", color = PhoneTokens.TextPrimary, fontSize = PhoneTokens.Body)
                    }
                }
            }
        }

        // 顶控制条：深邃平滑渐层暗角 + 暗玻璃胶囊按钮
        AnimatedVisibility(
            ctrlShow && !drawerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color(0xD8050508), Color(0x66050508), Color.Transparent))
                    )
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(PhoneTokens.GlassDark)
                        .border(0.5.dp, PhoneTokens.Hairline, CircleShape)
                        .clickable { s.setLiveFullscreen(false) },
                    contentAlignment = Alignment.Center
                ) {
                    BackIcon(PhoneTokens.TextPrimary, 20.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (c != null) "${s.live.cur + 1}. ${c.name}" else "正在加载频道…",
                        color = PhoneTokens.TextPrimary,
                        fontSize = PhoneTokens.TitleMd,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (c != null) {
                        Text(
                            "${c.group} · 线路 ${s.live.srcIndex + 1}/${s.live.srcCount.coerceAtLeast(1)}",
                            color = PhoneTokens.TextSecondary,
                            fontSize = PhoneTokens.Caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    Modifier
                        .height(44.dp)
                        .clickable { s.nextLiveSource() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "切换线路",
                        color = PhoneTokens.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(pillShape)
                            .background(PhoneTokens.GlassDark)
                            .border(0.5.dp, PhoneTokens.Hairline, pillShape)
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    )
                }
                Box(
                    Modifier
                        .height(44.dp)
                        .clickable { s.cycleScale() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "画面 ${SCALE_SHORT[s.scaleMode]}",
                        color = PhoneTokens.Gold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(pillShape)
                            .background(PhoneTokens.GlassDark)
                            .border(0.5.dp, PhoneTokens.Hairline, pillShape)
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // 底控制条：深邃平滑渐层暗角 + 暗玻璃胶囊按钮
        AnimatedVisibility(
            ctrlShow && !drawerOpen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0x66050508), Color(0xD8050508)))
                    )
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (s.live.channels.isNotEmpty()) "共 ${s.live.channels.size} 个频道" else "",
                    color = PhoneTokens.TextSecondary,
                    fontSize = PhoneTokens.Caption
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        Modifier
                            .height(44.dp)
                            .clip(pillShape)
                            .background(PhoneTokens.GlassDark)
                            .border(0.5.dp, PhoneTokens.Hairline, pillShape)
                            .clickable { drawerOpen = true }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ListIcon(PhoneTokens.Gold, 16.dp)
                        Text(
                            "频道列表",
                            color = PhoneTokens.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PhoneTokens.GlassDark)
                            .border(0.5.dp, PhoneTokens.Hairline, CircleShape)
                            .clickable { s.setLiveFullscreen(false) },
                        contentAlignment = Alignment.Center
                    ) {
                        FullscreenIcon(PhoneTokens.TextPrimary, exit = true, s = 18.dp)
                    }
                }
            }
        }

        // 右侧无硬框半透明频道抽屉
        AnimatedVisibility(
            drawerOpen,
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
                    ) { drawerOpen = false }
            )
        }
        AnimatedVisibility(
            drawerOpen,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Row(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.78f)
                    .widthIn(max = 360.dp)
                    .background(PhoneTokens.BgBase.copy(alpha = 0.94f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
            ) {
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(PhoneTokens.Hairline))
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .padding(start = 16.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "频道列表",
                            color = PhoneTokens.TextPrimary,
                            fontSize = PhoneTokens.TitleMd,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { drawerOpen = false },
                            contentAlignment = Alignment.Center
                        ) {
                            CloseIcon(PhoneTokens.TextSecondary, 16.dp)
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(PhoneTokens.Hairline))
                    PhoneLiveChannelList(
                        s = s,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        onPicked = { drawerOpen = false },
                        bottomPadding = 16.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneLiveChannelList(
    s: UiState,
    modifier: Modifier,
    onPicked: () -> Unit = {},
    bottomPadding: Dp = 16.dp,
) {
    val groups = s.live.groups
    var selGroup by remember { mutableIntStateOf(0) }
    var locatedOnce by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val pillShape = RoundedCornerShape(PhoneTokens.R_PILL)

    LaunchedEffect(s.live.channels.size, groups.size) {
        if (groups.isNotEmpty()) {
            if (!locatedOnce) {
                selGroup = s.live.locate().first.coerceIn(0, groups.size - 1)
                locatedOnce = true
            } else {
                selGroup = selGroup.coerceIn(0, groups.size - 1)
            }
        }
    }

    if (s.live.channels.isEmpty()) {
        Box(modifier.background(PhoneTokens.BgBase), contentAlignment = Alignment.Center) {
            Text("正在加载频道列表…", color = PhoneTokens.TextMuted, fontSize = PhoneTokens.Body)
        }
        return
    }

    val kw = filter.trim()

    Column(modifier.background(PhoneTokens.BgBase)) {
        // 顶部无框本地频道快搜条
        Box(
            Modifier
                .fillMaxWidth()
                .background(PhoneTokens.BgBase)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(pillShape)
                    .background(PhoneTokens.Surface2)
                    .then(
                        if (kw.isNotEmpty()) Modifier.border(0.5.dp, PhoneTokens.GoldBorder, pillShape)
                        else Modifier
                    )
                    .padding(start = 14.dp, end = if (filter.isNotEmpty()) 0.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PhoneSearchIcon(
                    color = if (kw.isNotEmpty()) PhoneTokens.Gold else PhoneTokens.TextMuted,
                    filled = false,
                    size = 15.dp
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (filter.isEmpty()) {
                        Text(
                            "快速筛选频道名或分组",
                            color = PhoneTokens.TextMuted,
                            fontSize = PhoneTokens.Body,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        singleLine = true,
                        textStyle = TextStyle(color = PhoneTokens.TextPrimary, fontSize = PhoneTokens.Body),
                        cursorBrush = SolidColor(PhoneTokens.Gold),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (filter.isNotEmpty()) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable {
                                filter = ""
                                focusManager.clearFocus()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(PhoneTokens.TextMuted, 14.dp)
                    }
                }
            }
        }

        if (kw.isNotEmpty()) {
            // 跨全量频道忽略大小写匹配 name 或 group，扁平列表直出
            val matched = remember(s.live.channels, kw) {
                s.live.channels.withIndex().filter { (_, ch) ->
                    ch.name.contains(kw, ignoreCase = true) || ch.group.contains(kw, ignoreCase = true)
                }
            }
            if (matched.isEmpty()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "未找到与「$kw」匹配的频道",
                        color = PhoneTokens.TextMuted,
                        fontSize = PhoneTokens.Body,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier
                            .height(44.dp)
                            .clip(pillShape)
                            .background(PhoneTokens.Surface2)
                            .clickable {
                                filter = ""
                                focusManager.clearFocus()
                            }
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("清空筛选", color = PhoneTokens.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            } else {
                LazyColumn(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 2.dp, bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(matched, key = { _, ic -> "filter_${ic.index}" }) { _, ic ->
                        PhoneLiveChannelRow(
                            ic = ic,
                            active = ic.index == s.live.cur,
                            publicFirstActive = s.live.publicFirstActive,
                            showGroupSubtitle = true,
                            onClick = {
                                focusManager.clearFocus()
                                s.selectLiveChannel(ic.index, enterFullscreen = false)
                                onPicked()
                            }
                        )
                    }
                }
            }
        } else {
            // 无硬竖线优雅双栏（色差分层：BgElevated | BgBase）
            Row(Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    Modifier
                        .width(96.dp)
                        .fillMaxHeight()
                        .background(PhoneTokens.BgElevated),
                    contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding)
                ) {
                    itemsIndexed(groups) { i, gName ->
                        val sel = i == selGroup
                        val isRecent = gName == LiveController.RECENT
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .background(if (sel) PhoneTokens.Surface1 else Color.Transparent)
                                .clickable { selGroup = i },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .height(if (sel) 18.dp else 0.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(PhoneTokens.Gold)
                            )
                            Text(
                                gName,
                                color = when {
                                    isRecent -> PhoneTokens.Gold
                                    sel -> PhoneTokens.TextPrimary
                                    else -> PhoneTokens.TextSecondary
                                },
                                fontSize = 12.sp,
                                fontWeight = if (sel || isRecent) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )
                        }
                    }
                }

                // 右列频道
                val chs = s.live.inGroup(selGroup)
                val chState = rememberLazyListState()
                LaunchedEffect(selGroup) { chState.scrollToItem(0) }
                LazyColumn(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(PhoneTokens.BgBase),
                    state = chState,
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 6.dp, bottom = bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(chs, key = { _, ic -> "ch_${selGroup}_${ic.index}" }) { _, ic ->
                        PhoneLiveChannelRow(
                            ic = ic,
                            active = ic.index == s.live.cur,
                            publicFirstActive = s.live.publicFirstActive,
                            showGroupSubtitle = false,
                            onClick = {
                                s.selectLiveChannel(ic.index, enterFullscreen = false)
                                onPicked()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhoneLiveChannelRow(
    ic: IndexedValue<Channel>,
    active: Boolean,
    publicFirstActive: Boolean,
    showGroupSubtitle: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(PhoneTokens.R_SM))
            .background(if (active) PhoneTokens.GoldSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (active) {
            Box(Modifier.widthIn(min = 24.dp), contentAlignment = Alignment.CenterStart) {
                LiveWaveIndicator(PhoneTokens.Gold, 14.dp)
            }
        } else {
            Text(
                "${ic.index + 1}",
                color = PhoneTokens.TextMuted,
                fontSize = PhoneTokens.Caption,
                modifier = Modifier.widthIn(min = 24.dp)
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                ic.value.name,
                color = if (active) PhoneTokens.Gold else PhoneTokens.TextPrimary,
                fontSize = PhoneTokens.Body,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showGroupSubtitle && ic.value.group.isNotEmpty()) {
                Text(
                    ic.value.group,
                    color = PhoneTokens.TextMuted,
                    fontSize = PhoneTokens.Micro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (ic.value.isIntranetOnly && publicFirstActive) {
            Text(
                "内网",
                color = PhoneTokens.TextSecondary,
                fontSize = PhoneTokens.Micro,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(PhoneTokens.R_XS))
                    .background(PhoneTokens.Surface3)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        if (ic.value.urls.size > 1) {
            Text(
                "${ic.value.urls.size}源",
                color = PhoneTokens.TextMuted,
                fontSize = PhoneTokens.Caption
            )
        }
    }
}

/* ============================ 手机工具底部抽屉 ============================ */

@Composable
fun PhoneToolsSheet(s: UiState, ver: String) {
    val cacheMb = remember(s.phoneToolsOpen) { if (s.phoneToolsOpen) s.cacheSizeMb() else 0L }
    val sheetShape = RoundedCornerShape(topStart = PhoneTokens.R_XL, topEnd = PhoneTokens.R_XL)

    AnimatedVisibility(
        s.phoneToolsOpen,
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
                ) { s.closeTools() }
        )
    }

    AnimatedVisibility(
        s.phoneToolsOpen,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .clip(sheetShape)
                    .background(PhoneTokens.Surface1)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {}
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 拖拽把手
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0x33FFFFFF))
                    )
                }

                // 标题行
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "工具与设置",
                        color = PhoneTokens.TextPrimary,
                        fontSize = PhoneTokens.TitleLg,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(PhoneTokens.Surface2)
                            .clickable { s.closeTools() },
                        contentAlignment = Alignment.Center
                    ) {
                        CloseIcon(PhoneTokens.TextSecondary, 16.dp)
                    }
                }

                // 组一：显示与播放
                PhoneToolsGroup("显示与播放") {
                    // 1. 界面模式分段控制器
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "界面模式",
                                color = PhoneTokens.TextPrimary,
                                fontSize = PhoneTokens.TitleMd,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "当前生效：${if (s.isTv) "TV" else "手机"}",
                                color = PhoneTokens.Gold,
                                fontSize = PhoneTokens.Caption
                            )
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                                .background(PhoneTokens.Surface3)
                        ) {
                            UiModePref.values().forEach { pref ->
                                val sel = s.profile.pref == pref
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                                        .background(if (sel) PhoneTokens.Gold else PhoneTokens.Surface3)
                                        .clickable { s.setUiModePref(pref) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        pref.label,
                                        color = if (sel) PhoneTokens.OnGold else PhoneTokens.TextSecondary,
                                        fontSize = PhoneTokens.Body,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }

                    PhoneToolsDivider()

                    // 2. 直播外网公共源优先开关
                    val livePublicSub = when {
                        s.live.intranetReachable == true -> "当前网络可直连电信内网源"
                        s.live.intranetReachable == false && s.livePreferPublic -> "外网环境：已优先公共源，纯内网台已标注"
                        !s.livePreferPublic -> "已关闭，按默认顺序加载（电信内网优先）"
                        else -> "外网自动探测电信内网（1.5s），不通时优先公共源"
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable { s.setLivePreferPublicPref(!s.livePreferPublic) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "直播外网公共源优先",
                                color = PhoneTokens.TextPrimary,
                                fontSize = PhoneTokens.TitleMd,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(livePublicSub, color = PhoneTokens.TextSecondary, fontSize = PhoneTokens.Caption)
                        }
                        Switch(
                            checked = s.livePreferPublic,
                            onCheckedChange = { s.setLivePreferPublicPref(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PhoneTokens.OnGold,
                                checkedTrackColor = PhoneTokens.Gold,
                                checkedBorderColor = PhoneTokens.Gold,
                                uncheckedThumbColor = PhoneTokens.TextSecondary,
                                uncheckedTrackColor = PhoneTokens.Surface3,
                                uncheckedBorderColor = PhoneTokens.Surface3
                            )
                        )
                    }
                }

                // 组二：诊断与维护
                PhoneToolsGroup("诊断与维护") {
                    // 3. 线路自检
                    PhoneToolRow(
                        icon = { PhoneSignalIcon(PhoneTokens.Gold, 20.dp) },
                        title = "线路自检",
                        subtitle = "检测当前点播片源与接口连通性",
                        badge = null,
                        onClick = {
                            s.closeTools()
                            s.runSelfTest()
                        }
                    )

                    PhoneToolsDivider()

                    // 4. 清除缓存
                    PhoneToolRow(
                        icon = { PhoneTrashIcon(PhoneTokens.Gold, 20.dp) },
                        title = "清除缓存",
                        subtitle = "约 $cacheMb MB",
                        badge = "清理",
                        onClick = {
                            s.closeTools()
                            s.clearCacheAndNotify()
                        }
                    )

                    PhoneToolsDivider()

                    // 5. 检查更新
                    PhoneToolRow(
                        icon = { PhoneUpdateIcon(PhoneTokens.Gold, 20.dp) },
                        title = "检查更新",
                        subtitle = "当前版本 v$ver",
                        badge = "检查",
                        onClick = {
                            s.closeTools()
                            s.checkUpdate()
                        }
                    )
                }
            }
        }
    }
}

/** 工具抽屉无框分组卡片：组名小字 + Surface2 圆角卡（无 1.dp 边框） */
@Composable
private fun PhoneToolsGroup(
    title: String,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            title,
            color = PhoneTokens.TextMuted,
            fontSize = PhoneTokens.Caption,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp)
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(PhoneTokens.R_LG))
                .background(PhoneTokens.Surface2),
            content = content
        )
    }
}

/** 组内行间 0.5.dp 发丝分隔线 */
@Composable
private fun PhoneToolsDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(0.5.dp)
            .background(PhoneTokens.Hairline)
    )
}

@Composable
private fun PhoneToolRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    badge: String?,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = PhoneTokens.TextPrimary,
                fontSize = PhoneTokens.TitleMd,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                color = PhoneTokens.TextSecondary,
                fontSize = PhoneTokens.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badge != null) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(PhoneTokens.R_PILL))
                    .background(PhoneTokens.Surface3)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(badge, color = PhoneTokens.TextSecondary, fontSize = PhoneTokens.Caption)
            }
        }
        PhoneChevronRightIcon(PhoneTokens.TextMuted, 14.dp)
    }
}
