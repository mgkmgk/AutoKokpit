package com.autokokpit.player.player

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.autokokpit.player.BuildConfig
import com.autokokpit.player.data.IptvChannel
import com.autokokpit.player.data.KokpitTheme
import com.autokokpit.player.data.PlaybackMode
import com.autokokpit.player.data.WebShortcut
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

data class KokpitQuickItem(
    val title: String,
    val subtitle: String,
    val badge: String,
    val accentColorHex: String,
    val onClick: () -> Unit
)

interface KokpitOverlayCallbacks {
    fun onVoiceCommandRequested()
    fun onSwitchToIptv()
    fun onSwitchToYouTube()
    fun onOpenKokpitDashboard()
    fun onStartDefaultIptvPlay()
    fun onOpenExternalNav(preferYandex: Boolean)
    fun onExitCarApp()
    fun onCycleEqualizer()
    fun onToggleSplitMap()
    fun onToggleDataSaver()
    fun onOpenNativeCarSearch()
    fun onSearchIptvSubmitted(query: String)
    fun onSearchYouTubeSubmitted(query: String)
    fun onSearchMapNavigationSubmitted(destinationQuery: String)
    fun onSelectChannel(channel: IptvChannel)
    fun onSelectShortcut(shortcut: WebShortcut)
}

@OptIn(UnstableApi::class)
class CarSurfaceRenderer(
    private val context: Context
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: CarVideoPresentation? = null
    private var activeSurface: Surface? = null
    private var surfaceWidth: Int = 800
    private var surfaceHeight: Int = 480

    var cursorX: Float = 400f
        private set
    var cursorY: Float = 240f
        private set

    var isKokpitDashboardVisible: Boolean = false
        private set

    var isIptvCategoryBrowserVisible: Boolean = false
        private set

    var isOnScreenKeyboardVisible: Boolean = false
        private set

    var splitMapMode: Int = 0
        private set

    var sponsorBlockEnabled: Boolean = true
    var dataSaverEnabled: Boolean = false
    var currentTheme: KokpitTheme = KokpitTheme.ALTIN

    private val sponsorHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    fun attachSurface(
        surface: Surface,
        width: Int,
        height: Int,
        dpi: Int,
        exoPlayer: Player,
        mode: PlaybackMode,
        initialYoutubeUrl: String,
        osdTitle: String,
        initialLat: Double = 39.9255,
        initialLon: Double = 32.8663,
        initialBearing: Float = -1f,
        callbacks: KokpitOverlayCallbacks,
        onUrlChanged: (String) -> Unit
    ) {
        mainHandler.post {
            activeSurface = surface
            surfaceWidth = width.coerceAtLeast(320)
            surfaceHeight = height.coerceAtLeast(240)
            val safeDpi = dpi.coerceAtLeast(120)

            val existingVd = virtualDisplay
            val existingPres = presentation
            if (existingVd != null && existingPres != null) {
                val rebound = runCatching {
                    existingVd.resize(surfaceWidth, surfaceHeight, safeDpi)
                    existingVd.setSurface(surface)
                    existingPres.callbacks = callbacks
                    existingPres.onSurfaceRestored(mode, exoPlayer)
                    true
                }.getOrDefault(false)

                if (rebound) {
                    return@post
                }
            }

            releaseInternal(exoPlayer)
            activeSurface = surface
            cursorX = surfaceWidth / 2f
            cursorY = surfaceHeight / 2f

            val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val createdVirtual = runCatching {
                val vd = displayManager.createVirtualDisplay(
                    "AutoKokpitPublicDisplay",
                    surfaceWidth,
                    surfaceHeight,
                    safeDpi,
                    surface,
                    0
                )
                virtualDisplay = vd
                val pres = CarVideoPresentation(
                    outerContext = context,
                    display = vd.display,
                    exoPlayer = exoPlayer,
                    initialMode = mode,
                    initialUrl = initialYoutubeUrl,
                    initialLat = initialLat,
                    initialLon = initialLon,
                    initialBearing = initialBearing,
                    callbacks = callbacks,
                    onUrlChanged = onUrlChanged
                )
                pres.show()
                pres.showOsd(osdTitle)
                presentation = pres
                true
            }.getOrDefault(false)

            if (!createdVirtual) {
                exoPlayer.setVideoSurface(surface)
            }
        }
    }

    fun detachSurface(exoPlayer: Player) {
        mainHandler.post {
            activeSurface = null
            val vd = virtualDisplay
            if (vd != null) {
                runCatching { vd.setSurface(null) }
                presentation?.onSurfaceTemporarilyDetached()
            } else {
                runCatching { exoPlayer.clearVideoSurface() }
            }
        }
    }

    fun releaseAll(exoPlayer: Player) {
        mainHandler.post {
            releaseInternal(exoPlayer)
        }
    }

    private fun releaseInternal(exoPlayer: Player) {
        runCatching { presentation?.dismiss() }
        presentation = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { exoPlayer.clearVideoSurface() }
        activeSurface = null
    }

    fun updateMode(
        mode: PlaybackMode,
        exoPlayer: Player,
        osdTitle: String,
        isIptvLineActive: Boolean = false
    ) {
        mainHandler.post {
            presentation?.setMode(mode, exoPlayer, osdTitle, isIptvLineActive)
        }
    }

    fun cycleSplitMapMode(initialLat: Double, initialLon: Double, initialBearing: Float = -1f): Int {
        splitMapMode = (splitMapMode + 1) % 3
        mainHandler.post {
            hideKokpitOverlays()
            presentation?.applySplitMapMode(splitMapMode, initialLat, initialLon, initialBearing)
        }
        return splitMapMode
    }

    fun ensureSplitMapOpen(initialLat: Double, initialLon: Double, initialBearing: Float = -1f) {
        if (splitMapMode == 0) {
            splitMapMode = 1
        }
        mainHandler.post {
            hideKokpitOverlays()
            presentation?.applySplitMapMode(splitMapMode, initialLat, initialLon, initialBearing)
        }
    }

    fun updateNavigationRouteOnMap(route: ActiveRouteData, currentLat: Double, currentLon: Double, currentBearing: Float = -1f) {
        ensureSplitMapOpen(currentLat, currentLon, currentBearing)
        mainHandler.post {
            presentation?.renderRouteOnMap(route, currentLat, currentLon)
        }
    }

    fun updateIdleMediaSummary(summaryText: String, isPlaying: Boolean) {
        mainHandler.post {
            presentation?.refreshIdleMediaOverlay(summaryText, isPlaying)
        }
    }

    fun updateLiveGpsOnMap(lat: Double, lon: Double, bearing: Float, topHud: String, subHud: String) {
        mainHandler.post {
            if (splitMapMode != 0) {
                presentation?.updateMapGpsPosition(lat, lon, bearing, topHud, subHud)
            }
        }
    }

    fun showKokpitDashboard(
        quickChannels: List<IptvChannel>,
        shortcuts: List<WebShortcut>,
        nowPlayingText: String,
        isIptvLineActive: Boolean,
        eqPresetName: String
    ) {
        mainHandler.post {
            isKokpitDashboardVisible = true
            isIptvCategoryBrowserVisible = false
            isOnScreenKeyboardVisible = false
            presentation?.refreshKokpitDashboard(
                visible = true,
                quickChannels = quickChannels,
                shortcuts = shortcuts,
                nowPlayingText = nowPlayingText,
                isIptvLineActive = isIptvLineActive,
                eqPresetName = eqPresetName
            )
        }
    }

    fun refreshKokpitDashboardIfVisible(
        quickChannels: List<IptvChannel>,
        shortcuts: List<WebShortcut>,
        nowPlayingText: String,
        isIptvLineActive: Boolean,
        eqPresetName: String
    ) {
        mainHandler.post {
            if (!isKokpitDashboardVisible) return@post
            presentation?.refreshKokpitDashboard(
                visible = true,
                quickChannels = quickChannels,
                shortcuts = shortcuts,
                nowPlayingText = nowPlayingText,
                isIptvLineActive = isIptvLineActive,
                eqPresetName = eqPresetName
            )
        }
    }

    fun toggleKokpitDashboard(
        quickChannels: List<IptvChannel>,
        shortcuts: List<WebShortcut>,
        nowPlayingText: String,
        isIptvLineActive: Boolean,
        eqPresetName: String
    ) {
        mainHandler.post {
            isKokpitDashboardVisible = !isKokpitDashboardVisible
            if (isKokpitDashboardVisible) {
                isIptvCategoryBrowserVisible = false
                isOnScreenKeyboardVisible = false
            }
            presentation?.refreshKokpitDashboard(
                visible = isKokpitDashboardVisible,
                quickChannels = quickChannels,
                shortcuts = shortcuts,
                nowPlayingText = nowPlayingText,
                isIptvLineActive = isIptvLineActive,
                eqPresetName = eqPresetName
            )
        }
    }

    fun openVisualIptvCategoryBrowser(
        allChannels: List<IptvChannel>,
        favoriteIds: Set<String>,
        hiddenCategories: Set<String>,
        currentChannelId: String
    ) {
        mainHandler.post {
            isIptvCategoryBrowserVisible = true
            isKokpitDashboardVisible = false
            isOnScreenKeyboardVisible = false
            presentation?.showIptvCategoryBrowser(
                visible = true,
                allChannels = allChannels,
                favoriteIds = favoriteIds,
                hiddenCategories = hiddenCategories,
                currentChannelId = currentChannelId
            )
        }
    }

    fun hideKokpitOverlays() {
        mainHandler.post {
            isKokpitDashboardVisible = false
            isIptvCategoryBrowserVisible = false
            isOnScreenKeyboardVisible = false
            presentation?.hideAllOverlays()
        }
    }

    fun toggleOnScreenKeyboard() {
        mainHandler.post {
            isOnScreenKeyboardVisible = !isOnScreenKeyboardVisible
            if (isOnScreenKeyboardVisible) {
                isKokpitDashboardVisible = false
                isIptvCategoryBrowserVisible = false
            }
            presentation?.setKeyboardVisible(isOnScreenKeyboardVisible)
        }
    }

    fun applyKokpitTheme(theme: KokpitTheme) {
        currentTheme = theme
        mainHandler.post {
            presentation?.applyThemeColors(theme)
        }
    }

    fun applyDataSaverMode(enabled: Boolean) {
        dataSaverEnabled = enabled
        mainHandler.post {
            presentation?.applyWebDataSaverQuality(enabled)
        }
    }

    fun loadWebUrl(url: String) {
        mainHandler.post {
            hideKokpitOverlays()
            presentation?.loadUrl(url)
        }
    }

    fun showOsdMessage(message: String) {
        mainHandler.post {
            presentation?.showOsd(message)
        }
    }

    fun toggleAspectRatio() {
        mainHandler.post {
            presentation?.cycleResizeMode()
        }
    }

    fun toggleWebVideoFullscreen() {
        mainHandler.post {
            presentation?.toggleWebFullscreen()
        }
    }

    fun cycleWebPlaybackSpeed() {
        mainHandler.post {
            presentation?.cyclePlaybackSpeed()
        }
    }

    fun openWebVideoSettings() {
        mainHandler.post {
            presentation?.openYouTubeSettingsMenu()
        }
    }

    fun seekWebVideo(deltaSeconds: Int) {
        mainHandler.post {
            presentation?.seekVideoBy(deltaSeconds)
        }
    }

    fun webGoBack() {
        mainHandler.post {
            if (isOnScreenKeyboardVisible || isIptvCategoryBrowserVisible || isKokpitDashboardVisible) {
                hideKokpitOverlays()
                return@post
            }
            presentation?.navigateBackOrExitFullscreen()
        }
    }

    fun webPlayPause() {
        mainHandler.post {
            presentation?.toggleWebPlayPause()
        }
    }

    fun reloadWeb() {
        mainHandler.post {
            presentation?.reloadWeb()
        }
    }

    fun performClickAt(x: Float, y: Float) {
        mainHandler.post {
            cursorX = x.coerceIn(0f, surfaceWidth.toFloat())
            cursorY = y.coerceIn(0f, surfaceHeight.toFloat())
            presentation?.updateCursorPosition(cursorX, cursorY)
            presentation?.dispatchTap(cursorX, cursorY)
        }
    }

    fun moveCursorBy(deltaX: Float, deltaY: Float) {
        mainHandler.post {
            cursorX = (cursorX + deltaX).coerceIn(12f, (surfaceWidth - 12).toFloat())
            cursorY = (cursorY + deltaY).coerceIn(12f, (surfaceHeight - 12).toFloat())
            presentation?.updateCursorPosition(cursorX, cursorY)
        }
    }

    fun clickAtCurrentCursor() {
        mainHandler.post {
            presentation?.updateCursorPosition(cursorX, cursorY)
            presentation?.dispatchTap(cursorX, cursorY)
        }
    }

    fun performScroll(distanceX: Float, distanceY: Float) {
        mainHandler.post {
            if (isKokpitDashboardVisible || isOnScreenKeyboardVisible) return@post
            if (isIptvCategoryBrowserVisible) {
                presentation?.scrollIptvBrowserBy(distanceY.roundToInt())
                return@post
            }
            if (abs(distanceX) > abs(distanceY) * 1.35f && abs(distanceX) > 18f) {
                val seekSec = ((-distanceX / 18f).roundToInt()).coerceIn(-30, 30)
                if (seekSec != 0) {
                    presentation?.seekVideoBy(seekSec)
                }
            } else {
                presentation?.scrollWebBy(distanceX.roundToInt(), distanceY.roundToInt())
            }
        }
    }

    private inner class CarVideoPresentation(
        outerContext: Context,
        display: Display,
        private var exoPlayer: Player,
        private var initialMode: PlaybackMode,
        private val initialUrl: String,
        private val initialLat: Double,
        private val initialLon: Double,
        private val initialBearing: Float,
        var callbacks: KokpitOverlayCallbacks,
        private val onUrlChanged: (String) -> Unit
    ) : Presentation(outerContext, display) {

        private lateinit var rootContainer: FrameLayout
        private lateinit var splitMainRow: LinearLayout
        private lateinit var rightSplitColumn: LinearLayout
        private lateinit var coolwalkDockContainer: LinearLayout
        private lateinit var mediaPaneContainer: FrameLayout
        private lateinit var idleMediaCardOverlay: LinearLayout
        private lateinit var idleMediaTitleText: TextView
        private lateinit var mapPaneContainer: FrameLayout
        private lateinit var mapHudHeader: LinearLayout
        private lateinit var mapBottomBar: LinearLayout
        private lateinit var mapHudTurnText: TextView
        private lateinit var mapHudSubText: TextView
        private lateinit var mapWebView: WebView
        private var isMapHtmlLoaded = false
        private var isTrafficEnabled = true
        private var pendingRouteForMap: ActiveRouteData? = null

        private lateinit var playerView: PlayerView
        private lateinit var webView: WebView
        private lateinit var youtubeQuickToolbar: LinearLayout

        private lateinit var kokpitDashboardContainer: LinearLayout
        private lateinit var kokpitGridContainer: LinearLayout
        private lateinit var kokpitStatusChip: TextView
        private lateinit var kokpitNowPlayingLabel: TextView

        private lateinit var iptvBrowserContainer: LinearLayout
        private lateinit var iptvCategoryListColumn: LinearLayout
        private lateinit var iptvChannelGridColumn: LinearLayout
        private lateinit var iptvCategoryScroll: ScrollView
        private lateinit var iptvChannelScroll: ScrollView
        private lateinit var iptvBrowserHeaderTitle: TextView
        private var cachedBrowserFavs: Set<String> = emptySet()
        private var selectedBrowserCategory: String = ""

        private lateinit var keyboardContainer: LinearLayout
        private lateinit var keyboardInputDisplay: TextView
        private var keyboardTextBuffer: String = ""

        private lateinit var cursorView: View
        private lateinit var osdBanner: TextView

        private var resizeModes = listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "Orantılı Sığdır (16:9)",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Ekranı Doldur (Zoom)",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "Tam Genişlet (Fill)"
        )
        private var currentResizeIndex = 0
        private var webSizeModeIndex = 3
        private var currentSpeedIndex = 0
        private val speedSteps = listOf(1.0, 1.25, 1.5, 1.75, 2.0)
        private var lastLoadedVideoId: String? = null

        private val hideOsdRunnable = Runnable {
            if (::osdBanner.isInitialized) {
                osdBanner.animate().alpha(0f).setDuration(300).start()
            }
        }

        private val hideCursorRunnable = Runnable {
            if (::cursorView.isInitialized) {
                cursorView.animate().alpha(0f).setDuration(400).start()
            }
        }

        @SuppressLint("SetJavaScriptEnabled")
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)

            rootContainer = FrameLayout(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.BLACK)
            }

            splitMainRow = LinearLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                orientation = LinearLayout.HORIZONTAL
            }

            mediaPaneContainer = FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1.45f
                )
                background = roundedBg("#0B111E", "#334155", 14f)
                clipToOutline = true
            }

            idleMediaCardOverlay = buildIdleMediaReadyCard()
            coolwalkDockContainer = buildCoolwalkQuickDock()
            rightSplitColumn = LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    1.22f
                )
                orientation = LinearLayout.VERTICAL
            }

            mapPaneContainer = buildSplitMapPaneView()

            playerView = PlayerView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setKeepContentOnPlayerReset(true)
                player = exoPlayer
            }

            webView = object : WebView(context) {
                override fun onWindowVisibilityChanged(visibility: Int) {
                    super.onWindowVisibilityChanged(View.VISIBLE)
                }
            }.apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.BLACK)

                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    loadsImagesAutomatically = true
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    builtInZoomControls = false
                    displayZoomControls = false
                    setSupportZoom(false)
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString =
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"
                }

                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(this, true)

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun openSearchKeyboard() {
                            mainHandler.post {
                                if (!isOnScreenKeyboardVisible) {
                                    toggleOnScreenKeyboard()
                                }
                            }
                        }
                    },
                    "AutoKokpitBridge"
                )

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val target = request?.url?.toString() ?: return false
                        if (target.startsWith("http://") || target.startsWith("https://")) {
                            onUrlChanged(target)
                            return false
                        }
                        return true
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (!url.isNullOrBlank()) {
                            onUrlChanged(url)
                            injectYouTubeCarEnhancer()
                            if (sponsorBlockEnabled) {
                                checkAndInjectSponsorBlock(url)
                            }
                        }
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    private var customView: View? = null
                    private var customCallback: CustomViewCallback? = null

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (customView != null) {
                            callback?.onCustomViewHidden()
                            return
                        }
                        customView = view
                        customCallback = callback
                        view?.let {
                            mediaPaneContainer.addView(
                                it,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                            youtubeQuickToolbar.bringToFront()
                            osdBanner.bringToFront()
                            cursorView.bringToFront()
                        }
                    }

                    override fun onHideCustomView() {
                        customView?.let { mediaPaneContainer.removeView(it) }
                        customView = null
                        customCallback?.onCustomViewHidden()
                        customCallback = null
                        mainHandler.postDelayed({ ensureWebVideoAliveAndPlaying() }, 250)
                    }
                }

                loadUrl(initialUrl)
            }

            youtubeQuickToolbar = buildYouTubeQuickFloatingBar()

            mediaPaneContainer.addView(playerView)
            mediaPaneContainer.addView(webView)
            mediaPaneContainer.addView(idleMediaCardOverlay)
            mediaPaneContainer.addView(youtubeQuickToolbar)

            splitMainRow.addView(mediaPaneContainer)
            splitMainRow.addView(mapPaneContainer)

            kokpitDashboardContainer = buildKokpitDashboardOverlay()
            iptvBrowserContainer = buildVisualIptvCategoryBrowser()
            keyboardContainer = buildTurkishKeyboardOverlay()

            val cursorSizePx = dpToPx(20f)
            cursorView = View(context).apply {
                layoutParams = FrameLayout.LayoutParams(cursorSizePx, cursorSizePx)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#CCEF4444"))
                    setStroke(dpToPx(2f), Color.WHITE)
                }
                alpha = 0f
            }

            osdBanner = TextView(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.START
                ).apply {
                    bottomMargin = dpToPx(18f)
                    leftMargin = dpToPx(18f)
                }
                setPadding(dpToPx(16f), dpToPx(8f), dpToPx(16f), dpToPx(8f))
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dpToPx(12f).toFloat()
                    setColor(Color.parseColor("#E60F172A"))
                    setStroke(dpToPx(1.5f), currentTheme.accentHex)
                }
                alpha = 0f
            }

            rootContainer.addView(splitMainRow)
            rootContainer.addView(kokpitDashboardContainer)
            rootContainer.addView(iptvBrowserContainer)
            rootContainer.addView(keyboardContainer)
            rootContainer.addView(cursorView)
            rootContainer.addView(osdBanner)

            setContentView(rootContainer)
            setMode(initialMode, exoPlayer, "AutoKokpit v${BuildConfig.VERSION_NAME} Hazır", false)
            applySplitMapMode(0, initialLat, initialLon, initialBearing)
        }

        private fun buildIdleMediaReadyCard(): LinearLayout {
            return LinearLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dpToPx(14f), dpToPx(10f), dpToPx(14f), dpToPx(10f))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.parseColor("#131D31"), Color.parseColor("#0B111E"))
                ).apply {
                    cornerRadius = dpToPx(14f).toFloat()
                    setStroke(dpToPx(1.2f), Color.parseColor("#334155"))
                }

                val badgeTv = TextView(context).apply {
                    text = "🏎️ AUTOKOKPİT v${BuildConfig.VERSION_NAME}  •  🛡️ IPTV GÜVENDE"
                    setTextColor(Color.parseColor("#4ADE80"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dpToPx(10f), dpToPx(3f), dpToPx(10f), dpToPx(3f))
                    background = roundedBg("#0F291E", "#22C55E", 14f)
                }

                idleMediaTitleText = TextView(context).apply {
                    text = "📺 TV & YouTube Hazır"
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dpToPx(10f), 0, dpToPx(4f))
                }

                val hintTv = TextView(context).apply {
                    text = "Tek dokunuşla Canlı TV veya YouTube başlatın"
                    setTextColor(Color.parseColor("#94A3B8"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    gravity = Gravity.CENTER
                    setPadding(0, 0, 0, dpToPx(10f))
                }

                val btnRow = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER

                    val playTvBtn = TextView(context).apply {
                        text = "▶ TV Başlat"
                        setTextColor(Color.BLACK)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dpToPx(14f), dpToPx(8f), dpToPx(14f), dpToPx(8f))
                        background = roundedBg("#F59E0B", "#FBBF24", 10f)
                        setOnClickListener { callbacks.onStartDefaultIptvPlay() }
                    }

                    val openYtBtn = TextView(context).apply {
                        text = "▶ YouTube Aç"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dpToPx(14f), dpToPx(8f), dpToPx(14f), dpToPx(8f))
                        background = roundedBg("#DC2626", "#F87171", 10f)
                        setOnClickListener { callbacks.onSwitchToYouTube() }
                    }

                    val voiceBtn = TextView(context).apply {
                        text = "🎙️ Sesli"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dpToPx(12f), dpToPx(8f), dpToPx(12f), dpToPx(8f))
                        background = roundedBg("#0284C7", "#38BDF8", 10f)
                        setOnClickListener { callbacks.onVoiceCommandRequested() }
                    }

                    addView(playTvBtn)
                    addView(spacerWidth(6f))
                    addView(openYtBtn)
                    addView(spacerWidth(6f))
                    addView(voiceBtn)
                }

                addView(badgeTv)
                addView(idleMediaTitleText)
                addView(hintTv)
                addView(btnRow)
            }
        }

        private fun buildCoolwalkQuickDock(): LinearLayout {
            return LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dpToPx(78f)
                ).apply { topMargin = dpToPx(8f) }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dpToPx(6f), dpToPx(6f), dpToPx(6f), dpToPx(6f))
                background = roundedBg("#E6111827", "#334155", 14f)

                addView(createDockAppTile("🗺️", "Hedef", "#0D9488") { toggleOnScreenKeyboard() })
                addView(createDockAppTile("▶️", "YouTube", "#DC2626") { callbacks.onSwitchToYouTube() })
                addView(createDockAppTile("🎬", "Sinema", "#4F46E5") { callbacks.onOpenKokpitDashboard() })
                addView(createDockAppTile("📺", "TV", "#D97706") { callbacks.onSwitchToIptv() })
            }
        }

        private fun createDockAppTile(emoji: String, label: String, circleHex: String, onClick: () -> Unit): LinearLayout {
            return LinearLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setOnClickListener { onClick() }

                val circle = TextView(context).apply {
                    text = emoji
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dpToPx(40f), dpToPx(40f))
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor(circleHex))
                        setStroke(dpToPx(1.2f), Color.parseColor("#66FFFFFF"))
                    }
                }

                val lbl = TextView(context).apply {
                    text = label
                    setTextColor(Color.parseColor("#E2E8F0"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setPadding(0, dpToPx(3f), 0, 0)
                }

                addView(circle)
                addView(lbl)
            }
        }

        fun refreshIdleMediaOverlay(summaryText: String, isPlayingNow: Boolean) {
            if (!::idleMediaCardOverlay.isInitialized) return
            idleMediaTitleText.text = summaryText
            val shouldShowIdle = (initialMode == PlaybackMode.IPTV) && !isPlayingNow && (exoPlayer.mediaItemCount == 0)
            idleMediaCardOverlay.visibility = if (shouldShowIdle) View.VISIBLE else View.GONE
        }

        private fun buildYouTubeQuickFloatingBar(): LinearLayout {
            return LinearLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.START
                ).apply {
                    topMargin = dpToPx(8f)
                    leftMargin = dpToPx(10f)
                }
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dpToPx(6f), dpToPx(4f), dpToPx(6f), dpToPx(4f))
                background = roundedBg("#CC0B0F17", "#334155", 12f)
                visibility = View.GONE

                val searchBtn = createKokpitButton("🔍 Ara", "#DC2626") {
                    toggleOnScreenKeyboard()
                }
                val voiceBtn = createKokpitButton("🎙️ Sesli", "#0284C7") {
                    callbacks.onVoiceCommandRequested()
                }
                val dataSaverBtn = createKokpitButton("🍃 Kota", "#16A34A") {
                    callbacks.onToggleDataSaver()
                }
                val sizeBtn = createKokpitButton("📐 Boyut", "#D97706") {
                    toggleWebFullscreen()
                }
                val qualityBtn = createKokpitButton("⚙️ Kalite", "#4F46E5") {
                    openYouTubeSettingsMenu()
                }
                val speedBtn = createKokpitButton("⚡ Hız", "#7C3AED") {
                    cyclePlaybackSpeed()
                }
                val mapBtn = createKokpitButton("🗺️ Harita", "#0D9488") {
                    callbacks.onToggleSplitMap()
                }

                addView(searchBtn)
                addView(spacerWidth(4f))
                addView(voiceBtn)
                addView(spacerWidth(4f))
                addView(dataSaverBtn)
                addView(spacerWidth(4f))
                addView(sizeBtn)
                addView(spacerWidth(4f))
                addView(qualityBtn)
                addView(spacerWidth(4f))
                addView(speedBtn)
                addView(spacerWidth(4f))
                addView(mapBtn)
            }
        }

        @SuppressLint("SetJavaScriptEnabled")
        private fun buildSplitMapPaneView(): FrameLayout {
            return FrameLayout(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    1.05f
                )
                background = roundedBg("#0B111E", "#334155", 16f)
                clipToOutline = true
                visibility = View.GONE

                mapWebView = WebView(context).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(Color.parseColor("#0D1520"))
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isMapHtmlLoaded = true
                            pendingRouteForMap?.let { r ->
                                renderRouteOnMap(r, r.steps.firstOrNull()?.lat ?: r.destLat, r.steps.firstOrNull()?.lon ?: r.destLon)
                            }
                        }
                    }
                }

                mapHudHeader = LinearLayout(context).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP
                    ).apply {
                        leftMargin = dpToPx(8f)
                        topMargin = dpToPx(8f)
                        rightMargin = dpToPx(8f)
                    }
                    orientation = LinearLayout.VERTICAL
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(Color.parseColor("#EB0F6D45"), Color.parseColor("#EB0A4A30"))
                    ).apply {
                        cornerRadius = dpToPx(13f).toFloat()
                        setStroke(dpToPx(1f), Color.parseColor("#6634D399"))
                    }
                    setPadding(dpToPx(10f), dpToPx(8f), dpToPx(10f), dpToPx(7f))

                    mapHudTurnText = TextView(context).apply {
                        text = "⬆️ 3D Navigasyon Hazır"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        typeface = Typeface.DEFAULT_BOLD
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    }

                    val btnRow = LinearLayout(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dpToPx(6f) }
                        orientation = LinearLayout.HORIZONTAL

                        val destKbBtn = createKokpitButton("🔍 Hedef", "#0284C7") {
                            toggleOnScreenKeyboard()
                        }
                        val destVoiceBtn = createKokpitButton("🎙️ Sesli", "#15803D") {
                            callbacks.onVoiceCommandRequested()
                        }
                        val trafficBtn = createKokpitButton("🚦 Trafik", "#B45309") {
                            isTrafficEnabled = !isTrafficEnabled
                            mapWebView.evaluateJavascript("if(window.setTrafficVisible) window.setTrafficVisible($isTrafficEnabled);", null)
                            showOsd(if (isTrafficEnabled) "🚦 Canlı Trafik Katmanı AÇIK" else "🗺️ Sadece 3D Koyu Harita")
                        }
                        val modeBtn = createKokpitButton("⛶", "#334155") {
                            callbacks.onToggleSplitMap()
                        }

                        addView(destKbBtn)
                        addView(spacerWidth(4f))
                        addView(destVoiceBtn)
                        addView(spacerWidth(4f))
                        addView(trafficBtn)
                        addView(spacerWidth(4f))
                        addView(modeBtn)
                    }

                    addView(mapHudTurnText)
                    addView(btnRow)
                }

                mapBottomBar = LinearLayout(context).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM
                    ).apply {
                        leftMargin = dpToPx(8f)
                        rightMargin = dpToPx(8f)
                        bottomMargin = dpToPx(8f)
                    }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL

                    mapHudSubText = TextView(context).apply {
                        text = "📍 Canlı 3D Harita"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                        typeface = Typeface.DEFAULT_BOLD
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(dpToPx(10f), dpToPx(6f), dpToPx(10f), dpToPx(6f))
                        background = roundedBg("#E60F172A", "#475569", 10f)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val mapsBtn = createKokpitButton("📍 Maps", "#1D4ED8") {
                        callbacks.onOpenExternalNav(false)
                    }
                    val yandexBtn = createKokpitButton("🧭 Yandex", "#DC2626") {
                        callbacks.onOpenExternalNav(true)
                    }

                    addView(mapHudSubText)
                    addView(spacerWidth(4f))
                    addView(mapsBtn)
                    addView(spacerWidth(4f))
                    addView(yandexBtn)
                }

                addView(mapWebView)
                addView(mapHudHeader)
                addView(mapBottomBar)
            }
        }

        fun applySplitMapMode(mode: Int, lat: Double, lon: Double, initialBearing: Float = -1f) {
            splitMainRow.removeAllViews()
            rightSplitColumn.removeAllViews()
            (mediaPaneContainer.parent as? ViewGroup)?.removeView(mediaPaneContainer)
            (coolwalkDockContainer.parent as? ViewGroup)?.removeView(coolwalkDockContainer)
            (mapPaneContainer.parent as? ViewGroup)?.removeView(mapPaneContainer)

            when (mode) {
                0 -> {
                    splitMainRow.setPadding(0, 0, 0, 0)
                    splitMainRow.setBackgroundColor(Color.BLACK)
                    mapPaneContainer.visibility = View.GONE
                    coolwalkDockContainer.visibility = View.GONE
                    mediaPaneContainer.background = null
                    mediaPaneContainer.clipToOutline = false
                    mediaPaneContainer.layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1f
                    )
                    splitMainRow.addView(mediaPaneContainer)
                    showOsd("🎬 Tam Ekran Video Modu")
                }

                1 -> {
                    splitMainRow.setPadding(dpToPx(8f), dpToPx(8f), dpToPx(8f), dpToPx(8f))
                    splitMainRow.setBackgroundColor(Color.parseColor("#070B14"))

                    mapPaneContainer.layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1.05f
                    )
                    mapPaneContainer.visibility = View.VISIBLE

                    rightSplitColumn.setPadding(dpToPx(8f), dpToPx(52f), dpToPx(62f), 0)
                    rightSplitColumn.layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        1.22f
                    )

                    mediaPaneContainer.background = roundedBg("#0B111E", "#334155", 14f)
                    mediaPaneContainer.clipToOutline = true
                    mediaPaneContainer.layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0,
                        1.45f
                    )
                    coolwalkDockContainer.visibility = View.VISIBLE

                    rightSplitColumn.addView(mediaPaneContainer)
                    rightSplitColumn.addView(coolwalkDockContainer)

                    splitMainRow.addView(mapPaneContainer)
                    splitMainRow.addView(rightSplitColumn)

                    ensureMapInitialized(lat, lon, initialBearing)
                    showOsd("🗺️ 3D Koyu Harita + Kokpit Ekranı")
                }

                2 -> {
                    splitMainRow.setPadding(dpToPx(6f), dpToPx(6f), dpToPx(6f), dpToPx(6f))
                    splitMainRow.setBackgroundColor(Color.parseColor("#070B14"))

                    mapPaneContainer.layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0.95f
                    )
                    mapPaneContainer.visibility = View.VISIBLE
                    coolwalkDockContainer.visibility = View.GONE

                    mediaPaneContainer.background = roundedBg("#0B111E", "#334155", 14f)
                    mediaPaneContainer.clipToOutline = true
                    mediaPaneContainer.layoutParams = LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        2.05f
                    ).apply { leftMargin = dpToPx(8f) }

                    splitMainRow.addView(mapPaneContainer)
                    splitMainRow.addView(mediaPaneContainer)

                    ensureMapInitialized(lat, lon, initialBearing)
                    showOsd("🗺️ 1/3 3D Harita • 2/3 Geniş Video")
                }
            }
            mainHandler.postDelayed({
                webView.evaluateJavascript("window.dispatchEvent(new Event('resize'));", null)
                if (isMapHtmlLoaded) {
                    mapWebView.evaluateJavascript("if(window.resizeCarMap) window.resizeCarMap();", null)
                }
            }, 260)
        }

        private fun ensureMapInitialized(lat: Double, lon: Double, initialBearing: Float = -1f) {
            if (isMapHtmlLoaded) {
                mapWebView.evaluateJavascript(
                    "if(window.updateCarPos) window.updateCarPos($lat, $lon, $initialBearing);",
                    null
                )
                return
            }
            val html = """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
                    <meta name="referrer" content="no-referrer" />
                    <link rel="stylesheet" href="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.css" />
                    <script src="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.js"></script>
                    <style>
                        html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #0C1424; }
                        #map { position: absolute; inset: 0; width: 100%; height: 100%; background: #0C1424; }
                        .car-arrow-3d {
                            width: 40px; height: 40px;
                            display: flex; align-items: center; justify-content: center;
                            filter: drop-shadow(0 0 10px rgba(56, 189, 248, 0.95));
                        }
                        .dest-pin {
                            width: 22px; height: 22px;
                            background: #EF4444;
                            border: 3px solid #FFFFFF;
                            border-radius: 50%;
                            box-shadow: 0 0 14px #EF4444;
                        }
                        .maplibregl-ctrl-attrib, .maplibregl-ctrl-logo { display: none !important; }
                    </style>
                </head>
                <body>
                    <div id="map"></div>
                    <script>
                        var initLat = $lat;
                        var initLon = $lon;
                        var initBearing = ($initialBearing >= 0) ? $initialBearing : 0;
                        var hasHeading = ($initialBearing >= 0);
                        var trafficWanted = ${isTrafficEnabled};
                        var map = null;
                        var carMarker = null;
                        var destMarker = null;
                        var styleReady = false;
                        var pendingRouteArgs = null;

                        function computeBearingDeg(lat1, lon1, lat2, lon2) {
                            var r = Math.PI / 180;
                            var dLon = (lon2 - lon1) * r;
                            var y = Math.sin(dLon) * Math.cos(lat2 * r);
                            var x = Math.cos(lat1 * r) * Math.sin(lat2 * r) -
                                    Math.sin(lat1 * r) * Math.cos(lat2 * r) * Math.cos(dLon);
                            return ((Math.atan2(y, x) * 180 / Math.PI) + 360) % 360;
                        }

                        function createCarArrowEl() {
                            var el = document.createElement('div');
                            el.className = 'car-arrow-3d';
                            el.innerHTML = '<svg viewBox="0 0 40 40" width="38" height="38"><circle cx="20" cy="22" r="14" fill="rgba(37,99,235,0.28)"/><polygon points="20,4 34,34 20,26 6,34" fill="#2563EB" stroke="#FFFFFF" stroke-width="2.8" stroke-linejoin="round"/></svg>';
                            return el;
                        }

                        function addCustomNavLayers() {
                            try {
                                var layers = map.getStyle().layers || [];
                                for (var i = 0; i < layers.length; i++) {
                                    var ly = layers[i];
                                    if (ly.type === 'background') {
                                        map.setPaintProperty(ly.id, 'background-color', '#0F172A');
                                    } else if (ly.id && ly.id.indexOf('water') !== -1 && ly.type === 'fill') {
                                        map.setPaintProperty(ly.id, 'fill-color', '#09101D');
                                    }
                                }
                            } catch(e) {}

                            try {
                                if (!map.getSource('google-traffic')) {
                                    map.addSource('google-traffic', {
                                        type: 'raster',
                                        tiles: ['https://mt1.google.com/vt/lyrs=h,traffic&x={x}&y={y}&z={z}&hl=tr'],
                                        tileSize: 256
                                    });
                                    map.addLayer({
                                        id: 'google-traffic-layer',
                                        type: 'raster',
                                        source: 'google-traffic',
                                        paint: { 'raster-opacity': trafficWanted ? 0.72 : 0.0 }
                                    });
                                }
                            } catch(e) {}

                            try {
                                if (!map.getSource('nav-route')) {
                                    map.addSource('nav-route', {
                                        type: 'geojson',
                                        data: { type: 'FeatureCollection', features: [] }
                                    });
                                    map.addLayer({
                                        id: 'nav-route-casing',
                                        type: 'line',
                                        source: 'nav-route',
                                        layout: { 'line-join': 'round', 'line-cap': 'round' },
                                        paint: { 'line-color': '#1D4ED8', 'line-width': 13, 'line-opacity': 0.9 }
                                    });
                                    map.addLayer({
                                        id: 'nav-route-line',
                                        type: 'line',
                                        source: 'nav-route',
                                        layout: { 'line-join': 'round', 'line-cap': 'round' },
                                        paint: { 'line-color': '#38BDF8', 'line-width': 7, 'line-opacity': 1.0 }
                                    });
                                }
                            } catch(e) {}

                            styleReady = true;
                            if (pendingRouteArgs) {
                                var a = pendingRouteArgs;
                                pendingRouteArgs = null;
                                window.drawNavRoute(a[0], a[1], a[2], a[3], a[4]);
                            }
                        }

                        function init3DMap() {
                            map = new maplibregl.Map({
                                container: 'map',
                                style: 'https://basemaps.cartocdn.com/gl/dark-matter-gl-style/style.json',
                                center: [initLon, initLat],
                                zoom: 16.3,
                                pitch: 58,
                                bearing: initBearing,
                                attributionControl: false,
                                antialias: true
                            });

                            map.on('load', function() {
                                addCustomNavLayers();
                                carMarker = new maplibregl.Marker({
                                    element: createCarArrowEl(),
                                    pitchAlignment: 'map',
                                    rotationAlignment: 'viewport'
                                }).setLngLat([initLon, initLat]).addTo(map);
                                map.easeTo({
                                    center: [initLon, initLat],
                                    bearing: initBearing,
                                    pitch: 58,
                                    zoom: 16.3,
                                    padding: { top: 105, bottom: 24, left: 0, right: 0 },
                                    duration: 400
                                });
                            });

                            map.on('error', function() {
                                if (!styleReady && !map.__triedBackupStyle) {
                                    map.__triedBackupStyle = true;
                                    try { map.setStyle('https://tiles.openfreemap.org/styles/dark'); } catch(e) {}
                                }
                            });
                        }

                        function initLeafletFallback() {
                            var css = document.createElement('link');
                            css.rel = 'stylesheet';
                            css.href = 'https://unpkg.com/leaflet@1.9.4/dist/leaflet.css';
                            document.head.appendChild(css);
                            var s = document.createElement('script');
                            s.src = 'https://unpkg.com/leaflet@1.9.4/dist/leaflet.js';
                            s.onload = function() {
                                var lmap = L.map('map', { zoomControl: false }).setView([initLat, initLon], 16);
                                L.tileLayer('https://mt1.google.com/vt/lyrs=m,traffic&x={x}&y={y}&z={z}&hl=tr', { maxZoom: 20 }).addTo(lmap);
                                var lcar = L.circleMarker([initLat, initLon], { radius: 9, color: '#fff', weight: 3, fillColor: '#2563EB', fillOpacity: 1 }).addTo(lmap);
                                window.updateCarPos = function(lat, lon) { lcar.setLatLng([lat, lon]); lmap.panTo([lat, lon]); };
                                window.resizeCarMap = function() { lmap.invalidateSize(); };
                                window.drawNavRoute = function(coords, dLat, dLon, curLat, curLon) {
                                    L.polyline(coords, { color: '#38BDF8', weight: 6 }).addTo(lmap);
                                    lmap.setView([curLat, curLon], 16);
                                };
                            };
                            document.head.appendChild(s);
                        }

                        try {
                            if (typeof maplibregl !== 'undefined' && maplibregl.supported()) {
                                init3DMap();
                            } else {
                                initLeafletFallback();
                            }
                        } catch(e) {
                            initLeafletFallback();
                        }

                        window.setTrafficVisible = function(show) {
                            trafficWanted = !!show;
                            if (map && map.getLayer('google-traffic-layer')) {
                                map.setPaintProperty('google-traffic-layer', 'raster-opacity', trafficWanted ? 0.72 : 0.0);
                            }
                        };

                        window.resizeCarMap = function() {
                            if (map) { map.resize(); }
                        };

                        window.updateCarPos = function(lat, lon, bearing) {
                            if (!map) return;
                            if (carMarker) { carMarker.setLngLat([lon, lat]); }
                            var opts = {
                                center: [lon, lat],
                                pitch: 58,
                                zoom: 16.4,
                                padding: { top: 105, bottom: 24, left: 0, right: 0 },
                                duration: 700
                            };
                            if (typeof bearing === 'number' && !isNaN(bearing) && bearing >= 0) {
                                opts.bearing = bearing;
                                hasHeading = true;
                            }
                            map.easeTo(opts);
                        };

                        window.drawNavRoute = function(coords, dLat, dLon, curLat, curLon) {
                            if (!map || !styleReady) {
                                pendingRouteArgs = [coords, dLat, dLon, curLat, curLon];
                                return;
                            }
                            var lonLatCoords = [];
                            for (var i = 0; i < coords.length; i++) {
                                lonLatCoords.push([coords[i][1], coords[i][0]]);
                            }
                            var src = map.getSource('nav-route');
                            if (src) {
                                src.setData({
                                    type: 'Feature',
                                    geometry: { type: 'LineString', coordinates: lonLatCoords }
                                });
                            }
                            if (destMarker) { destMarker.remove(); }
                            var dEl = document.createElement('div');
                            dEl.className = 'dest-pin';
                            destMarker = new maplibregl.Marker({ element: dEl }).setLngLat([dLon, dLat]).addTo(map);
                            if (carMarker) { carMarker.setLngLat([curLon, curLat]); }

                            var targetBearing = map.getBearing();
                            if (!hasHeading && coords && coords.length >= 2) {
                                var p0 = coords[0];
                                var p1 = coords[Math.min(3, coords.length - 1)];
                                targetBearing = computeBearingDeg(p0[0], p0[1], p1[0], p1[1]);
                                hasHeading = true;
                            }
                            map.easeTo({
                                center: [curLon, curLat],
                                bearing: targetBearing,
                                pitch: 58,
                                zoom: 16.5,
                                padding: { top: 105, bottom: 24, left: 0, right: 0 },
                                duration: 850
                            });
                        };
                    </script>
                </body>
                </html>
            """.trimIndent()
            mapWebView.loadDataWithBaseURL("https://basemaps.cartocdn.com/", html, "text/html", "UTF-8", null)
        }

        fun renderRouteOnMap(route: ActiveRouteData, currentLat: Double, currentLon: Double) {
            pendingRouteForMap = route
            val firstStep = route.steps.firstOrNull()
            mapHudTurnText.text = if (firstStep != null) {
                "⬆️ ${firstStep.distanceMeters.roundToInt()} m • ${firstStep.instructionTr}"
            } else {
                "⬆️ ${route.destinationTitle} yönünde ilerleyin"
            }
            mapHudSubText.text = "🎯 ${route.destinationTitle} • %.1f km • ~%d dk".format(
                route.totalDistanceKm,
                route.totalDurationMin
            )

            if (isMapHtmlLoaded) {
                val js = "if(window.drawNavRoute) window.drawNavRoute(${route.geoJsonCoordsJs}, ${route.destLat}, ${route.destLon}, $currentLat, $currentLon);"
                mapWebView.evaluateJavascript(js, null)
            }
        }

        fun updateMapGpsPosition(lat: Double, lon: Double, bearing: Float, topHud: String, subHud: String) {
            mapHudTurnText.text = "⬆️ $topHud"
            mapHudSubText.text = subHud
            if (isMapHtmlLoaded) {
                mapWebView.evaluateJavascript(
                    "if(window.updateCarPos) window.updateCarPos($lat, $lon, $bearing);",
                    null
                )
            }
        }

        private fun buildVisualIptvCategoryBrowser(): LinearLayout {
            return LinearLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                orientation = LinearLayout.VERTICAL
                setPadding(dpToPx(14f), dpToPx(10f), dpToPx(68f), dpToPx(10f))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(Color.parseColor("#F2090D16"), Color.parseColor("#F70F172A"))
                )
                visibility = View.GONE

                val headerRow = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        rightMargin = dpToPx(180f)
                        bottomMargin = dpToPx(8f)
                    }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL

                    iptvBrowserHeaderTitle = TextView(context).apply {
                        text = "📺 IPTV KATEGORİLER & KANALLAR"
                        setTextColor(Color.parseColor("#FBBF24"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = Typeface.DEFAULT_BOLD
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val searchKbBtn = createKokpitButton("🔍 Klavye İle Ara", "#2563EB") {
                        toggleOnScreenKeyboard()
                    }
                    val voiceBtn = createKokpitButton("🎙️ Sesli Aç", "#0284C7") {
                        callbacks.onVoiceCommandRequested()
                    }
                    val dataSaverBtn = createKokpitButton("🍃 Kota Dostu", "#16A34A") {
                        callbacks.onToggleDataSaver()
                    }
                    val closeBtn = createKokpitButton("▶️ Kapat", "#EF4444") {
                        hideKokpitOverlays()
                    }

                    addView(iptvBrowserHeaderTitle)
                    addView(searchKbBtn)
                    addView(spacerWidth(5f))
                    addView(voiceBtn)
                    addView(spacerWidth(5f))
                    addView(dataSaverBtn)
                    addView(spacerWidth(5f))
                    addView(closeBtn)
                }

                val bodyRow = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    )
                    orientation = LinearLayout.HORIZONTAL

                    iptvCategoryListColumn = LinearLayout(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                        orientation = LinearLayout.VERTICAL
                    }

                    iptvCategoryScroll = ScrollView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            0.95f
                        ).apply { rightMargin = dpToPx(8f) }
                        isVerticalScrollBarEnabled = false
                        addView(iptvCategoryListColumn)
                    }

                    iptvChannelGridColumn = LinearLayout(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                        orientation = LinearLayout.VERTICAL
                    }

                    iptvChannelScroll = ScrollView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            2.05f
                        )
                        isVerticalScrollBarEnabled = false
                        addView(iptvChannelGridColumn)
                    }

                    addView(iptvCategoryScroll)
                    addView(iptvChannelScroll)
                }

                addView(headerRow)
                addView(bodyRow)
            }
        }

        fun showIptvCategoryBrowser(
            visible: Boolean,
            allChannels: List<IptvChannel>,
            favoriteIds: Set<String>,
            hiddenCategories: Set<String>,
            currentChannelId: String
        ) {
            iptvBrowserContainer.visibility = if (visible) View.VISIBLE else View.GONE
            if (!visible) return
            kokpitDashboardContainer.visibility = View.GONE
            keyboardContainer.visibility = View.GONE

            cachedBrowserFavs = favoriteIds

            if (allChannels.isEmpty()) {
                iptvCategoryListColumn.removeAllViews()
                iptvChannelGridColumn.removeAllViews()
                iptvBrowserHeaderTitle.text = "📺 Henüz IPTV Listesi Eklenmedi"

                val emptyCard = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpToPx(18f), dpToPx(18f), dpToPx(18f), dpToPx(18f))
                    background = roundedBg("#162032", "#F59E0B", 14f)

                    val t1 = TextView(context).apply {
                        text = "📱 Telefonunuzdan M3U veya Xtream Listesi Ekleyin"
                        setTextColor(Color.parseColor("#FBBF24"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        typeface = Typeface.DEFAULT_BOLD
                    }
                    val t2 = TextView(context).apply {
                        text = "AutoKokpit içerisinde hiçbir hazır TV kanalı barındırmaz.\nTelefonunuzdaki AutoKokpit uygulamasından kendi M3U linkinizi veya Xtream hesabınızı eklediğinizde tüm kategoriler (Spor, Ulusal, Haber, Filmler, Diziler) anında burada listelenir."
                        setTextColor(Color.parseColor("#E2E8F0"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        setPadding(0, dpToPx(8f), 0, dpToPx(12f))
                    }
                    val ytBtn = createKokpitButton("▶️ Şimdi YouTube'u Aç", "#DC2626") {
                        hideKokpitOverlays()
                        callbacks.onSwitchToYouTube()
                    }
                    addView(t1)
                    addView(t2)
                    addView(ytBtn)
                }
                iptvChannelGridColumn.addView(emptyCard)
                return
            }

            val visibleChannels = allChannels.filter { it.group !in hiddenCategories }
            val grouped = visibleChannels.groupBy { it.group.ifBlank { "Genel" } }

            val categories = mutableListOf<Pair<String, List<IptvChannel>>>()
            val favList = allChannels.filter { it.id in favoriteIds }
            if (favList.isNotEmpty()) {
                categories.add("⭐ Favori Kanallar (${favList.size})" to favList)
            }
            for ((catName, list) in grouped) {
                categories.add("📺 $catName (${list.size})" to list)
            }

            if (categories.isEmpty()) return

            val currentCh = allChannels.find { it.id == currentChannelId }
            val defaultCatPair = categories.find {
                currentCh != null && it.first.contains(currentCh.group, ignoreCase = true)
            } ?: categories.first()

            if (selectedBrowserCategory.isEmpty() || categories.none { it.first == selectedBrowserCategory }) {
                selectedBrowserCategory = defaultCatPair.first
            }

            renderIptvCategoryAndChannelColumns(categories, currentChannelId)
        }

        private fun renderIptvCategoryAndChannelColumns(
            categories: List<Pair<String, List<IptvChannel>>>,
            currentChannelId: String
        ) {
            iptvCategoryListColumn.removeAllViews()
            iptvChannelGridColumn.removeAllViews()

            val activePair = categories.find { it.first == selectedBrowserCategory } ?: categories.first()
            iptvBrowserHeaderTitle.text = "📺 ${activePair.first}"

            for ((catTitle, _) in categories) {
                val isSelected = catTitle == activePair.first
                val catBtn = TextView(context).apply {
                    text = catTitle
                    setTextColor(if (isSelected) Color.BLACK else Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dpToPx(12f), dpToPx(11f), dpToPx(12f), dpToPx(11f))
                    background = roundedBg(
                        if (isSelected) "#F59E0B" else "#162032",
                        if (isSelected) "#FBBF24" else "#334155",
                        10f
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpToPx(6f) }

                    setOnClickListener {
                        selectedBrowserCategory = catTitle
                        renderIptvCategoryAndChannelColumns(categories, currentChannelId)
                        iptvChannelScroll.scrollTo(0, 0)
                    }
                }
                iptvCategoryListColumn.addView(catBtn)
            }

            val displayChannels = activePair.second.take(120)
            val rows = displayChannels.chunked(2)
            for (rowPair in rows) {
                val rowLayout = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpToPx(6f) }
                    orientation = LinearLayout.HORIZONTAL
                }

                for (ch in rowPair) {
                    val isPlaying = ch.id == currentChannelId
                    val isFav = ch.id in cachedBrowserFavs
                    val card = LinearLayout(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f
                        ).apply {
                            leftMargin = dpToPx(3f)
                            rightMargin = dpToPx(3f)
                        }
                        orientation = LinearLayout.VERTICAL
                        setPadding(dpToPx(12f), dpToPx(10f), dpToPx(12f), dpToPx(10f))
                        background = roundedBg(
                            if (isPlaying) "#2B2111" else "#151F30",
                            if (isPlaying) "#F59E0B" else "#334155",
                            10f
                        )
                        setOnClickListener {
                            hideKokpitOverlays()
                            callbacks.onSelectChannel(ch)
                        }

                        val titleTv = TextView(context).apply {
                            val prefix = when {
                                isPlaying -> "▶️ "
                                isFav -> "⭐ "
                                else -> "📺 "
                            }
                            text = "$prefix${ch.name}"
                            setTextColor(if (isPlaying) Color.parseColor("#FBBF24") else Color.WHITE)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                            typeface = Typeface.DEFAULT_BOLD
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }

                        val subTv = TextView(context).apply {
                            text = "${ch.group} • ${ch.categoryType.label}"
                            setTextColor(Color.parseColor("#94A3B8"))
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }

                        addView(titleTv)
                        addView(subTv)
                    }
                    rowLayout.addView(card)
                }

                if (rowPair.size == 1) {
                    rowLayout.addView(
                        View(context).apply {
                            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
                        }
                    )
                }

                iptvChannelGridColumn.addView(rowLayout)
            }
        }

        fun scrollIptvBrowserBy(dy: Int) {
            if (::iptvChannelScroll.isInitialized) {
                iptvChannelScroll.smoothScrollBy(0, dy)
            }
        }

        private fun buildKokpitDashboardOverlay(): LinearLayout {
            return LinearLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                orientation = LinearLayout.VERTICAL
                setPadding(dpToPx(14f), dpToPx(10f), dpToPx(14f), dpToPx(10f))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(currentTheme.bgTopHex, Color.parseColor("#0D1322"), currentTheme.bgBottomHex)
                )
                visibility = View.GONE

                val topRow = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        rightMargin = dpToPx(235f)
                    }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL

                    val brandTitle = TextView(context).apply {
                        text = "🏎️ AUTOKOKPİT v${BuildConfig.VERSION_NAME}"
                        setTextColor(currentTheme.accentHex)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                        typeface = Typeface.DEFAULT_BOLD
                    }

                    kokpitStatusChip = TextView(context).apply {
                        text = "🛡️ IPTV Hattı Güvende"
                        setTextColor(Color.parseColor("#4ADE80"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dpToPx(10f), dpToPx(4f), dpToPx(10f), dpToPx(4f))
                        background = roundedBg("#0F291E", "#22C55E", 16f)
                    }

                    kokpitNowPlayingLabel = TextView(context).apply {
                        text = "▶ Hazır"
                        setTextColor(Color.parseColor("#E2E8F0"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            leftMargin = dpToPx(10f)
                        }
                    }

                    addView(brandTitle)
                    addView(spacerWidth(10f))
                    addView(kokpitStatusChip)
                    addView(kokpitNowPlayingLabel)
                }

                val tabRow = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dpToPx(8f)
                        bottomMargin = dpToPx(6f)
                        rightMargin = dpToPx(235f)
                    }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL

                    val voiceBtn = createKokpitButton("🎙️ Sesli", "#0284C7") {
                        callbacks.onVoiceCommandRequested()
                    }
                    val dataSaverBtn = createKokpitButton("🍃 Kota Dostu", "#15803D") {
                        callbacks.onToggleDataSaver()
                    }
                    val mapSplitBtn = createKokpitButton("🗺️ Harita", "#0D9488") {
                        callbacks.onToggleSplitMap()
                    }
                    val kbBtn = createKokpitButton("⌨️ Klavye", "#4F46E5") {
                        toggleOnScreenKeyboard()
                    }
                    val tvTabBtn = createKokpitButton("📺 IPTV", "#D97706") {
                        callbacks.onSwitchToIptv()
                    }
                    val ytTabBtn = createKokpitButton("▶️ YouTube", "#DC2626") {
                        hideKokpitOverlays()
                        callbacks.onSwitchToYouTube()
                    }
                    val eqBtn = createKokpitButton("🎛️ EQ", "#7C3AED") {
                        callbacks.onCycleEqualizer()
                    }
                    val closeBtn = createKokpitButton("▶ Yayına Dön", "#334155") {
                        hideKokpitOverlays()
                    }
                    val exitBtn = createKokpitButton("✖ Çıkış", "#DC2626") {
                        callbacks.onExitCarApp()
                    }

                    addView(voiceBtn)
                    addView(spacerWidth(4f))
                    addView(dataSaverBtn)
                    addView(spacerWidth(4f))
                    addView(mapSplitBtn)
                    addView(spacerWidth(4f))
                    addView(kbBtn)
                    addView(spacerWidth(4f))
                    addView(tvTabBtn)
                    addView(spacerWidth(4f))
                    addView(ytTabBtn)
                    addView(spacerWidth(4f))
                    addView(eqBtn)
                    addView(spacerWidth(4f))
                    addView(closeBtn)
                    addView(spacerWidth(4f))
                    addView(exitBtn)
                }

                kokpitGridContainer = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    ).apply {
                        rightMargin = dpToPx(64f)
                    }
                    orientation = LinearLayout.VERTICAL
                }

                addView(topRow)
                addView(tabRow)
                addView(kokpitGridContainer)
            }
        }

        private fun buildTurkishKeyboardOverlay(): LinearLayout {
            return LinearLayout(context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.BOTTOM
                setBackgroundColor(Color.parseColor("#F0080C14"))
                setPadding(dpToPx(14f), dpToPx(64f), dpToPx(68f), dpToPx(10f))
                visibility = View.GONE

                val headerRow = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dpToPx(8f) }
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL

                    keyboardInputDisplay = TextView(context).apply {
                        text = "⌨️ Kanal, video veya gideceğiniz yeri yazın..."
                        setTextColor(Color.parseColor("#FBBF24"))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                        typeface = Typeface.DEFAULT_BOLD
                        setPadding(dpToPx(12f), dpToPx(9f), dpToPx(12f), dpToPx(9f))
                        background = roundedBg("#162032", "#F59E0B", 10f)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val nativeSearchBtn = createKokpitButton("🔍 Araç Klavyesi", "#0D9488") {
                        hideKokpitOverlays()
                        callbacks.onOpenNativeCarSearch()
                    }

                    val navMapBtn = createKokpitButton("🗺️ Harita", "#16A34A") {
                        val q = keyboardTextBuffer.trim()
                        if (q.isNotEmpty()) {
                            hideKokpitOverlays()
                            callbacks.onSearchMapNavigationSubmitted(q)
                        }
                    }

                    val searchTvBtn = createKokpitButton("📺 TV Ara", "#2563EB") {
                        val q = keyboardTextBuffer.trim()
                        if (q.isNotEmpty()) {
                            hideKokpitOverlays()
                            callbacks.onSearchIptvSubmitted(q)
                        }
                    }

                    val searchYtBtn = createKokpitButton("▶️ YT Ara", "#DC2626") {
                        val q = keyboardTextBuffer.trim()
                        if (q.isNotEmpty()) {
                            hideKokpitOverlays()
                            callbacks.onSearchYouTubeSubmitted(q)
                        }
                    }

                    val closeKbBtn = createKokpitButton("✖", "#475569") {
                        hideKokpitOverlays()
                    }

                    addView(keyboardInputDisplay)
                    addView(spacerWidth(4f))
                    addView(nativeSearchBtn)
                    addView(spacerWidth(4f))
                    addView(navMapBtn)
                    addView(spacerWidth(4f))
                    addView(searchTvBtn)
                    addView(spacerWidth(4f))
                    addView(searchYtBtn)
                    addView(spacerWidth(4f))
                    addView(closeKbBtn)
                }

                addView(headerRow)

                val rows = listOf(
                    listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
                    listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P", "Ğ", "Ü"),
                    listOf("A", "S", "D", "F", "G", "H", "J", "K", "L", "Ş", "İ"),
                    listOf("Z", "X", "C", "V", "B", "N", "M", "Ö", "Ç", "TEMİZLE", "⌫ SİL")
                )

                for (rowKeys in rows) {
                    val rowLayout = LinearLayout(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            dpToPx(44f)
                        ).apply { bottomMargin = dpToPx(5f) }
                        orientation = LinearLayout.HORIZONTAL
                    }
                    for (key in rowKeys) {
                        val weight = if (key.length > 1) 1.6f else 1f
                        val keyView = TextView(context).apply {
                            text = key
                            setTextColor(Color.WHITE)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                            typeface = Typeface.DEFAULT_BOLD
                            gravity = Gravity.CENTER
                            background = roundedBg(
                                if (key.length > 1) "#334155" else "#1E293B",
                                "#64748B",
                                8f
                            )
                            layoutParams = LinearLayout.LayoutParams(
                                0,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                weight
                            ).apply {
                                leftMargin = dpToPx(2f)
                                rightMargin = dpToPx(2f)
                            }
                            setOnClickListener {
                                when (key) {
                                    "⌫ SİL" -> {
                                        if (keyboardTextBuffer.isNotEmpty()) {
                                            keyboardTextBuffer = keyboardTextBuffer.dropLast(1)
                                        }
                                    }
                                    "TEMİZLE" -> keyboardTextBuffer = ""
                                    else -> keyboardTextBuffer += key
                                }
                                refreshKeyboardText()
                            }
                        }
                        rowLayout.addView(keyView)
                    }
                    addView(rowLayout)
                }

                val spaceRow = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dpToPx(44f)
                    )
                    orientation = LinearLayout.HORIZONTAL

                    val spaceBtn = TextView(context).apply {
                        text = "BOŞLUK"
                        setTextColor(Color.WHITE)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        background = roundedBg("#1E293B", "#94A3B8", 8f)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                        setOnClickListener {
                            keyboardTextBuffer += " "
                            refreshKeyboardText()
                        }
                    }
                    addView(spaceBtn)
                }
                addView(spaceRow)
            }
        }

        private fun refreshKeyboardText() {
            keyboardInputDisplay.text = if (keyboardTextBuffer.isEmpty()) {
                "⌨️ Kanal, video veya gideceğiniz yeri yazın..."
            } else {
                "✍️ $keyboardTextBuffer▋"
            }
        }

        fun refreshKokpitDashboard(
            visible: Boolean,
            quickChannels: List<IptvChannel>,
            shortcuts: List<WebShortcut>,
            nowPlayingText: String,
            isIptvLineActive: Boolean,
            eqPresetName: String
        ) {
            kokpitDashboardContainer.visibility = if (visible) View.VISIBLE else View.GONE
            if (!visible) return
            iptvBrowserContainer.visibility = View.GONE
            keyboardContainer.visibility = View.GONE

            kokpitNowPlayingLabel.text = "▶ $nowPlayingText  •  🎛️ EQ: $eqPresetName"
            kokpitStatusChip.text = if (isIptvLineActive) {
                "🟢 IPTV Hattı Açık (1 Bağlantı)"
            } else {
                "🛡️ IPTV Hattı Kapalı (Ban Koruması)"
            }

            kokpitGridContainer.removeAllViews()

            val items = mutableListOf<KokpitQuickItem>()
            if (quickChannels.isNotEmpty()) {
                quickChannels.take(4).forEach { ch ->
                    items.add(
                        KokpitQuickItem(
                            title = "📺 ${ch.name}",
                            subtitle = "${ch.group} • Canlı Yayın",
                            badge = "IPTV KANAL",
                            accentColorHex = "#F59E0B",
                            onClick = {
                                hideKokpitOverlays()
                                callbacks.onSelectChannel(ch)
                            }
                        )
                    )
                }
            } else {
                items.add(
                    KokpitQuickItem(
                        title = "➕ IPTV Listesi Ekleyin",
                        subtitle = "Telefondan M3U veya Xtream ekleyin",
                        badge = "IPTV KURULUM",
                        accentColorHex = "#F59E0B",
                        onClick = {
                            callbacks.onSwitchToIptv()
                        }
                    )
                )
                items.add(
                    KokpitQuickItem(
                        title = "🗺️ Bölünmüş Sesli Harita",
                        subtitle = "1/3 Navigasyon + 2/3 Video",
                        badge = "NAVİGASYON",
                        accentColorHex = "#22C55E",
                        onClick = {
                            hideKokpitOverlays()
                            callbacks.onToggleSplitMap()
                        }
                    )
                )
                items.add(
                    KokpitQuickItem(
                        title = "🎙️ Sesli Komutla Aç",
                        subtitle = "Mikrofona dokunup video/hedef söyleyin",
                        badge = "SESLİ ASİSTAN",
                        accentColorHex = "#38BDF8",
                        onClick = {
                            hideKokpitOverlays()
                            callbacks.onVoiceCommandRequested()
                        }
                    )
                )
                items.add(
                    KokpitQuickItem(
                        title = "🍃 Veri Tasarrufu Modu",
                        subtitle = "Mobil internet kotasını %75 korur",
                        badge = "KOTA DOSTU",
                        accentColorHex = "#10B981",
                        onClick = {
                            callbacks.onToggleDataSaver()
                        }
                    )
                )
            }

            shortcuts.take(4).forEach { s ->
                items.add(
                    KokpitQuickItem(
                        title = "🎬 ${s.title}",
                        subtitle = s.subtitle,
                        badge = "SİNEMA & YOUTUBE",
                        accentColorHex = "#EF4444",
                        onClick = {
                            hideKokpitOverlays()
                            callbacks.onSelectShortcut(s)
                        }
                    )
                )
            }

            val chunked = items.take(8).chunked(4)
            for (rowItems in chunked) {
                val row = LinearLayout(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0,
                        1f
                    ).apply { topMargin = dpToPx(6f) }
                    orientation = LinearLayout.HORIZONTAL
                }
                for (item in rowItems) {
                    val card = LinearLayout(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            1f
                        ).apply {
                            leftMargin = dpToPx(4f)
                            rightMargin = dpToPx(4f)
                        }
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dpToPx(14f), dpToPx(10f), dpToPx(14f), dpToPx(10f))
                        background = GradientDrawable(
                            GradientDrawable.Orientation.TL_BR,
                            intArrayOf(Color.parseColor("#1A2438"), Color.parseColor("#111827"))
                        ).apply {
                            cornerRadius = dpToPx(14f).toFloat()
                            setStroke(dpToPx(1.2f), Color.parseColor(item.accentColorHex))
                        }
                        setOnClickListener { item.onClick() }

                        val badgeTv = TextView(context).apply {
                            text = item.badge
                            setTextColor(Color.parseColor(item.accentColorHex))
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                            typeface = Typeface.DEFAULT_BOLD
                        }
                        val titleTv = TextView(context).apply {
                            text = item.title
                            setTextColor(Color.WHITE)
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                            typeface = Typeface.DEFAULT_BOLD
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            setPadding(0, dpToPx(3f), 0, dpToPx(2f))
                        }
                        val subTv = TextView(context).apply {
                            text = item.subtitle
                            setTextColor(Color.parseColor("#94A3B8"))
                            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }
                        addView(badgeTv)
                        addView(titleTv)
                        addView(subTv)
                    }
                    row.addView(card)
                }
                kokpitGridContainer.addView(row)
            }
        }

        fun setKeyboardVisible(visible: Boolean) {
            keyboardContainer.visibility = if (visible) View.VISIBLE else View.GONE
            if (visible) {
                kokpitDashboardContainer.visibility = View.GONE
                iptvBrowserContainer.visibility = View.GONE
                refreshKeyboardText()
            }
        }

        fun hideAllOverlays() {
            if (::kokpitDashboardContainer.isInitialized) {
                kokpitDashboardContainer.visibility = View.GONE
            }
            if (::iptvBrowserContainer.isInitialized) {
                iptvBrowserContainer.visibility = View.GONE
            }
            if (::keyboardContainer.isInitialized) {
                keyboardContainer.visibility = View.GONE
            }
        }

        fun applyThemeColors(theme: KokpitTheme) {
            if (::kokpitDashboardContainer.isInitialized) {
                kokpitDashboardContainer.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(theme.bgTopHex, Color.parseColor("#0D1322"), theme.bgBottomHex)
                )
            }
        }

        private fun createKokpitButton(label: String, bgHex: String, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                setPadding(dpToPx(10f), dpToPx(6f), dpToPx(10f), dpToPx(6f))
                background = roundedBg(bgHex, "#CBD5E1", 9f)
                setOnClickListener { onClick() }
            }
        }

        private fun roundedBg(fillHex: String, strokeHex: String, radiusDp: Float): GradientDrawable {
            return GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(radiusDp).toFloat()
                setColor(Color.parseColor(fillHex))
                setStroke(dpToPx(1f), Color.parseColor(strokeHex))
            }
        }

        private fun spacerWidth(dp: Float): View {
            return View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dpToPx(dp), 1)
            }
        }

        fun setMode(
            mode: PlaybackMode,
            player: Player,
            osdTitle: String,
            isIptvLineActive: Boolean
        ) {
            initialMode = mode
            exoPlayer = player
            when (mode) {
                PlaybackMode.IPTV -> {
                    webView.onPause()
                    webView.visibility = View.GONE
                    youtubeQuickToolbar.visibility = View.GONE
                    playerView.visibility = View.VISIBLE
                    playerView.player = null
                    playerView.player = player
                    idleMediaCardOverlay.visibility = if (!isIptvLineActive && !player.isPlaying && player.mediaItemCount == 0) View.VISIBLE else View.GONE
                }

                PlaybackMode.YOUTUBE, PlaybackMode.WEB -> {
                    playerView.player = null
                    playerView.visibility = View.GONE
                    idleMediaCardOverlay.visibility = View.GONE
                    webView.visibility = View.VISIBLE
                    youtubeQuickToolbar.visibility = View.VISIBLE
                    webView.onResume()
                }
            }
            showOsd(osdTitle)
        }

        fun onSurfaceTemporarilyDetached() {
            if (initialMode == PlaybackMode.YOUTUBE || initialMode == PlaybackMode.WEB) {
                webView.onResume()
                mainHandler.postDelayed({ ensureWebVideoAliveAndPlaying() }, 350)
            }
        }

        fun onSurfaceRestored(mode: PlaybackMode, player: Player) {
            initialMode = mode
            exoPlayer = player
            when (mode) {
                PlaybackMode.IPTV -> {
                    webView.visibility = View.GONE
                    youtubeQuickToolbar.visibility = View.GONE
                    playerView.visibility = View.VISIBLE
                    playerView.player = null
                    playerView.player = player
                    if (!player.isPlaying && player.mediaItemCount > 0) {
                        player.playWhenReady = true
                        player.play()
                        showOsd("📺 Yayın Kaldığı Yerden Devam Ediyor")
                    }
                }

                PlaybackMode.YOUTUBE, PlaybackMode.WEB -> {
                    playerView.visibility = View.GONE
                    webView.visibility = View.VISIBLE
                    youtubeQuickToolbar.visibility = View.VISIBLE
                    webView.onResume()
                    ensureWebVideoAliveAndPlaying()
                    showOsd("▶️ Video Kaldığı Yerden Devam Ediyor")
                }
            }
        }

        private fun ensureWebVideoAliveAndPlaying() {
            val js = """
                (function() {
                    try {
                        Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
                        Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                        document.dispatchEvent(new Event('visibilitychange'));
                    } catch(e) {}
                    var v = document.querySelector('video');
                    if (v) {
                        v.style.visibility = 'visible';
                        v.style.opacity = '1';
                        v.style.display = 'block';
                        if (v.paused && !v.ended) {
                            v.play().catch(function(){});
                        }
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }

        fun loadUrl(url: String) {
            webView.loadUrl(url)
            showOsd("🌐 Yükleniyor: $url")
        }

        fun reloadWeb() {
            webView.reload()
            showOsd("🔄 Sayfa Yenileniyor")
        }

        fun navigateBackOrExitFullscreen() {
            if (webSizeModeIndex != 3) {
                webSizeModeIndex = 3
                applyWebSizeMode(webSizeModeIndex)
                return
            }
            if (webView.canGoBack()) {
                webView.goBack()
                showOsd("⬅️ Önceki Sayfa")
            } else {
                showOsd("⬅️ İlk Sayfadasınız")
            }
        }

        fun toggleWebPlayPause() {
            val js = """
                (function() {
                    var v = document.querySelector('video');
                    if (v) {
                        if (v.paused) { v.play(); return 'PLAYING'; }
                        else { v.pause(); return 'PAUSED'; }
                    }
                    return 'NO_VIDEO';
                })();
            """.trimIndent()
            webView.evaluateJavascript(js) { res ->
                when {
                    res?.contains("PLAYING") == true -> showOsd("▶️ Oynatılıyor")
                    res?.contains("PAUSED") == true -> showOsd("⏸ Duraklatıldı")
                }
            }
        }

        fun toggleWebFullscreen() {
            webSizeModeIndex = (webSizeModeIndex + 1) % 4
            applyWebSizeMode(webSizeModeIndex)
        }

        private fun applyWebSizeMode(modeIndex: Int) {
            val modeLabel = when (modeIndex) {
                0 -> "📐 %88 Güvenli Tam Ekran (Ayarlar Görünür)"
                1 -> "📐 %75 Oransal Görünüm"
                2 -> "⛶ %100 Tam Ekran"
                else -> "📱 Normal YouTube Görünümü"
            }

            val cssContent = when (modeIndex) {
                0 -> """
                    ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-WatchMetadataRenderer, ytm-pivot-bar-renderer { display: none !important; }
                    #player-container-id, .player-container, ytm-player {
                        position: fixed !important;
                        top: 46px !important;
                        left: 10px !important;
                        right: 64px !important;
                        bottom: 8px !important;
                        width: calc(100vw - 74px) !important;
                        height: calc(100vh - 54px) !important;
                        z-index: 99999 !important;
                        background: #000 !important;
                    }
                    #movie_player, .html5-video-player, .html5-video-container, video.html5-main-video, video {
                        width: 100% !important;
                        height: 100% !important;
                        left: 0 !important;
                        top: 0 !important;
                        object-fit: contain !important;
                        display: block !important;
                        visibility: visible !important;
                        opacity: 1 !important;
                    }
                """.trimIndent()

                1 -> """
                    ytm-mobile-topbar-renderer, .mobile-topbar-header { display: none !important; }
                    #player-container-id, .player-container, ytm-player {
                        position: fixed !important;
                        top: 11vh !important;
                        left: 10vw !important;
                        width: 76vw !important;
                        height: 78vh !important;
                        z-index: 99999 !important;
                        background: #000 !important;
                        border: 2px solid #F59E0B !important;
                        border-radius: 12px !important;
                        overflow: hidden !important;
                    }
                    #movie_player, .html5-video-player, .html5-video-container, video.html5-main-video, video {
                        width: 100% !important;
                        height: 100% !important;
                        left: 0 !important;
                        top: 0 !important;
                        object-fit: contain !important;
                        display: block !important;
                        visibility: visible !important;
                        opacity: 1 !important;
                    }
                """.trimIndent()

                2 -> """
                    ytm-mobile-topbar-renderer, .mobile-topbar-header, ytm-WatchMetadataRenderer, ytm-pivot-bar-renderer { display: none !important; }
                    #player-container-id, .player-container, ytm-player {
                        position: fixed !important;
                        top: 0 !important;
                        left: 0 !important;
                        width: 100vw !important;
                        height: 100vh !important;
                        z-index: 99999 !important;
                        background: #000 !important;
                    }
                    #movie_player, .html5-video-player, .html5-video-container, video.html5-main-video, video {
                        width: 100% !important;
                        height: 100% !important;
                        left: 0 !important;
                        top: 0 !important;
                        object-fit: contain !important;
                        display: block !important;
                        visibility: visible !important;
                        opacity: 1 !important;
                    }
                """.trimIndent()

                else -> ""
            }

            val escapedCss = cssContent.replace("\n", " ").replace("'", "\\'")
            val js = """
                (function() {
                    if (document.fullscreenElement) {
                        try { document.exitFullscreen(); } catch(e) {}
                    }
                    window.__autoKokpitTargetSizeCss = '$escapedCss';
                    window.__autoKokpitSizeMode = $modeIndex;
                    var isWatchPage = location.pathname.indexOf('/watch') !== -1 || location.pathname.indexOf('/shorts') !== -1;
                    var v = document.querySelector('video');
                    var hasActiveVideo = v && (isWatchPage || v.readyState > 0 || v.currentSrc);

                    var styleEl = document.getElementById('autokokpit-size-style');
                    if (!styleEl) {
                        styleEl = document.createElement('style');
                        styleEl.id = 'autokokpit-size-style';
                        document.head.appendChild(styleEl);
                    }
                    if ($modeIndex !== 3 && !hasActiveVideo) {
                        styleEl.innerHTML = '';
                        return 'WAIT_FOR_VIDEO';
                    }
                    styleEl.innerHTML = '$escapedCss';
                    window.dispatchEvent(new Event('resize'));
                    if (v) {
                        v.style.visibility = 'visible';
                        v.style.opacity = '1';
                        v.style.display = 'block';
                        if (v.paused && !v.ended) { v.play().catch(function(){}); }
                    }
                    return 'APPLIED';
                })();
            """.trimIndent()

            webView.evaluateJavascript(js) { res ->
                if (res?.contains("WAIT_FOR_VIDEO") == true) {
                    showOsd("$modeLabel (Video açıldığında otomatik uygulanacak)")
                } else {
                    showOsd(modeLabel)
                }
            }
        }

        fun applyWebDataSaverQuality(enabled: Boolean) {
            val targetQuality = if (enabled) 360 else 1080
            val targetCode = if (enabled) "medium" else "hd1080"
            val js = """
                (function() {
                    window.__autoKokpitDataSaver = $enabled;
                    try {
                        var now = Date.now();
                        localStorage.setItem('yt-player-quality', JSON.stringify({
                            data: JSON.stringify({quality: $targetQuality, previousQuality: $targetQuality}),
                            expiration: now + 86400000 * 30,
                            creation: now
                        }));
                    } catch(e) {}
                    var mp = document.getElementById('movie_player');
                    if (mp) {
                        if (mp.setPlaybackQualityRange) mp.setPlaybackQualityRange('$targetCode', '$targetCode');
                        if (mp.setPlaybackQuality) mp.setPlaybackQuality('$targetCode');
                    }
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
            showOsd(
                if (enabled) "🍃 Veri Tasarrufu AÇIK (360p/480p • %75 Daha Az Kota)"
                else "🎬 Tam Kalite (HD) Modu Aktif"
            )
        }

        fun cyclePlaybackSpeed() {
            currentSpeedIndex = (currentSpeedIndex + 1) % speedSteps.size
            val targetSpeed = speedSteps[currentSpeedIndex]
            val js = """
                (function() {
                    var v = document.querySelector('video');
                    if (v) {
                        v.playbackRate = $targetSpeed;
                        return 'SPEED:' + v.playbackRate;
                    }
                    return 'NO_VIDEO';
                })();
            """.trimIndent()
            webView.evaluateJavascript(js) {
                showOsd("⚡ Video Hızı: ${targetSpeed}x")
            }
        }

        fun openYouTubeSettingsMenu() {
            val js = """
                (function() {
                    var player = document.querySelector('#movie_player, #player-container-id, .html5-video-player');
                    if (player) {
                        player.dispatchEvent(new TouchEvent('touchstart', {bubbles: true}));
                        player.dispatchEvent(new TouchEvent('touchend', {bubbles: true}));
                        player.click();
                    }
                    setTimeout(function() {
                        var gear = document.querySelector(
                            'button.ytm-settings-button, ' +
                            'button[aria-label*="Ayarlar"], ' +
                            'button[aria-label*="Settings"], ' +
                            'button[aria-label*="Oynatma ayarları"], ' +
                            '.ytp-settings-button, ' +
                            'ytm-custom-control button:last-child'
                        );
                        if (gear) { gear.click(); }
                    }, 220);
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
            showOsd("⚙️ Video Ayarları / Kalite Menüsü Açıldı")
        }

        fun seekVideoBy(deltaSeconds: Int) {
            if (initialMode == PlaybackMode.IPTV) {
                if (exoPlayer.isCurrentMediaItemSeekable) {
                    val newPos = (exoPlayer.currentPosition + deltaSeconds * 1000L)
                        .coerceIn(0L, exoPlayer.duration.coerceAtLeast(1000L))
                    exoPlayer.seekTo(newPos)
                    val curMin = (newPos / 1000) / 60
                    val curSec = (newPos / 1000) % 60
                    val sign = if (deltaSeconds >= 0) "+$deltaSeconds" else "$deltaSeconds"
                    showOsd("🎬 $sign sn (%02d:%02d)".format(curMin, curSec))
                    return
                }
            }
            val js = """
                (function() {
                    var v = document.querySelector('video');
                    if (v && !isNaN(v.duration)) {
                        var target = Math.max(0, Math.min(v.duration, v.currentTime + ($deltaSeconds)));
                        v.currentTime = target;
                        var curMin = Math.floor(target / 60);
                        var curSec = Math.floor(target % 60);
                        var totMin = Math.floor(v.duration / 60);
                        var totSec = Math.floor(v.duration % 60);
                        return curMin + ':' + (curSec < 10 ? '0' : '') + curSec + ' / ' +
                               totMin + ':' + (totSec < 10 ? '0' : '') + totSec;
                    }
                    return 'NO_VIDEO';
                })();
            """.trimIndent()
            webView.evaluateJavascript(js) { res ->
                val clean = res?.replace("\"", "") ?: ""
                val sign = if (deltaSeconds >= 0) "+$deltaSeconds" else "$deltaSeconds"
                if (clean.isNotBlank() && clean != "NO_VIDEO" && clean != "null") {
                    showOsd("⏩ $sign sn ($clean)")
                } else {
                    showOsd("⏩ $sign saniye")
                }
            }
        }

        fun cycleResizeMode() {
            currentResizeIndex = (currentResizeIndex + 1) % resizeModes.size
            val (mode, label) = resizeModes[currentResizeIndex]
            playerView.resizeMode = mode
            showOsd("📐 Ekran Oranı: $label")
        }

        fun updateCursorPosition(x: Float, y: Float) {
            val half = dpToPx(10f)
            cursorView.translationX = x - half
            cursorView.translationY = y - half
            cursorView.alpha = 1f
            mainHandler.removeCallbacks(hideCursorRunnable)
            mainHandler.postDelayed(hideCursorRunnable, 3500)
        }

        private fun performDirectViewClickAt(parent: View, screenX: Float, screenY: Float): Boolean {
            if (parent.visibility != View.VISIBLE || !parent.isShown) return false

            val rootLoc = IntArray(2)
            rootContainer.getLocationOnScreen(rootLoc)
            val loc = IntArray(2)
            parent.getLocationOnScreen(loc)
            val left = (loc[0] - rootLoc[0]).toFloat()
            val top = (loc[1] - rootLoc[1]).toFloat()
            val right = left + parent.width
            val bottom = top + parent.height

            if (screenX < left || screenX > right || screenY < top || screenY > bottom) {
                return false
            }

            if (parent is ViewGroup && parent !is WebView) {
                for (i in parent.childCount - 1 downTo 0) {
                    val child = parent.getChildAt(i)
                    if (performDirectViewClickAt(child, screenX, screenY)) {
                        return true
                    }
                }
            }

            if (parent.isEnabled && parent.hasOnClickListeners()) {
                parent.alpha = 0.45f
                parent.animate().alpha(1f).setDuration(110).start()
                parent.performClick()
                return true
            }
            return false
        }

        fun dispatchTap(x: Float, y: Float) {
            if (keyboardContainer.visibility == View.VISIBLE) {
                performDirectViewClickAt(keyboardContainer, x, y)
                return
            }
            if (iptvBrowserContainer.visibility == View.VISIBLE) {
                performDirectViewClickAt(iptvBrowserContainer, x, y)
                return
            }
            if (kokpitDashboardContainer.visibility == View.VISIBLE) {
                performDirectViewClickAt(kokpitDashboardContainer, x, y)
                return
            }
            if (youtubeQuickToolbar.visibility == View.VISIBLE &&
                performDirectViewClickAt(youtubeQuickToolbar, x, y)
            ) {
                return
            }
            if (coolwalkDockContainer.visibility == View.VISIBLE &&
                performDirectViewClickAt(coolwalkDockContainer, x, y)
            ) {
                return
            }
            if (idleMediaCardOverlay.visibility == View.VISIBLE &&
                performDirectViewClickAt(idleMediaCardOverlay, x, y)
            ) {
                return
            }
            if (mapPaneContainer.visibility == View.VISIBLE &&
                (performDirectViewClickAt(mapHudHeader, x, y) || performDirectViewClickAt(mapBottomBar, x, y))
            ) {
                return
            }

            if (initialMode != PlaybackMode.YOUTUBE && initialMode != PlaybackMode.WEB) {
                return
            }

            val rootLoc = IntArray(2)
            rootContainer.getLocationOnScreen(rootLoc)
            val mediaLoc = IntArray(2)
            mediaPaneContainer.getLocationOnScreen(mediaLoc)
            val mediaLeft = (mediaLoc[0] - rootLoc[0]).toFloat()
            val mediaTop = (mediaLoc[1] - rootLoc[1]).toFloat()
            val mediaW = mediaPaneContainer.width.coerceAtLeast(1).toFloat()
            val mediaH = mediaPaneContainer.height.coerceAtLeast(1).toFloat()
            if (x < mediaLeft || x > mediaLeft + mediaW || y < mediaTop || y > mediaTop + mediaH) {
                return
            }
            val localX = (x - mediaLeft).coerceIn(0f, mediaW)
            val localY = (y - mediaTop).coerceIn(0f, mediaH)
            val w = webView.width.coerceAtLeast(1)
            val h = webView.height.coerceAtLeast(1)
            val normX = (localX / w.toFloat()).coerceIn(0f, 1f)
            val normY = (localY / h.toFloat()).coerceIn(0f, 1f)

            val seekCheckJs = """
                (function() {
                    var v = document.querySelector('video');
                    if (!v || isNaN(v.duration) || v.duration <= 0) return 'PASS';
                    var cx = window.innerWidth * $normX;
                    var cy = window.innerHeight * $normY;

                    var customBar = document.getElementById('autokokpit-seekbar-wrap');
                    if (customBar) {
                        var cr = customBar.getBoundingClientRect();
                        if (cr.width > 40 && cy >= (cr.top - 22) && cy <= (cr.bottom + 22) && cx >= cr.left && cx <= cr.right) {
                            var ratio = Math.max(0, Math.min(1, (cx - cr.left) / cr.width));
                            v.currentTime = ratio * v.duration;
                            var fill = document.getElementById('autokokpit-seekbar-fill');
                            if (fill) fill.style.width = (ratio * 100) + '%';
                            var curMin = Math.floor(v.currentTime / 60);
                            var curSec = Math.floor(v.currentTime % 60);
                            var totMin = Math.floor(v.duration / 60);
                            var totSec = Math.floor(v.duration % 60);
                            return 'SEEKED:' + curMin + ':' + (curSec < 10 ? '0' : '') + curSec + ' / ' +
                                   totMin + ':' + (totSec < 10 ? '0' : '') + totSec;
                        }
                    }

                    var bars = document.querySelectorAll(
                        '.ytm-progress-bar, .progress-bar-line, .progress-bar-background, ' +
                        'div[role="slider"], .ytp-progress-bar, .ytp-progress-bar-container'
                    );
                    for (var i = 0; i < bars.length; i++) {
                        var r = bars[i].getBoundingClientRect();
                        if (r.width > 60 && cy >= (r.top - 28) && cy <= (r.bottom + 28) && cx >= r.left && cx <= r.right) {
                            var ratio2 = Math.max(0, Math.min(1, (cx - r.left) / r.width));
                            v.currentTime = ratio2 * v.duration;
                            var curMin2 = Math.floor(v.currentTime / 60);
                            var curSec2 = Math.floor(v.currentTime % 60);
                            var totMin2 = Math.floor(v.duration / 60);
                            var totSec2 = Math.floor(v.duration % 60);
                            return 'SEEKED:' + curMin2 + ':' + (curSec2 < 10 ? '0' : '') + curSec2 + ' / ' +
                                   totMin2 + ':' + (totSec2 < 10 ? '0' : '') + totSec2;
                        }
                    }
                    return 'PASS';
                })();
            """.trimIndent()

            webView.evaluateJavascript(seekCheckJs) { result ->
                val clean = result?.replace("\"", "") ?: "PASS"
                if (clean.startsWith("SEEKED:")) {
                    showOsd("🎯 ${clean.removePrefix("SEEKED:")}")
                } else {
                    val now = SystemClock.uptimeMillis()
                    val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, localX, localY, 0)
                    val up = MotionEvent.obtain(now, now + 45, MotionEvent.ACTION_UP, localX, localY, 0)
                    webView.dispatchTouchEvent(down)
                    webView.dispatchTouchEvent(up)
                    down.recycle()
                    up.recycle()
                }
            }
        }

        fun scrollWebBy(dx: Int, dy: Int) {
            val js = "window.scrollBy($dx, $dy);"
            webView.evaluateJavascript(js, null)
        }

        private fun checkAndInjectSponsorBlock(url: String) {
            val videoId = extractYouTubeVideoId(url) ?: return
            if (videoId == lastLoadedVideoId) return
            lastLoadedVideoId = videoId

            Thread {
                runCatching {
                    val apiUrl = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=[\"sponsor\",\"selfpromo\",\"interaction\"]"
                    val req = Request.Builder().url(apiUrl).build()
                    sponsorHttpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val body = resp.body?.string().orEmpty()
                        val arr = JSONArray(body)
                        if (arr.length() == 0) return@use

                        val segmentsJsArray = StringBuilder("[")
                        for (i in 0 until arr.length()) {
                            val seg = arr.getJSONObject(i).getJSONArray("segment")
                            if (i > 0) segmentsJsArray.append(",")
                            segmentsJsArray.append("[${seg.getDouble(0)},${seg.getDouble(1)}]")
                        }
                        segmentsJsArray.append("]")

                        mainHandler.post {
                            val js = """
                                window.__autoKokpitSponsorSegments = $segmentsJsArray;
                            """.trimIndent()
                            webView.evaluateJavascript(js, null)
                            showOsd("🛡️ SponsorBlock: ${arr.length()} sponsor bölümü otomatik atlanacak")
                        }
                    }
                }
            }.start()
        }

        private fun extractYouTubeVideoId(url: String): String? {
            val regex = Regex("(?:v=|/shorts/|youtu\\.be/)([a-zA-Z0-9_-]{11})")
            return regex.find(url)?.groupValues?.getOrNull(1)
        }

        private fun injectYouTubeCarEnhancer() {
            val isSaver = dataSaverEnabled
            val js = """
                (function() {
                    window.__autoKokpitDataSaver = $isSaver;
                    if ($isSaver) {
                        try {
                            var now = Date.now();
                            localStorage.setItem('yt-player-quality', JSON.stringify({
                                data: JSON.stringify({quality: 360, previousQuality: 360}),
                                expiration: now + 86400000 * 30,
                                creation: now
                            }));
                        } catch(e) {}
                    }

                    if (window.__autoKokpitEnhanced) return;
                    window.__autoKokpitEnhanced = true;

                    try {
                        Object.defineProperty(document, 'hidden', { get: function() { return false; }, configurable: true });
                        Object.defineProperty(document, 'visibilityState', { get: function() { return 'visible'; }, configurable: true });
                    } catch(e) {}

                    document.addEventListener('click', function(ev) {
                        var t = ev.target;
                        while (t && t !== document.body) {
                            var tag = (t.tagName || '').toLowerCase();
                            var aria = ((t.getAttribute && t.getAttribute('aria-label')) || '').toLowerCase();
                            var cls = (t.className || '').toString().toLowerCase();
                            if (tag === 'input' || tag === 'textarea' ||
                                aria.indexOf('ara') !== -1 || aria.indexOf('search') !== -1 ||
                                (cls.indexOf('topbar-menu-button-avatar-button') === -1 && cls.indexOf('search') !== -1)) {
                                if (window.AutoKokpitBridge && window.AutoKokpitBridge.openSearchKeyboard) {
                                    window.AutoKokpitBridge.openSearchKeyboard();
                                }
                                break;
                            }
                            t = t.parentElement;
                        }
                    }, true);

                    setInterval(function() {
                        var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button');
                        if (skipBtn) { skipBtn.click(); }
                        var adShowing = document.querySelector('.ad-showing video');
                        if (adShowing && !isNaN(adShowing.duration) && adShowing.duration > 0) {
                            adShowing.currentTime = adShowing.duration;
                        }
                        var promoDismiss = document.querySelector('ytm-mealbar-promo-renderer button, .ytp-ad-overlay-close-button');
                        if (promoDismiss) { promoDismiss.click(); }

                        var isWatchPage = location.pathname.indexOf('/watch') !== -1 || location.pathname.indexOf('/shorts') !== -1;
                        var styleEl = document.getElementById('autokokpit-size-style');
                        if (!isWatchPage && styleEl && styleEl.innerHTML !== '') {
                            styleEl.innerHTML = '';
                        } else if (isWatchPage && window.__autoKokpitTargetSizeCss && styleEl && styleEl.innerHTML === '') {
                            styleEl.innerHTML = window.__autoKokpitTargetSizeCss;
                        }

                        if (window.__autoKokpitDataSaver) {
                            var mp = document.getElementById('movie_player');
                            if (mp && mp.setPlaybackQualityRange) {
                                mp.setPlaybackQualityRange('small', 'medium');
                            }
                        }

                        var v = document.querySelector('video');
                        if (!v) return;

                        var segs = window.__autoKokpitSponsorSegments;
                        if (segs && segs.length) {
                            for (var i = 0; i < segs.length; i++) {
                                var start = segs[i][0];
                                var end = segs[i][1];
                                if (v.currentTime >= start && v.currentTime < end - 0.5) {
                                    v.currentTime = end;
                                    break;
                                }
                            }
                        }

                        if (!isNaN(v.duration) && v.duration > 0) {
                            var wrap = document.getElementById('autokokpit-seekbar-wrap');
                            var playerBox = document.querySelector('#player-container-id, .player-container, ytm-player, #movie_player');
                            if (!wrap && playerBox) {
                                wrap = document.createElement('div');
                                wrap.id = 'autokokpit-seekbar-wrap';
                                wrap.style.cssText = 'position:absolute;left:0;right:0;bottom:0;height:22px;background:rgba(0,0,0,0.55);z-index:99999;display:flex;align-items:center;padding:0 10px;box-sizing:border-box;cursor:pointer;';
                                var track = document.createElement('div');
                                track.style.cssText = 'width:100%;height:7px;background:rgba(255,255,255,0.35);border-radius:4px;overflow:hidden;position:relative;';
                                var fill = document.createElement('div');
                                fill.id = 'autokokpit-seekbar-fill';
                                fill.style.cssText = 'width:0%;height:100%;background:#F59E0B;border-radius:4px;';
                                var timeTxt = document.createElement('span');
                                timeTxt.id = 'autokokpit-seekbar-time';
                                timeTxt.style.cssText = 'color:#fff;font-size:11px;font-weight:bold;margin-left:8px;white-space:nowrap;text-shadow:0 1px 2px #000;';
                                track.appendChild(fill);
                                wrap.appendChild(track);
                                wrap.appendChild(timeTxt);
                                wrap.addEventListener('click', function(ev) {
                                    ev.stopPropagation();
                                    var r = track.getBoundingClientRect();
                                    if (r.width > 10 && !isNaN(v.duration)) {
                                        var ratio = Math.max(0, Math.min(1, (ev.clientX - r.left) / r.width));
                                        v.currentTime = ratio * v.duration;
                                    }
                                }, true);
                                playerBox.appendChild(wrap);
                            }
                            var fillEl = document.getElementById('autokokpit-seekbar-fill');
                            var timeEl = document.getElementById('autokokpit-seekbar-time');
                            if (fillEl) {
                                fillEl.style.width = ((v.currentTime / v.duration) * 100).toFixed(1) + '%';
                            }
                            if (timeEl) {
                                var cm = Math.floor(v.currentTime / 60);
                                var cs = Math.floor(v.currentTime % 60);
                                var tm = Math.floor(v.duration / 60);
                                var ts = Math.floor(v.duration % 60);
                                timeEl.textContent = cm + ':' + (cs < 10 ? '0' : '') + cs + ' / ' + tm + ':' + (ts < 10 ? '0' : '') + ts;
                            }
                        }
                    }, 900);
                })();
            """.trimIndent()
            webView.evaluateJavascript(js, null)
        }

        fun showOsd(text: String) {
            if (!::osdBanner.isInitialized) return
            osdBanner.text = text
            osdBanner.animate().alpha(1f).setDuration(150).start()
            mainHandler.removeCallbacks(hideOsdRunnable)
            mainHandler.postDelayed(hideOsdRunnable, 3500)
        }

        private fun dpToPx(dp: Float): Int {
            return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp,
                context.resources.displayMetrics
            ).roundToInt()
        }
    }
}
