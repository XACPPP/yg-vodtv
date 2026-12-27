package com.yg.vodtv

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type

class MainActivity : ComponentActivity() {
    private var state: UiState? = null
    private var autoRetriedUpdateTag: String? = null

    /**
     * 遥控器「直播键 / 影视键」经壳 APK（com.jamdeo.tv.vod）转进来时带 mode=live|vod。
     * singleTask 的二次拉起走 onNewIntent，不进 onCreate，所以两条路都要接。
     * 冷启动时 setContent 还没建好 UiState，先存在这里，等界面起来后由 LaunchedEffect 消费。
     */
    @Volatile
    private var pendingRoute: String? = null

    private fun readRoute(intent: android.content.Intent?) {
        // 路由扫频会每 300ms 把本界面顶回前台一次，那些只是"回前台"，不能重放切换动作。
        if (intent?.action == "com.jamdeo.tv.vod.ASSERT") return
        val m = intent?.getStringExtra("mode") ?: return
        if (m != "live" && m != "vod") return
        intent.removeExtra("mode")   // 别让配置变更重建时又切一次
        val s = state
        if (s != null) {
            s.applyRoute(m)
        } else {
            pendingRoute = m        // 界面还没建好，等 LaunchedEffect 消费
        }
    }

    /** 统一同步屏幕方向、常亮与系统栏沉浸策略 */
    private fun syncWindowPolicy() {
        val s = state ?: return
        val fullscreen = s.isTv || s.zone == Zone.VOD_PLAY || s.liveFullscreen
        val keepScreenOn = s.isTv || s.zone == Zone.VOD_PLAY || s.liveFullscreen ||
            (s.mode == "live" && s.zone != Zone.SEARCH_PAGE && s.zone != Zone.DETAIL)
        WindowPolicy.apply(this, s.isTv, fullscreen, s.playerLocked, keepScreenOn)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Diag.w("key", "onNewIntent mode=" + intent.getStringExtra("mode"))
        readRoute(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Diag.attach(applicationContext)
        // Media3 的 HttpDataSource 走 HttpsURLConnection，进程级也放行老信任库，否则播放域名连不上
        runCatching {
            javax.net.ssl.HttpsURLConnection.setDefaultSSLSocketFactory(Net.sslFactory)
            javax.net.ssl.HttpsURLConnection.setDefaultHostnameVerifier { _, _ -> true }
        }
        // 海报走同一个宽松 TLS 的 OkHttp（Coil 2 默认就是 OkHttp）
        runCatching {
            coil.Coil.setImageLoader(
                coil.ImageLoader.Builder(this)
                    .okHttpClient { Net.ok }
                    // 海报盘缓存 60MB + 分类列表盘 40MB（VodRepo.LIST_BUDGET）= 总计 ≤100MB
                    .diskCache {
                        coil.disk.DiskCache.Builder()
                            .directory(java.io.File(cacheDir, "coil"))
                            .maxSizeBytes(60L * 1024 * 1024)
                            .build()
                    }
                    .build()
            )
        }
        Diag.w("app", "启动 v" + (packageManager.getPackageInfo(packageName, 0).versionName ?: "?"))
        readRoute(intent)                        // 冷启动带的 mode 先存进 pendingRoute
        setContent {
            val scope = rememberCoroutineScope()
            val s = remember {
                UiState(applicationContext, scope) { finish() }.also {
                    state = it
                    it.onWindowPolicyChanged = { syncWindowPolicy() }
                }
            }
            val fr = remember { FocusRequester() }
            BackHandler {
                if (s.isTv) s.onKey(Rk.B) else s.backPhone()
            }
            LaunchedEffect(Unit) {
                if (s.isTv) fr.requestFocus()
                // 冷启动带的 mode：等 UiState 建好再切，否则直播控制器还没 load 完
                pendingRoute?.let { m -> pendingRoute = null; s.applyRoute(m) }
                syncWindowPolicy()
            }
            LaunchedEffect(s.isTv, s.zone, s.liveFullscreen, s.playerLocked, s.mode) {
                syncWindowPolicy()
            }
            val rootMod = Modifier
                .fillMaxSize()
                .then(if (s.isTv) Modifier.focusRequester(fr).focusable() else Modifier)
                .onPreviewKeyEvent { e ->
                    if (!s.isTv) return@onPreviewKeyEvent false
                    val k = when (e.key) {
                        Key.DirectionLeft -> Rk.L
                        Key.DirectionRight -> Rk.R
                        Key.DirectionUp, Key.ChannelUp -> Rk.U
                        Key.DirectionDown, Key.ChannelDown -> Rk.D
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> Rk.OK
                        Key.Escape, Key.Backspace -> Rk.B
                        // 遥控器「菜单」键循环画面比例（自动/适应/铺满），与旧 Java 版一致
                        Key.Menu -> Rk.M
                        else -> null
                    }
                    if (k == null) false else { if (e.type == KeyEventType.KeyDown) s.onKey(k); true }
                }
            Box(rootMod) { App(s) }
        }
    }

    override fun onPause() {
        // 本机固件的 tile 栈会让「回桌面」后的 activity 停在 visible=true、迟迟不进 onStop，
        // 所以 TV 停播留在 onPause：它是海信 API 22 唯一稳定会被调到的生命周期回调。
        android.util.Log.i("YGLife", "onPause")
        if (state?.isTv == true) state?.onBackground()
        super.onPause()
    }

    override fun onStop() {
        android.util.Log.i("YGLife", "onStop")
        if (state?.isTv == false) state?.onBackground()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        // TV 侧只有 onResume 会回来（没有 onStart），恢复挂这儿；两端回前台都重新对齐系统栏策略。
        android.util.Log.i("YGLife", "onResume")
        val s = state
        if (s?.isTv == true) s.onForeground()
        if (s != null && !s.isTv && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val u = s.upd
            if (u != null && u.phase == UpdPhase.ERROR &&
                u.err.contains("安装未知应用") &&
                autoRetriedUpdateTag != u.tag &&
                packageManager.canRequestPackageInstalls()
            ) {
                val f = Upd.apkFile(this, u.tag)
                if (f.exists() && f.length() > 1024L * 1024L) {
                    autoRetriedUpdateTag = u.tag
                    s.retryUpdate()
                }
            }
        }
        syncWindowPolicy()
    }

    override fun onStart() {
        android.util.Log.i("YGLife", "onStart")
        super.onStart()
        if (state?.isTv == false) state?.onForeground()
    }

    override fun onDestroy() { android.util.Log.i("YGLife", "onDestroy"); state?.live?.release(); super.onDestroy() }
}
