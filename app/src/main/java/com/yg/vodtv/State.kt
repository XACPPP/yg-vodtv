package com.yg.vodtv

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class Zone { BAR, PLAY, PANEL, TABS, SEARCH, GRID, SEARCH_PAGE, RESULTS, DETAIL, VOD_PLAY }
enum class Rk { L, R, U, D, OK, B, M }

val KB = ('A'..'Z').map { it.toString() } + ('0'..'9').map { it.toString() } + listOf("删", "清", "结果")

/**
 * 画面比例三档，语义与旧 Java 版 PlayerActivity 的 MODE_AUTO / MODE_FIT / MODE_FILL 完全一致：
 * 自动=按视频与屏幕宽高比差 ≤4% 就铺满否则适应；适应=完整显示两侧留黑；铺满=等比放大裁掉超出。
 */
val SCALE_SHORT = arrayOf("自动", "适应", "铺满")
val SCALE_FULL = arrayOf(
    "自动（按视频比例判断）",
    "适应（完整显示，两侧留黑）",
    "铺满（超出部分裁掉）",
)

/** 全部按键与触控语义动作集中在这里，界面按状态渲染并调用动作方法。 */
class UiState(private val ctx: Context, private val scope: CoroutineScope, private val onExit: () -> Unit) {
    /** 外部遥控器硬键路由触发时强制锁 TV 模式 */
    private var forcedTv = false
    var profile by mutableStateOf(DeviceDetector.detect(ctx, false)); private set
    val isTv: Boolean get() = profile.isTv

    val live = LiveController(ctx, scope)
    /** TV 首次默认直播，手机首次默认点播，后续均记住上次切换习惯 */
    var mode by mutableStateOf(Prefs.mode(ctx, if (profile.isTv) "live" else "vod"))
    var zone by mutableStateOf(Zone.BAR)
    var bar by mutableIntStateOf(if (mode == "vod") 1 else 0)
    var barShow by mutableStateOf(true)
    var osd by mutableStateOf(false)
    var pc by mutableIntStateOf(0); var pi by mutableIntStateOf(0); var col by mutableIntStateOf(1)
    var tab by mutableIntStateOf(0); var g by mutableIntStateOf(0)
    var kb by mutableIntStateOf(0); var rg by mutableIntStateOf(0)
    var q by mutableStateOf("")

    /** 手机端 UI 与播放控制扩展状态 */
    var phoneToolsOpen by mutableStateOf(false)
    @set:JvmName("_setLiveFullscreen") var liveFullscreen by mutableStateOf(false); private set
    @set:JvmName("_setPlayerLocked") var playerLocked by mutableStateOf(false); private set
    var playbackSpeed by mutableFloatStateOf(Prefs.playbackSpeed(ctx))
    var livePreferPublic by mutableStateOf(Prefs.livePreferPublic(ctx))
    var searchHistory by mutableStateOf<List<String>>(History.searchAll(ctx))
    var onWindowPolicyChanged: (() -> Unit)? = null

    /** 点播分类条：0 号恒为「推荐」，其余是各源分类表归并后的结果（异步到手后替换） */
    var cats by mutableStateOf<List<Cat>>(Cats.cached(ctx) ?: listOf(Cat("推荐", emptySet(), emptySet())))
    /** 各源的真实分类（不含本地虚拟出来的「继续观看」），刷新分类表后从这里重建分类条 */
    private var realCats: List<Cat> = listOf(Cat("推荐", emptySet(), emptySet()))
    /** 网格空着时的提示语：空数组画骨架屏，有这句话就画提示，别让「继续观看」没记录时一直转圈 */
    var emptyMsg by mutableStateOf("")
    /** 搜索框下面那行状态：正在搜什么、首字母翻成了什么、一共几条 */
    var searchNote by mutableStateOf("")
    var items by mutableStateOf<List<Vod>>(emptyList())
    var results by mutableStateOf<List<Vod>>(emptyList())
    var playing by mutableStateOf<Vod?>(null)
    var toast by mutableStateOf("")

    /** 在线更新浮层：null = 没在更新；非空时界面盖一层进度卡并把遥控器焦点抢过来 */
    var upd by mutableStateOf<UpdState?>(null)
    private var updJob: Job? = null

    /** 画面比例：菜单键循环三档，记到下一次开机（旧 Java 版是按频道记，这里全局一份更省事） */
    var scaleMode by mutableIntStateOf(Prefs.scale(ctx))
    /** 右上角状态胶囊：网络通不通，15 秒刷一次，换网不用重启 */
    var online by mutableStateOf(true)

    /* 详情页：detail 是列表那条，进来后再异步补简介与完整线路 */
    var detail by mutableStateOf<Vod?>(null)
    var dLine by mutableIntStateOf(0)      // 当前线路
    var dEp by mutableIntStateOf(0)        // 当前集（当前线路内的序号）
    var dFocus by mutableStateOf(false)    // true = 焦点在「线路」那排，false = 选集
    var dLoading by mutableStateOf(false)  // 正在补详情（简介还没到手）
    private var detailBack = Zone.GRID

    /** 播放页集数状态：用于「第 3/12 集」和 ▲▼ 切集 */
    var epLine by mutableIntStateOf(0)
    var epIdx by mutableIntStateOf(0)

    val dEps: List<Episode> get() = detail?.lines?.getOrNull(dLine)?.eps ?: emptyList()
    val epTotal: Int get() = playing?.lines?.getOrNull(epLine)?.eps?.size ?: 0
    val epNow: String get() = playing?.lines?.getOrNull(epLine)?.eps?.getOrNull(epIdx)?.name ?: ""

    private var auto = profile.isTv && mode == "live"
    private var exitPending = false
    private var vodBack = Zone.GRID
    private var idle: Job? = null; private var toastJob: Job? = null
    private var tabJob: Job? = null; private var searchJob: Job? = null
    /** 点播播放期间每 5 秒写一次进度，退出/切后台各补一次 */
    private var vodTick: Job? = null

    init {
        live.applyDeviceProfile(profile.isTv)
        live.onVodFail = { msg -> toast(msg, 3000) }
        // 上一个版本下过的更新包已经装完就删掉，别长期占着 12MB 空间
        runCatching { Upd.cleanup(ctx) }
        scope.launch {
            live.load()
            if (mode == "live") live.startCurrent()
            // 公共直播源后台刷新，拉到的新版本下次启动生效（拉不到就继续用包里那份）
            LiveData.refresh(ctx)
        }
        tab = Prefs.tab(ctx).coerceIn(0, cats.size - 1)
        if (mode == "vod") loadTab(tab)
        // 分类表要连 14 个源：先用盘上的分类表秒出分类条，后台刷新到手后替换；当前分类按名字续上
        scope.launch {
            val c = runCatching { Cats.load(ctx) }.getOrDefault(cats)
            if (c.size > 1) {
                val cur = cats.getOrNull(tab)?.name ?: "推荐"
                realCats = c
                val rebuilt = withLocalCats(c)
                cats = rebuilt
                val i = rebuilt.indexOfFirst { it.name == cur }.coerceAtLeast(0)
                tab = i; Prefs.setTab(ctx, i)
                if (mode == "vod") loadTab(i)
            }
            // 分类到齐后后台预取：前 3 档先热，其余陆续缓存（直播播放时自动暂停）
            VodRepo.prefetch(ctx, cats) { mode == "live" }
        }
        arm()
        scope.launch { while (true) { online = netOn(); delay(15_000) } }
    }

    private fun netOn(): Boolean = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        @Suppress("DEPRECATION")
        cm.activeNetworkInfo?.isConnected == true
    }.getOrDefault(true)

    /** 菜单键：自动 → 适应 → 铺满 → 自动（直播和点播共用一份设置） */
    fun cycleScale() {
        scaleMode = (scaleMode + 1) % 3
        Prefs.setScale(ctx, scaleMode)
        Diag.w("play", "画面切到 " + SCALE_FULL[scaleMode])
        toast("画面：" + SCALE_FULL[scaleMode], 2200)
    }

    fun toast(t: String, ms: Long = 2000) {
        toast = t; toastJob?.cancel()
        toastJob = scope.launch { delay(ms); toast = ""; exitPending = false }
    }

    /**
     * 在线更新主流程：下载 → 拉起安装器。
     * 下载期间画面上的浮层显示百分比和速度；失败停在 ERROR，用户可以按 OK 重来、按返回退出。
     */
    fun startUpdate(info: Update.Info, cur: String) {
        updJob?.cancel()
        upd = UpdState(UpdPhase.DOWNLOAD, info.tag, cur)
        Diag.w("upd", "开始下载 " + info.tag + " " + info.url)
        updJob = scope.launch {
            val f = runCatching {
                Upd.download(ctx, info.tag, info.url) { d, t, sp ->
                    upd = upd?.copy(done = d, total = t, speed = sp)
                }
            }.getOrElse { e ->
                Diag.w("upd", "下载失败 " + e.javaClass.simpleName + ":" + e.message)
                upd = upd?.copy(phase = UpdPhase.ERROR, err = (e.message ?: e.javaClass.simpleName))
                return@launch
            }
            Diag.w("upd", "下载完成 " + f.absolutePath + " " + f.length() + "B")
            upd = upd?.copy(phase = UpdPhase.READY, done = f.length(), total = f.length(), speed = 0)
            delay(350)   // 让「下载完成」这行字闪一下，别一帧就跳走
            val err = Upd.install(ctx, f, isTv)
            if (err.isEmpty()) {
                Diag.w("upd", "已拉起安装器")
                upd = upd?.copy(phase = UpdPhase.LAUNCH)
            } else {
                Diag.w("upd", "安装器失败 " + err)
                upd = upd?.copy(phase = UpdPhase.ERROR, err = err)
            }
        }
    }

    /** 关闭更新浮层（下载中则同时取消下载） */
    fun dismissUpdate() {
        val u = upd ?: return
        if (u.phase == UpdPhase.DOWNLOAD) {
            updJob?.cancel(); Diag.w("upd", "用户取消下载"); upd = null
        } else {
            Diag.w("upd", "关闭更新浮层 " + u.phase); upd = null
        }
    }

    /** 重试当前更新（APK 已完整下载则直接重新拉起安装器，否则重下） */
    fun retryUpdate() {
        val u = upd ?: return
        when (u.phase) {
            UpdPhase.ERROR -> {
                val f = Upd.apkFile(ctx, u.tag)
                if (f.exists() && f.length() > 1024L * 1024L) {
                    // 包还在（多半是安装器那步失败），直接重试安装，不必重下 12MB
                    val err = Upd.install(ctx, f, isTv)
                    upd = if (err.isEmpty()) u.copy(phase = UpdPhase.LAUNCH, err = "")
                    else u.copy(phase = UpdPhase.ERROR, err = err)
                } else {
                    scope.launch {
                        upd = u.copy(phase = UpdPhase.DOWNLOAD, err = "")
                        val info = runCatching { Update.latest() }.getOrNull()
                        if (info == null || info.url.isEmpty()) {
                            upd = u.copy(phase = UpdPhase.ERROR, err = "拿不到下载地址，请检查网络")
                            return@launch
                        }
                        startUpdate(info, u.cur)
                    }
                }
            }
            UpdPhase.LAUNCH -> {
                val err = Upd.install(ctx, Upd.apkFile(ctx, u.tag), isTv)
                if (err.isNotEmpty()) upd = u.copy(phase = UpdPhase.ERROR, err = err)
            }
            else -> {}
        }
    }

    /** 更新浮层里的按键：OK 重试/重新拉起，返回关掉浮层 */
    private fun updKey(k: Rk) {
        when (k) {
            Rk.B -> dismissUpdate()
            Rk.OK -> retryUpdate()
            else -> {}
        }
    }

    /** 播放页无操作隐藏菜单（TV 2 秒、手机 4 秒）；仅 TV 端在直播卡片停留 2 秒自动进全屏 */
    private fun arm() {
        idle?.cancel()
        if (zone == Zone.PLAY || zone == Zone.VOD_PLAY) {
            val timeout = if (isTv) 2000L else 4000L
            idle = scope.launch { delay(timeout); barShow = false; osd = false }
        } else if (isTv && zone == Zone.BAR && mode == "live" && auto && bar == 0) {
            idle = scope.launch { delay(2000); zone = Zone.PLAY; barShow = false; osd = true; arm() }
        }
    }

    private fun applyMode(m: String) {
        if (m == mode) return
        mode = m; Prefs.setMode(ctx, m); g = 0
        if (m == "vod") { live.stop(); loadTab(tab) } else live.startCurrent()
    }

    /**
     * 外部入口：遥控器「直播键」「影视键」把人送进来时要直接落在对应界面上。
     * 壳 APK 发来的 Intent 带 mode=live|vod；MainActivity 是 singleTask，二次拉起走 onNewIntent，
     * 所以冷启动与热启动都调这一个口子。
     *
     * 规则：正在播的东西一律让位——点播播放页按直播键要停播放器，反之亦然；
     * 落在直播=直接出画面（等价于在 Zone.BAR 按 OK 进播放），落在点播=分类条停在「影视点播」。
     */
    fun applyRoute(m: String) {
        if (m != "live" && m != "vod") return
        forcedTv = true
        profile = DeviceDetector.detect(ctx, forcedTv = true)
        live.applyDeviceProfile(true)
        liveFullscreen = false
        playerLocked = false
        phoneToolsOpen = false
        if (zone == Zone.VOD_PLAY) {
            live.player.stop(); live.vod = false; zone = Zone.BAR
        } else if (zone == Zone.PLAY && m == "vod") {
            live.stop(); zone = Zone.BAR
        }
        if (m != mode) applyMode(m)
        detail = null; dFocus = false; playing = null
        auto = false
        if (m == "live") {
            bar = 0; zone = Zone.PLAY; barShow = true; osd = true
            when {
                live.channels.isEmpty() -> toast("直播源还在加载…")   // init 里 load 完会自动起播
                live.vod || !live.player.playWhenReady -> live.startCurrent()
            }
        } else {
            bar = 1; zone = Zone.BAR; barShow = true
        }
        arm()
        onWindowPolicyChanged?.invoke()
        Diag.w("key", "route " + m + " → " + zone.name)
    }

    /** 退到后台时是不是我们自己把播放停掉的：是的话回前台要接着放 */
    private var stoppedByBackground = false

    /**
     * 退到后台（回桌面、切到别的 App）时立刻放掉解码器。
     *
     * 为什么必须自己停：本机固件不会把后台的播放器判成 cached —— 实测回桌面 40 秒后
     * com.yg.vodtv 仍是 oom cur=1 / cached=false，AMS 不回收，killBackgroundProcesses
     * 也只管 SERVICE_ADJ 以下。只有真正停了播放、进程降成 cached，才能被别人清掉。
     * player.stop() 会直接释放硬解，比留着后台出画面省得多。
     */
    fun onBackground() {
        if (zone == Zone.VOD_PLAY) {
            // 点播记着进度，回前台接着看，所以只暂停不 stop
            saveVodNow()
            live.player.pause()
            Diag.w("life", "后台：暂停点播"); android.util.Log.i("YGLife", "background: pause vod")
        } else if (zone == Zone.PLAY || (!isTv && mode == "live" && !live.vod)) {
            stoppedByBackground = true
            live.stop()
            Diag.w("life", "后台：停直播"); android.util.Log.i("YGLife", "background: stop live")
        }
    }

    /** 回前台接着放（只有被我们主动停掉的那次才恢复，用户自己停的不动） */
    fun onForeground() {
        if (!stoppedByBackground) return
        stoppedByBackground = false
        if ((zone == Zone.PLAY || (!isTv && mode == "live" && zone != Zone.VOD_PLAY)) && !live.vod) {
            live.startCurrent()
            Diag.w("life", "前台：恢复直播"); android.util.Log.i("YGLife", "foreground: resume live")
        }
    }

    private fun enter() {
        auto = false
        if (mode == "live") { zone = Zone.PLAY; barShow = true; osd = true } else zone = Zone.TABS
    }

    /* ==================== 本地虚拟分类：继续观看 ==================== */

    /** 「继续观看」不是源站分类，条目来自本地记录；名字加个前缀避免和源站真有重名 */
    companion object {
        const val CONTINUE = "继续观看"
    }

    /**
     * 有观看记录才在分类条最前面插一格「继续观看」。
     * 分类条本身是 0=推荐 的固定结构，插在最前会让 tab 索引整体后移，
     * 所以只在真有记录时插，并且每次重建都按名字重新定位当前档。
     */
    private fun withLocalCats(base: List<Cat>): List<Cat> {
        val cont = Cat(CONTINUE, emptySet(), emptySet())
        return if (History.vodAll(ctx).isEmpty()) base else listOf(cont) + base
    }

    /** 「继续观看」的海报墙：最近看的在前，副标题是「第 3 集 12:34」 */
    private fun continueItems(): List<Vod> = History.vodAll(ctx).map { it.toVod() }

    private fun loadTab(i: Int) {
        tabJob?.cancel(); g = 0
        Prefs.setTab(ctx, i)
        val cat = cats.getOrNull(i) ?: Cat("推荐", emptySet(), emptySet())
        emptyMsg = ""
        // 本地那一档不发请求：直接铺记录，没有记录就给一句话，别画骨架屏转圈
        if (cat.name == CONTINUE) {
            items = continueItems()
            emptyMsg = if (items.isEmpty()) "还没有观看记录，随便点一部开个头" else ""
            return
        }
        // 这一档在内存里就有：立刻铺上，别让用户先对着骨架等三秒
        val mem = VodRepo.peek(cat)
        items = mem ?: emptyList()
        tabJob = scope.launch {
            if (mem == null) delay(120)   // 连按左右键时只在最后一档真正发请求
            val got = runCatching { VodRepo.list(ctx, cat) }.getOrDefault(emptyList())
            if (got.isNotEmpty()) items = got
            else if (items.isEmpty()) toast("「" + cat.name + "」暂时取不到片子，稍后再试")
        }
    }

    /**
     * 「继续观看」点进去：优先回源站把完整线路捞回来（这样选集、换线、▲▼ 切集都能用），
     * 捞不到就直接用记录里那条直链起播——旧地址哪怕换了域名，也比什么都不放强。
     */
    fun resumeVodHistory(h: History.VHit) = resumeFrom(h)

    private fun resumeFrom(h: History.VHit) {
        toast("继续播放《" + h.name + "》" + (if (h.epName.isNotEmpty()) " " + h.epName else ""), 1800)
        scope.launch {
            val full = runCatching { VodRepo.byName(ctx, h.name) }.getOrNull()
            if (full != null && full.lines.isNotEmpty()) {
                val li = h.li.coerceIn(0, full.lines.size - 1)
                val ei = h.ei.coerceIn(0, (full.lines[li].eps.size - 1).coerceAtLeast(0))
                playEpisode(full, li, ei, if (isTv) Zone.GRID else Zone.BAR, startMs = h.posMs)
            } else {
                Diag.w("vod", "续播回源失败，用记录直链《" + h.name + "》")
                playVodDirect(h)
            }
        }
    }

    /** 兜底：只有一条直链时也要能放，进度照样从记录的位置起 */
    private fun playVodDirect(h: History.VHit) {
        val v = Vod(
            id = h.id, name = h.name, pic = h.pic, url = h.url,
            remark = h.epName, src = h.src,
        )
        playing = v; epLine = 0; epIdx = 0; vodBack = if (isTv) Zone.GRID else Zone.BAR
        playerLocked = false
        zone = Zone.VOD_PLAY; barShow = true
        live.playVod(h.url, listOf(h.url))
        live.setSpeed(playbackSpeed)
        if (h.posMs > 5000) scope.launch { delay(600); live.player.seekTo(h.posMs) }
        startVodTick()
        arm()
        onWindowPolicyChanged?.invoke()
    }

    private var searchSeq = 0

    private fun doSearch(debounceMs: Long = 500L, recordHistory: Boolean = false) {
        searchJob?.cancel()
        val query = q.trim()
        if (query.isEmpty()) { results = emptyList(); searchNote = ""; return }
        searchNote = "搜索中…"
        results = emptyList(); rg = 0
        val token = ++searchSeq
        val ascii = query.all { it in 'a'..'z' || it in 'A'..'Z' }
        searchJob = scope.launch {
            if (debounceMs > 0L) delay(debounceMs)   // 连着输入时只在最后一个字上真正发请求
            if (token != searchSeq) return@launch
            if (recordHistory) {
                History.addSearch(ctx, query)
                searchHistory = History.searchAll(ctx)
            }
            var last = emptyList<Vod>()
            // 边到边显示：每个源一有命中就重画，不用等最慢的那个源
            try {
                VodRepo.search(ctx, query).collect { r ->
                    if (token != searchSeq) return@collect
                    last = r
                    results = r
                    searchNote = "已找到 ${r.size} 条…"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Diag.w("vod", "搜索失败 " + t)
            }
            if (token != searchSeq) return@launch
            rg = 0
            searchNote = if (last.isNotEmpty()) "共 " + last.size + " 条" + (if (ascii) " · 字母已按拼音首字母转换" else "")
                         else "没搜到「$query」" + (if (ascii) "，可以少打几个字母试试" else "")
        }
    }

    /** 从海报墙/搜索结果进详情页：先把列表数据画出来，再补一次真详情（简介常是空的） */
    private fun openDetail(v: Vod, back: Zone) {
        detail = v; detailBack = back
        dLine = 0; dEp = 0; dFocus = false; dLoading = false
        zone = Zone.DETAIL; barShow = true
        Diag.w("vod", "详情《" + v.name + "》线路=" + v.lines.size + " 集=" +
            (v.lines.firstOrNull()?.eps?.size ?: 0) + " 简介=" + v.content.length)
        if (v.content.isNotEmpty() && v.lines.size > 1) { dLoading = false; return }
        dLoading = true
        scope.launch {
            val d = try { runCatching { VodRepo.detail(ctx, v) }.getOrNull() } finally { dLoading = false }
            if (d == null) { Diag.w("vod", "详情拿不到《" + v.name + "》，用列表数据"); return@launch }
            if (detail?.id != v.id) return@launch
            val merged = v.copy(
                lines = d.lines.ifEmpty { v.lines },
                content = d.content.ifEmpty { v.content },
                year = d.year.ifEmpty { v.year },
                area = d.area.ifEmpty { v.area },
                score = d.score.ifEmpty { v.score },
                actor = d.actor.ifEmpty { v.actor },
                director = d.director.ifEmpty { v.director },
                pic = d.pic.ifEmpty { v.pic },
                remark = d.remark.ifEmpty { v.remark },
            )
            detail = merged
            dLine = dLine.coerceIn(0, (merged.lines.size - 1).coerceAtLeast(0))
            dEp = dEp.coerceIn(0, (dEps.size - 1).coerceAtLeast(0))
            Diag.w("vod", "详情补充《" + merged.name + "》线路=" + merged.lines.size + " 集=" +
                (merged.lines.firstOrNull()?.eps?.size ?: 0) + " 简介=" + merged.content.length)
        }
    }

    /** 播某一线路的某一集；备选顺序=同集其它线路 → 其它源的同一集 → 其它源第一集 */
    private fun playEpisode(v: Vod, li: Int, ei: Int, back: Zone, startMs: Long = 0) {
        val line = v.lines.getOrNull(li) ?: return
        val ep = line.eps.getOrNull(ei) ?: return
        playing = v; epLine = li; epIdx = ei; vodBack = back
        playerLocked = false
        Diag.w("vod", "播放《" + v.name + "》" + line.name + " " + ep.name + " " + ep.url +
            (if (startMs > 0) " 从 " + History.mmss(startMs) + " 续播" else ""))
        val cands = ArrayList<String>(8)
        cands.add(ep.url)
        v.lines.forEachIndexed { i, l -> if (i != li) l.eps.getOrNull(ei)?.let { cands.add(it.url) } }
        VodRepo.alternates(v.name).forEach { o ->
            val l = o.lines.firstOrNull()
            cands.add(l?.eps?.getOrNull(ei)?.url ?: l?.eps?.firstOrNull()?.url ?: o.url)
        }
        val alts = cands.filter { it.isNotEmpty() }.distinct()
        zone = Zone.VOD_PLAY; barShow = true
        onWindowPolicyChanged?.invoke()
        // 先探路再起播：电视上有些播放域名直接不通，先黑屏再换源很难看
        scope.launch {
            val u = VodRepo.firstPlayable(alts.take(4)) ?: alts.first()
            if (u != alts.first()) Diag.w("vod", "改用备选线路 " + u)
            live.playVod(u, alts)
            live.setSpeed(playbackSpeed)
            if (startMs > 5000) {
                // 等播放器把时长摸出来再跳，否则 seek 会被当成 0 时长丢掉
                repeat(20) {
                    delay(300)
                    if (live.player.duration > 0) {
                        live.player.seekTo(startMs)
                        Diag.w("vod", "续播跳转 " + History.mmss(startMs))
                        return@repeat
                    }
                }
            }
        }
        startVodTick()
        arm()
    }

    /** 播放页 ▲▼ 切集：同一条线路里走，到头给提示不走位 */
    private fun stepEpisode(d: Int) {
        val v = playing ?: return
        val eps = v.lines.getOrNull(epLine)?.eps ?: return
        if (eps.size <= 1) return
        val t = epIdx + d
        if (t < 0) { toast("已经是第一集"); return }
        if (t > eps.size - 1) { toast("已经是最后一集"); return }
        saveVodNow()
        playEpisode(v, epLine, t, vodBack)
    }

    /* ==================== 点播进度：每 5 秒落一次盘 ==================== */

    /**
     * 播放期间定时存进度。
     * 为什么不挂着 Player.Listener 存：这台电视上硬解卡住时 onPlaybackStateChanged 不一定回调，
     * 定时轮询反而最稳；5 秒一次对 1.5G 剩余空间的机器也毫无压力。
     */
    private fun startVodTick() {
        vodTick?.cancel()
        vodTick = scope.launch {
            while (true) {
                delay(5000)
                if (zone != Zone.VOD_PLAY) return@launch
                saveVodNow()
            }
        }
    }

    /** 把「现在演到哪」写进记录；位置太靠前（<5 秒）不写，避免刚打开就留一条没意义的记录 */
    private fun saveVodNow() {
        val v = playing ?: return
        val p = runCatching { live.player }.getOrNull() ?: return
        val pos = runCatching { p.currentPosition }.getOrDefault(0L)
        val dur = runCatching { p.duration }.getOrDefault(0L)
        if (pos < 5000) return
        val ep = v.lines.getOrNull(epLine)?.eps?.getOrNull(epIdx)
        History.saveVod(
            ctx, History.VHit(
                name = v.name, src = v.src, id = v.id, pic = v.pic,
                url = ep?.url ?: v.url, epName = ep?.name ?: "",
                li = epLine, ei = epIdx,
                posMs = pos, durMs = if (dur > 0) dur else 0L,
                last = System.currentTimeMillis(),
            )
        )
        // 「继续观看」正开着就把列表刷一遍，退出播放页时看到的顺序是对的
        if (cats.getOrNull(tab)?.name == CONTINUE) items = continueItems()
    }

    private fun action(i: Int) {
        when (i) {
            2 -> scope.launch {
                toast("自检中…", 12000)
                val r = runCatching { SelfTest.run(ctx) }.getOrNull()
                Diag.w("tool", "自检 " + (r?.let { "直播" + it.liveCount + "台/" + it.liveOk + " 点播" + it.vodOk + "好" + it.vodBad + "坏" } ?: "失败"))
                toast(
                    if (r == null) "自检失败"
                    else "直播 " + (if (r.liveOk) "正常(${r.liveCount}台)" else "异常") +
                        "  点播 ${r.vodOk}/${r.vodOk + r.vodBad} 个源可用",
                    4500
                )
            }
            3 -> {
                val n = ctx.cacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() } +
                    ctx.codeCacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
                ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                ctx.codeCacheDir.listFiles()?.forEach { it.deleteRecursively() }
                VodRepo.clearCache(ctx)
                Diag.w("tool", "清缓存 " + (n / 1024 / 1024) + "MB")
                toast("已清除缓存 " + (n / 1024 / 1024) + " MB")
                loadTab(tab)   // 清完把当前这档重拉，别让海报墙一直挂在「加载中」
            }
            4 -> scope.launch {
                toast("检查更新中…", 8000)
                val info = runCatching { Update.latest() }.getOrNull()
                if (info == null) { Diag.w("tool", "检测更新失败"); toast("检测更新失败，请检查网络"); return@launch }
                Diag.w("tool", "检测更新 " + info.tag)
                @Suppress("DEPRECATION")
                val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
                val cur = Update.versionOf(pi.versionName)
                if (info.versionCode <= cur) {
                    toast("已是最新版本（${info.tag}）", 3000); return@launch
                }
                if (info.url.isEmpty()) {
                    Diag.w("tool", "release 没有 apk 资产 " + info.tag)
                    toast("发现 ${info.tag}，但这个 release 没挂 APK", 4000); return@launch
                }
                // 有新版就直接下，不再只弹一句提示
                startUpdate(info, pi.versionName ?: "")
            }
        }
    }

    private fun selectTab(i: Int) { tab = i; loadTab(i) }

    /** 进搜索结果页：没结果就提示，别让用户对着空网格按方向键 */
    private fun goResults() {
        if (results.isEmpty()) { toast("还没搜到结果，先输入片名"); return }
        zone = Zone.RESULTS; rg = 0
    }

    /* ==================== 触控 / 语义动作层（双端共享） ==================== */

    /** 切换顶层模式（"live" / "vod"） */
    fun switchMode(m: String) {
        if (m != "live" && m != "vod") return
        if (zone == Zone.VOD_PLAY) closeVodPlayer()
        liveFullscreen = false
        playerLocked = false
        auto = false
        bar = if (m == "vod") 1 else 0
        if (!isTv) {
            detail = null
            dFocus = false
            zone = Zone.BAR
        }
        applyMode(m)
        barShow = true
        onWindowPolicyChanged?.invoke()
    }

    /** 切换点播分类 */
    fun selectCat(index: Int) {
        if (cats.isEmpty()) return
        selectTab(index.coerceIn(0, cats.size - 1))
    }

    /** 强制刷新当前点播分类 */
    fun refreshCurrentTab() {
        val cat = cats.getOrNull(tab) ?: Cat("推荐", emptySet(), emptySet())
        if (cat.name == CONTINUE) {
            items = continueItems()
            emptyMsg = if (items.isEmpty()) "还没有观看记录，随便点一部开个头" else ""
            return
        }
        tabJob?.cancel()
        emptyMsg = ""
        tabJob = scope.launch {
            val got = runCatching { VodRepo.list(ctx, cat, page = 1, fresh = true) }.getOrDefault(emptyList())
            if (got.isNotEmpty()) {
                items = got
                toast("已刷新「${cat.name}」", 1500)
            } else {
                toast("「${cat.name}」刷新失败，稍后再试")
            }
        }
    }

    /** 点播海报卡片点击（在「继续观看」且有历史时直进续播，否则进详情页） */
    fun openVodCard(v: Vod) {
        val h = if (cats.getOrNull(tab)?.name == CONTINUE) History.vodGet(ctx, v.src, v.id) else null
        if (h != null) resumeFrom(h) else openDetail(v)
    }

    /** 打开搜索页 */
    fun openSearch() {
        auto = false
        zone = Zone.SEARCH_PAGE
        kb = 0
        barShow = true
        searchHistory = History.searchAll(ctx)
        onWindowPolicyChanged?.invoke()
    }

    /** 关闭搜索页 */
    fun closeSearch() {
        searchJob?.cancel()
        zone = if (isTv) Zone.SEARCH else Zone.BAR
        barShow = true
        onWindowPolicyChanged?.invoke()
    }

    /** 更新搜索词：TV 限 12 字，手机放宽至 32 字（支持中文与拼音首字母，300ms 防抖并记历史） */
    fun updateQuery(text: String, immediate: Boolean = false) {
        val limit = if (isTv) 12 else 32
        val next = text.take(limit)
        if (q == next && !immediate) return
        q = next
        if (next.trim().isEmpty()) {
            searchJob?.cancel()
            results = emptyList()
            searchNote = ""
            rg = 0
            return
        }
        val debounce = when {
            immediate -> 0L
            isTv -> 500L
            else -> 300L
        }
        doSearch(debounceMs = debounce, recordHistory = !isTv)
    }

    /** 提交当前搜索词（软键盘搜索键） */
    fun submitSearch() {
        val trimmed = q.trim()
        if (trimmed.isEmpty()) {
            toast("请输入片名或拼音首字母")
            return
        }
        History.addSearch(ctx, trimmed)
        searchHistory = History.searchAll(ctx)
        doSearch(debounceMs = 0L, recordHistory = false)
    }

    /** 清空搜索输入与结果 */
    fun clearQuery() {
        searchJob?.cancel()
        q = ""
        results = emptyList()
        searchNote = ""
        rg = 0
    }

    /** 点击搜索历史条目立即搜索 */
    fun pickSearchHistory(text: String) {
        val trimmed = text.trim().take(32)
        if (trimmed.isEmpty()) return
        q = trimmed
        History.addSearch(ctx, trimmed)
        searchHistory = History.searchAll(ctx)
        doSearch(debounceMs = 0L, recordHistory = false)
    }

    /** 清空全部搜索历史 */
    fun clearSearchHistory() {
        History.clearSearch(ctx)
        searchHistory = emptyList()
    }

    /** 打开影片详情页 */
    fun openDetail(v: Vod) {
        val back = when (zone) {
            Zone.SEARCH_PAGE, Zone.RESULTS -> if (isTv) Zone.RESULTS else Zone.SEARCH_PAGE
            else -> if (isTv) Zone.GRID else Zone.BAR
        }
        openDetail(v, back)
        onWindowPolicyChanged?.invoke()
    }

    /** 关闭详情页 */
    fun closeDetail() {
        detail = null
        dFocus = false
        zone = detailBack
        barShow = true
        onWindowPolicyChanged?.invoke()
    }

    /** 切换详情页线路 */
    fun selectDetailLine(idx: Int) {
        val lines = detail?.lines ?: return
        if (lines.isEmpty()) return
        dLine = idx.coerceIn(0, lines.size - 1)
        dEp = dEp.coerceIn(0, (dEps.size - 1).coerceAtLeast(0))
        dFocus = false
    }

    /** 从详情页播放指定集数（若当前线路与集数命中历史进度则自动续播） */
    fun playDetailEpisode(epIdx: Int) {
        val d = detail ?: return
        val eps = dEps
        if (eps.isEmpty()) return
        val target = epIdx.coerceIn(0, eps.size - 1)
        dEp = target
        val hit = History.vodGet(ctx, d.src, d.id)
        val startMs = if (hit != null && hit.li == dLine && hit.ei == target) hit.posMs else 0L
        playEpisode(d, dLine, target, Zone.DETAIL, startMs = startMs)
    }

    /** 详情页主按钮：有历史则续播，无历史则从当前选中集起播 */
    fun playDetailResume() {
        val d = detail ?: return
        val hit = History.vodGet(ctx, d.src, d.id)
        if (hit != null && d.lines.isNotEmpty()) {
            val li = hit.li.coerceIn(0, d.lines.size - 1)
            val ei = hit.ei.coerceIn(0, (d.lines[li].eps.size - 1).coerceAtLeast(0))
            dLine = li
            dEp = ei
            playEpisode(d, li, ei, Zone.DETAIL, startMs = hit.posMs)
        } else if (d.lines.isNotEmpty() && dEps.isNotEmpty()) {
            playEpisode(d, dLine, dEp.coerceIn(0, dEps.size - 1), Zone.DETAIL)
        } else if (hit != null) {
            resumeFrom(hit)
        } else if (d.url.isNotEmpty()) {
            playing = d; epLine = 0; epIdx = 0; vodBack = Zone.DETAIL
            playerLocked = false
            zone = Zone.VOD_PLAY; barShow = true
            live.playVod(d.url, listOf(d.url))
            live.setSpeed(playbackSpeed)
            startVodTick()
            arm()
            onWindowPolicyChanged?.invoke()
        }
    }

    /** 退出点播播放页 */
    fun closeVodPlayer() {
        saveVodNow()
        vodTick?.cancel()
        live.player.stop()
        live.vod = false
        playerLocked = false
        zone = vodBack
        barShow = true
        onWindowPolicyChanged?.invoke()
    }

    /** 播放/暂停切换 */
    fun togglePlayPause() {
        val p = live.player
        p.playWhenReady = !p.playWhenReady
        barShow = true
        arm()
    }

    /** 跳转到指定毫秒位置 */
    fun seekTo(ms: Long) {
        val p = live.player
        val dur = p.duration
        val target = if (dur > 0) ms.coerceIn(0L, dur) else ms.coerceAtLeast(0L)
        p.seekTo(target)
        barShow = true
        arm()
    }

    /** 相对当前位置快进/快退 */
    fun seekBy(deltaMs: Long) {
        seekTo(live.player.currentPosition + deltaMs)
    }

    /** 播放中切换点播线路（保留当前观看位置） */
    fun switchVodLine(lineIdx: Int) {
        val v = playing ?: return
        if (lineIdx !in v.lines.indices || lineIdx == epLine) return
        val pos = runCatching { live.player.currentPosition }.getOrDefault(0L)
        val targetEp = epIdx.coerceIn(0, (v.lines[lineIdx].eps.size - 1).coerceAtLeast(0))
        saveVodNow()
        dLine = lineIdx
        dEp = targetEp
        playEpisode(v, lineIdx, targetEp, vodBack, startMs = pos)
        toast("已切到 ${v.lineLabel(lineIdx)}")
    }

    /** 播放中切换到指定集数 */
    fun switchEpisode(epIdx: Int) {
        val v = playing ?: return
        val eps = v.lines.getOrNull(epLine)?.eps ?: return
        if (epIdx !in eps.indices) return
        saveVodNow()
        dEp = epIdx
        playEpisode(v, epLine, epIdx, vodBack)
    }

    fun prevEpisode() { stepEpisode(-1) }

    fun nextEpisode() { stepEpisode(1) }

    /** 设置点播倍速（持久化并仅作用于点播，不污染直播） */
    fun setSpeed(speed: Float) {
        val s = speed.coerceIn(0.5f, 2.0f)
        playbackSpeed = s
        Prefs.setPlaybackSpeed(ctx, s)
        if (live.vod || zone == Zone.VOD_PLAY) live.setSpeed(s)
        val label = if (s == s.toInt().toFloat()) "${s.toInt()}.0x" else "${s}x"
        toast("倍速：$label", 1600)
    }

    fun togglePlayerLock() { setPlayerLocked(!playerLocked) }

    fun setPlayerLocked(locked: Boolean) {
        if (playerLocked == locked) return
        playerLocked = locked
        if (locked) {
            barShow = false
            osd = false
        } else {
            barShow = true
            arm()
        }
        onWindowPolicyChanged?.invoke()
    }

    /** 选中直播频道（可选同时进入全屏） */
    fun selectLiveChannel(globalIdx: Int, enterFullscreen: Boolean = false) {
        if (live.channels.isEmpty()) return
        live.vod = false
        live.switchTo(globalIdx, immediate = true)
        osd = true
        if (enterFullscreen) setLiveFullscreen(true)
    }

    /** 手机端直播全屏切换 */
    fun setLiveFullscreen(full: Boolean) {
        if (isTv) return
        if (liveFullscreen == full) return
        liveFullscreen = full
        if (!full) playerLocked = false
        if (full) {
            zone = Zone.PLAY
            barShow = true
            osd = true
            arm()
        } else {
            if (zone == Zone.PLAY || zone == Zone.PANEL) zone = Zone.BAR
            barShow = true
            idle?.cancel()
        }
        onWindowPolicyChanged?.invoke()
    }

    /** 手动切换当前直播频道的下一条线路 */
    fun nextLiveSource() {
        toast(live.nextSourceManual(), 2200)
    }

    /** 重试当前直播频道 */
    fun retryLive() {
        live.startCurrent()
        toast("正在重试连接…", 1800)
    }

    /** 切换界面模式偏好（自动 / 手机 / TV）并立即应用 */
    fun setUiModePref(pref: UiModePref) {
        Prefs.setUiMode(ctx, pref.key)
        forcedTv = false
        profile = DeviceDetector.detect(ctx, forcedTv = false)
        live.applyDeviceProfile(isTv)
        auto = false
        if (isTv) {
            liveFullscreen = false
            playerLocked = false
            phoneToolsOpen = false
        } else if (zone == Zone.PANEL) {
            zone = Zone.BAR
        }
        onWindowPolicyChanged?.invoke()
        toast("界面模式：${pref.label}（当前${if (isTv) "TV" else "手机"}）", 2200)
    }

    /** 切换手机端外网直播公共源优先偏好 */
    fun setLivePreferPublicPref(prefer: Boolean) {
        livePreferPublic = prefer
        Prefs.setLivePreferPublic(ctx, prefer)
        live.refreshOrder(prefer)
        toast(if (prefer) "已开启外网公共源优先" else "已关闭外网公共源优先", 2000)
    }

    fun openTools() { phoneToolsOpen = true }

    fun closeTools() { phoneToolsOpen = false }

    fun runSelfTest() { action(2) }

    fun clearCacheAndNotify() { action(3) }

    fun checkUpdate() { action(4) }

    /** 计算当前应用缓存占用（MB），供工具抽屉展示 */
    fun cacheSizeMb(): Long = runCatching {
        val bytes = ctx.cacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() } +
            ctx.codeCacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        bytes / 1024L / 1024L
    }.getOrDefault(0L)

    /** 手机端系统返回键统一分层收起入口 */
    fun backPhone(): Boolean {
        if (upd != null) {
            dismissUpdate()
            return true
        }
        if (phoneToolsOpen) {
            phoneToolsOpen = false
            return true
        }
        if (playerLocked && (zone == Zone.VOD_PLAY || liveFullscreen)) {
            toast("已锁定，请先点击解锁", 1800)
            return true
        }
        if (zone == Zone.VOD_PLAY) {
            closeVodPlayer()
            return true
        }
        if (liveFullscreen) {
            setLiveFullscreen(false)
            return true
        }
        if (zone == Zone.DETAIL) {
            closeDetail()
            return true
        }
        if (zone == Zone.SEARCH_PAGE || zone == Zone.RESULTS) {
            closeSearch()
            return true
        }
        if (exitPending) {
            Diag.w("key", "手机返回 退出")
            onExit()
        } else {
            exitPending = true
            Diag.w("key", "手机返回 再按一次退出")
            toast("再按一次返回退出")
        }
        return true
    }

    fun onKey(k: Rk) {
        // 更新浮层是模态的：下载/安装期间所有按键都归它，别让遥控器乱跑到后面的片库里
        if (upd != null) { updKey(k); return }
        if (k != Rk.B) exitPending = false
        val from = zone
        when (zone) {
            Zone.BAR -> when (k) {
                Rk.L, Rk.R -> {
                    bar = (bar + if (k == Rk.L) -1 else 1).coerceIn(0, 4)
                    if (bar < 2) { applyMode(if (bar == 0) "live" else "vod"); auto = bar == 0 }
                }
                Rk.OK -> if (bar > 1) action(bar) else enter()
                Rk.D -> enter()
                Rk.B -> if (bar > 1) bar = if (mode == "live") 0 else 1
                        else if (exitPending) { Diag.w("key", "返回 退出"); onExit() } else { exitPending = true; Diag.w("key", "返回 再按一次退出"); toast("再按一次返回键退出") }
                else -> {}
            }
            Zone.PLAY -> when (k) {
                Rk.U -> { live.switchTo(live.cur - 1); osd = true }
                Rk.D -> { live.switchTo(live.cur + 1); osd = true }
                Rk.M -> { cycleScale(); osd = true }
                Rk.L, Rk.R -> { zone = Zone.BAR; bar = if (k == Rk.R) 1 else 0; auto = false; barShow = true; if (k == Rk.R) applyMode("vod") }
                Rk.OK -> { val p = live.locate(); pc = p.first; pi = p.second; col = 1; zone = Zone.PANEL }
                Rk.B -> { zone = Zone.BAR; bar = 0; auto = false }
            }
            Zone.PANEL -> when (k) {
                Rk.U, Rk.D -> {
                    val d = if (k == Rk.U) -1 else 1
                    if (col == 0) { pc = (pc + d).coerceIn(0, (live.groups.size - 1).coerceAtLeast(0)); pi = 0 }
                    else pi = (pi + d).coerceIn(0, (live.sizeOf(pc) - 1).coerceAtLeast(0))
                }
                Rk.L -> col = 0
                Rk.R -> col = 1
                Rk.OK -> if (col == 0) col = 1 else { live.switchTo(live.globalIndex(pc, pi), immediate = true); zone = Zone.PLAY; osd = true; barShow = false }
                Rk.B -> { zone = Zone.PLAY; barShow = false }
                else -> {}
            }
            Zone.TABS -> when (k) {
                Rk.L -> if (tab > 0) selectTab(tab - 1) else zone = Zone.SEARCH   // 搜索框在分类条左边：到头往左进搜索
                Rk.R -> if (tab < cats.size - 1) selectTab(tab + 1)
                Rk.D -> if (items.isNotEmpty()) { zone = Zone.GRID; g = minOf(tab, items.size - 1) }
                Rk.U -> { zone = Zone.BAR; bar = 1 }
                Rk.OK, Rk.B -> zone = Zone.SEARCH
                else -> {}
            }
            Zone.SEARCH -> when (k) {
                Rk.R -> zone = Zone.TABS   // 搜索在左，往右回到当前分类
                Rk.D -> if (items.isNotEmpty()) { zone = Zone.GRID; g = minOf(COLS - 1, items.size - 1) }
                Rk.U, Rk.B -> { zone = Zone.BAR; bar = 1 }
                Rk.OK -> { zone = Zone.SEARCH_PAGE; kb = 0 }
                else -> {}
            }
            Zone.GRID -> {
                val n = items.size
                when (k) {
                    Rk.L -> if (g % COLS > 0) g--
                    Rk.R -> if (g % COLS < COLS - 1 && g < n - 1) g++
                    Rk.D -> if (g + COLS < n) g += COLS
                    Rk.U -> if (g >= COLS) g -= COLS else zone = Zone.TABS
                    // 「继续观看」里点片直接接着放；其余档还是先进详情页挑集
                    Rk.OK -> items.getOrNull(g)?.let { v ->
                        val h = if (cats.getOrNull(tab)?.name == CONTINUE) History.vodGet(ctx, v.src, v.id) else null
                        if (h != null) resumeFrom(h) else openDetail(v, Zone.GRID)
                    }
                    Rk.B -> zone = Zone.SEARCH
                    else -> {}
                }
            }
            Zone.SEARCH_PAGE -> {
                val n = KB.size
                when (k) {
                    Rk.L -> if (kb % KbCols > 0) kb--
                    Rk.R -> if (kb % KbCols < KbCols - 1 && kb < n - 1) kb++ else goResults()
                    Rk.U -> if (kb >= KbCols) kb -= KbCols
                    Rk.D -> if (kb + KbCols < n) kb += KbCols else goResults()
                    Rk.OK -> {
                        val x = KB[kb]
                        if (x == "结果") {
                            if (results.isEmpty()) toast("先输入片名，拼音首字母也行（如 qyn）") else goResults()
                        } else {
                            when (x) {
                                "删" -> q = q.dropLast(1)
                                "清" -> q = ""
                                else -> if (q.length < 12) q += x
                            }
                            doSearch()
                        }
                    }
                    Rk.B -> zone = Zone.SEARCH
                    else -> {}
                }
            }
            Zone.RESULTS -> {
                val n = results.size
                when (k) {
                    Rk.L -> if (rg % ResCols > 0) rg-- else zone = Zone.SEARCH_PAGE
                    Rk.R -> if (rg % ResCols < ResCols - 1 && rg < n - 1) rg++
                    Rk.U -> if (rg >= ResCols) rg -= ResCols
                    Rk.D -> if (rg + ResCols < n) rg += ResCols
                    Rk.OK -> results.getOrNull(rg)?.let { openDetail(it, Zone.RESULTS) }
                    Rk.B -> zone = Zone.SEARCH_PAGE
                    else -> {}
                }
            }
            Zone.DETAIL -> {
                val d = detail
                val eps = dEps
                val cols = dcolsOf(eps.size)
                val lineCount = minOf(d?.lines?.size ?: 0, MaxLines)
                when (k) {
                    Rk.B -> { detail = null; dFocus = false; zone = detailBack }
                    Rk.L -> when {
                        dFocus -> if (dLine > 0) {
                            dLine--
                            dEp = dEp.coerceIn(0, (dEps.size - 1).coerceAtLeast(0))
                        }
                        dEp % cols > 0 -> dEp--
                    }
                    Rk.R -> when {
                        dFocus -> if (dLine < lineCount - 1) {
                            dLine++
                            dEp = dEp.coerceIn(0, (dEps.size - 1).coerceAtLeast(0))
                        }
                        dEp % cols < cols - 1 && dEp < eps.size - 1 -> dEp++
                    }
                    Rk.U -> when {
                        dFocus -> {}
                        dEp >= cols -> dEp -= cols
                        lineCount > 1 -> dFocus = true
                    }
                    Rk.D -> when {
                        dFocus -> dFocus = false
                        dEp + cols < eps.size -> dEp += cols
                    }
                    Rk.OK -> if (dFocus) dFocus = false
                            else if (d != null && eps.isNotEmpty()) playEpisode(d, dLine, dEp, Zone.DETAIL)
                    else -> {}
                }
            }
            Zone.VOD_PLAY -> {
                val p = live.player
                when (k) {
                    Rk.B -> {
                        saveVodNow(); vodTick?.cancel()
                        p.stop(); live.vod = false; playerLocked = false; zone = vodBack
                        onWindowPolicyChanged?.invoke()
                    }
                    Rk.OK -> p.playWhenReady = !p.playWhenReady
                    Rk.M -> cycleScale()
                    Rk.L -> p.seekTo((p.currentPosition - 10_000).coerceAtLeast(0))
                    Rk.R -> p.seekTo(p.currentPosition + 10_000)
                    Rk.U -> stepEpisode(-1)
                    Rk.D -> stepEpisode(1)
                }
                if (k != Rk.B) barShow = true
            }
        }
        if (zone != Zone.PLAY && zone != Zone.VOD_PLAY && zone != Zone.PANEL) barShow = true
        arm()
        if (zone != from) Diag.w("key", k.name + " " + from.name + " → " + zone.name + (if (barShow) " [界面显示]" else " [界面收起]"))
    }
}
