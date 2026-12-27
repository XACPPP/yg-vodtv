package com.yg.vodtv

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** 界面形态偏好：自动识别 / 强制手机触控 / 强制 TV 遥控器 */
enum class UiModePref(val key: String, val label: String) {
    AUTO("auto", "自动"),
    PHONE("phone", "手机"),
    TV("tv", "TV");

    companion object {
        fun fromKey(key: String?): UiModePref = values().firstOrNull { it.key == key } ?: AUTO
    }
}

/** 当前生效的设备形态快照 */
data class DeviceProfile(
    val isTv: Boolean,
    val pref: UiModePref,
    val forcedByRoute: Boolean = false,
)

/** 轻量零依赖的设备形态与宽屏检测（兼容 minSdk = 21） */
object DeviceDetector {
    fun isHardwareTv(ctx: Context): Boolean {
        val uiMode = (ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        if (uiMode == Configuration.UI_MODE_TYPE_TELEVISION) return true
        val pm = ctx.packageManager
        if (pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return true
        if (!pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)) return true
        return false
    }

    fun isTabletWidth(ctx: Context): Boolean =
        ctx.resources.configuration.smallestScreenWidthDp >= 600

    fun detect(ctx: Context, forcedTv: Boolean = false): DeviceProfile {
        val pref = UiModePref.fromKey(Prefs.uiMode(ctx))
        if (forcedTv) return DeviceProfile(isTv = true, pref = pref, forcedByRoute = true)
        val tv = when (pref) {
            UiModePref.TV -> true
            UiModePref.PHONE -> false
            UiModePref.AUTO -> isHardwareTv(ctx)
        }
        return DeviceProfile(isTv = tv, pref = pref, forcedByRoute = false)
    }
}

/** 屏幕方向、常亮与系统栏策略封装（TV / Phone 全屏播放 / Phone 浏览三态隔离） */
object WindowPolicy {
    fun apply(
        activity: Activity,
        isTv: Boolean,
        fullscreenPlayer: Boolean,
        playerLocked: Boolean,
        keepScreenOn: Boolean = fullscreenPlayer,
    ) {
        val window = activity.window ?: return
        runCatching {
            val targetOrientation = when {
                isTv -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                fullscreenPlayer -> if (playerLocked) {
                    ActivityInfo.SCREEN_ORIENTATION_LOCKED
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                DeviceDetector.isTabletWidth(activity) -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            if (activity.requestedOrientation != targetOrientation) {
                activity.requestedOrientation = targetOrientation
            }
        }

        runCatching {
            val shouldKeepOn = isTv || fullscreenPlayer || keepScreenOn
            if (shouldKeepOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        runCatching {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            if (isTv || fullscreenPlayer) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
            }
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = window.attributes
                val mode = if (!isTv && fullscreenPlayer) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                }
                if (lp.layoutInDisplayCutoutMode != mode) {
                    lp.layoutInDisplayCutoutMode = mode
                    window.attributes = lp
                }
            }
        }
    }
}
