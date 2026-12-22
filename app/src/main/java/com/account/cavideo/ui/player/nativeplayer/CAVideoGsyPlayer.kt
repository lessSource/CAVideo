package com.account.cavideo.ui.player.nativeplayer

import com.account.cavideo.ui.player.logic.PlayerPlaybackLogic

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.account.cavideo.R
import com.shuyu.gsyvideoplayer.cache.CacheFactory
import com.shuyu.gsyvideoplayer.player.PlayerFactory
import com.shuyu.gsyvideoplayer.utils.GSYVideoType
import com.shuyu.gsyvideoplayer.video.StandardGSYVideoPlayer
import tv.danmaku.ijk.media.exo2.Exo2PlayerManager
import tv.danmaku.ijk.media.exo2.ExoPlayerCacheManager
import java.util.Locale

/**
 * 全局初始化 GSYVideoPlayer 为 ExoPlayer (Media3) 内核。
 */
object GsyPlayerBootstrap {
    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            PlayerFactory.setPlayManager(Exo2PlayerManager::class.java)
            CacheFactory.setCacheManager(ExoPlayerCacheManager::class.java)
            GSYVideoType.setShowType(GSYVideoType.SCREEN_TYPE_DEFAULT)
            initialized = true
        }
    }
}

/**
 * CAVideo 定制现代风格 GSYVideoPlayer：
 * - 统一使用 CAVideo 深空暗色表面（#0B0E14 / #131822）与 Indigo 主色调（#6366F1）
 * - 支持 GSY 全套手势：左右滑快进快退、左侧上下滑亮度、右侧上下滑音量、双击播放/暂停、横屏锁屏防误触
 * - 与 Compose 全屏状态、横屏刘海安全区、倍速、下一集、悬浮小窗及返回逻辑无缝衔接
 */
class CAVideoGsyPlayer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : StandardGSYVideoPlayer(context, attrs) {

    private var episodeBadgeView: TextView? = null
    private var speedBtnView: TextView? = null
    private var miniBtnView: ImageView? = null
    private var bottomPlayBtnView: ImageView? = null
    private var nextBtnView: ImageView? = null

    private var isLandscapeUi: Boolean = false
    private var currentSpeedValue: Float = 1.0f
    private var currentSourceUrl: String = ""
    private var currentUserAgent: String = ""
    private var currentReferer: String = ""

    private var insetTopPx: Int = 0
    private var insetLeftPx: Int = 0
    private var insetRightPx: Int = 0
    private var insetBottomPx: Int = 0

    var onBackClick: (() -> Unit)? = null
    var onMiniWindowClick: (() -> Unit)? = null
    var onNextEpisodeClick: (() -> Unit)? = null
    var onSpeedChange: ((Float) -> Unit)? = null
    var onToggleFullscreenClick: (() -> Unit)? = null

    override fun getLayoutId(): Int = R.layout.layout_cavideo_gsy_player

    override fun getVolumeLayoutId(): Int = R.layout.layout_cavideo_gsy_volume_dialog

    override fun getBrightnessLayoutId(): Int = R.layout.layout_cavideo_gsy_brightness_dialog

    override fun getProgressDialogLayoutId(): Int = R.layout.layout_cavideo_gsy_progress_dialog

    override fun getEnlargeImageRes(): Int = R.drawable.ic_gsy_fullscreen_enter

    override fun getShrinkImageRes(): Int = R.drawable.ic_gsy_fullscreen_exit

    override fun init(context: Context) {
        GsyPlayerBootstrap.ensureInitialized()
        super.init(context)

        keepScreenOn = true
        mDismissControlTime = 3500
        isNeedLockFull = true
        isShowFullAnimation = false
        isRotateViewAuto = false
        isAutoFullWithSize = false
        isLockLand = false
        isNeedShowWifiTip = false
        setIsTouchWiget(true)
        setIsTouchWigetFull(true)

        episodeBadgeView = findViewById(R.id.cavideo_episode_badge)
        speedBtnView = findViewById(R.id.cavideo_speed_btn)
        miniBtnView = findViewById(R.id.cavideo_mini_btn)
        bottomPlayBtnView = findViewById(R.id.cavideo_bottom_play)
        nextBtnView = findViewById(R.id.cavideo_next_btn)

        mBackButton?.visibility = View.VISIBLE
        mBackButton?.setOnClickListener { onBackClick?.invoke() }
        mFullscreenButton?.setOnClickListener { onToggleFullscreenClick?.invoke() }
        miniBtnView?.setOnClickListener { onMiniWindowClick?.invoke() }
        nextBtnView?.setOnClickListener { onNextEpisodeClick?.invoke() }
        bottomPlayBtnView?.setOnClickListener { clickStartIcon() }
        speedBtnView?.setOnClickListener {
            val nextSpeed = PlayerPlaybackLogic.cyclePlaybackSpeed(currentSpeedValue)
            applySpeed(nextSpeed)
            onSpeedChange?.invoke(nextSpeed)
        }

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val barsAndCutout = insets.getInsets(
                WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.statusBars(),
            )
            insetTopPx = barsAndCutout.top
            insetLeftPx = barsAndCutout.left
            insetRightPx = barsAndCutout.right
            insetBottomPx = barsAndCutout.bottom
            applySafeInsets()
            insets
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ViewCompat.requestApplyInsets(this)
    }

    fun setLandscapeUi(landscape: Boolean) {
        if (isLandscapeUi == landscape) {
            applySafeInsets()
            return
        }
        isLandscapeUi = landscape
        mIfCurrentIsFullscreen = landscape
        if (!landscape && mLockCurScreen) {
            mLockCurScreen = false
            mLockScreen?.setImageResource(R.drawable.ic_gsy_unlock)
        }
        mFullscreenButton?.setImageResource(
            if (landscape) R.drawable.ic_gsy_fullscreen_exit else R.drawable.ic_gsy_fullscreen_enter,
        )
        mLockScreen?.visibility = if (landscape && mTopContainer?.visibility == View.VISIBLE) {
            View.VISIBLE
        } else {
            View.GONE
        }
        applySafeInsets()
    }

    fun unlockIfLocked(): Boolean {
        if (!mLockCurScreen) return false
        mLockCurScreen = false
        mLockScreen?.setImageResource(R.drawable.ic_gsy_unlock)
        onClickUiToggle(null)
        return true
    }

    fun bindEpisodeMeta(title: String, episodeName: String, canNext: Boolean) {
        mTitleTextView?.text = title.ifBlank { "正在播放" }
        val cleanEp = episodeName.trim()
        if (cleanEp.isNotEmpty() && cleanEp != "正片") {
            episodeBadgeView?.text = cleanEp
            episodeBadgeView?.visibility = View.VISIBLE
        } else {
            episodeBadgeView?.visibility = View.GONE
        }
        nextBtnView?.visibility = if (canNext) View.VISIBLE else View.GONE
    }

    fun applySpeed(speed: Float) {
        currentSpeedValue = speed
        val label = if (speed % 1f == 0f) {
            String.format(Locale.US, "%.1fx", speed)
        } else {
            speed.toString() + "x"
        }
        speedBtnView?.text = label
        if (mCurrentState == CURRENT_STATE_PLAYING || mCurrentState == CURRENT_STATE_PAUSE) {
            runCatching { setSpeed(speed, true) }
        }
    }

    fun loadSource(
        url: String,
        title: String,
        userAgent: String,
        referer: String = "",
        resumePositionMs: Long = 0L,
        speed: Float = 1.0f,
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val cleanUa = userAgent.trim()
        val cleanRef = referer.trim()
        if (cleanUrl == currentSourceUrl && cleanUa == currentUserAgent && cleanRef == currentReferer) {
            applySpeed(speed)
            return
        }
        currentSourceUrl = cleanUrl
        currentUserAgent = cleanUa
        currentReferer = cleanRef

        val headers = LinkedHashMap<String, String>()
        if (cleanUa.isNotEmpty()) {
            headers["User-Agent"] = cleanUa
        }
        if (cleanRef.startsWith("http://") || cleanRef.startsWith("https://")) {
            headers["Referer"] = cleanRef
        }

        seekOnStart = resumePositionMs.coerceAtLeast(0L)
        currentSpeedValue = speed
        setUp(cleanUrl, false, null, headers, title)
        applySpeed(speed)
        startPlayLogic()
    }

    override fun onPrepared() {
        super.onPrepared()
        if (kotlin.math.abs(currentSpeedValue - 1.0f) > 0.01f) {
            runCatching { setSpeed(currentSpeedValue, true) }
        }
    }

    override fun updateStartImage() {
        val isPlaying = mCurrentState == CURRENT_STATE_PLAYING
        val isError = mCurrentState == CURRENT_STATE_ERROR
        val isComplete = mCurrentState == CURRENT_STATE_AUTO_COMPLETE
        val centerRes = when {
            isPlaying -> R.drawable.ic_gsy_pause
            isError || isComplete -> R.drawable.ic_gsy_replay
            else -> R.drawable.ic_gsy_play
        }
        (mStartButton as? ImageView)?.setImageResource(centerRes)
        bottomPlayBtnView?.setImageResource(
            if (isPlaying) R.drawable.ic_gsy_pause else R.drawable.ic_gsy_play,
        )
    }

    override fun lockTouchLogic() {
        if (mLockCurScreen) {
            mLockScreen?.setImageResource(R.drawable.ic_gsy_unlock)
            mLockCurScreen = false
        } else {
            mLockScreen?.setImageResource(R.drawable.ic_gsy_lock)
            mLockCurScreen = true
            hideAllWidget()
        }
    }

    override fun changeUiToNormal() {
        super.changeUiToNormal()
        mBackButton?.visibility = View.VISIBLE
    }

    override fun changeUiToPreparingShow() {
        super.changeUiToPreparingShow()
        mBackButton?.visibility = View.VISIBLE
    }

    override fun changeUiToPlayingShow() {
        super.changeUiToPlayingShow()
        mBackButton?.visibility = View.VISIBLE
    }

    override fun changeUiToPauseShow() {
        super.changeUiToPauseShow()
        mBackButton?.visibility = View.VISIBLE
    }

    override fun changeUiToPlayingBufferingShow() {
        super.changeUiToPlayingBufferingShow()
        mBackButton?.visibility = View.VISIBLE
    }

    override fun changeUiToCompleteShow() {
        super.changeUiToCompleteShow()
        mBackButton?.visibility = View.VISIBLE
    }

    override fun changeUiToError() {
        super.changeUiToError()
        mBackButton?.visibility = View.VISIBLE
    }

    override fun showProgressDialog(
        deltaX: Float,
        seekTime: String?,
        seekTimePosition: Long,
        totalTime: String?,
        totalTimeDuration: Long,
    ) {
        super.showProgressDialog(deltaX, seekTime, seekTimePosition, totalTime, totalTimeDuration)
        mDialogIcon?.setImageResource(
            if (deltaX >= 0f) R.drawable.ic_gsy_forward else R.drawable.ic_gsy_backward,
        )
        mDialogTotalTime?.text = if (!totalTime.isNullOrBlank()) " / " + totalTime else ""
    }

    override fun showVolumeDialog(deltaY: Float, volumePercent: Int) {
        super.showVolumeDialog(deltaY, volumePercent)
        mVolumeDialog?.window?.let { win ->
            val lp = win.attributes
            lp.gravity = Gravity.CENTER
            win.attributes = lp
        }
    }

    override fun showBrightnessDialog(percent: Float) {
        super.showBrightnessDialog(percent)
        val pct = (percent * 100f).toInt().coerceIn(0, 100)
        mBrightnessDialog?.findViewById<ProgressBar>(R.id.cavideo_brightness_progress)?.progress = pct
        mBrightnessDialog?.window?.let { win ->
            val lp = win.attributes
            lp.gravity = Gravity.CENTER
            win.attributes = lp
        }
    }

    private fun applySafeInsets() {
        val density = resources.displayMetrics.density
        val dp = { v: Int -> (v * density).toInt() }
        val topPad = if (isLandscapeUi) maxOf(dp(12), insetTopPx) else dp(10)
        val startPad = if (isLandscapeUi) maxOf(dp(16), insetLeftPx + dp(8)) else dp(10)
        val endPad = if (isLandscapeUi) maxOf(dp(16), insetRightPx + dp(8)) else dp(12)
        val bottomPad = if (isLandscapeUi) maxOf(dp(12), insetBottomPx) else dp(8)

        mTopContainer?.setPaddingRelative(startPad, topPad, endPad, dp(18))
        mBottomContainer?.setPaddingRelative(startPad, dp(18), endPad, bottomPad)
    }
}
