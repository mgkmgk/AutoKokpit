package com.autokokpit.player.player

import android.content.Context
import android.net.Uri
import android.view.Surface
import android.webkit.CookieManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import com.autokokpit.player.data.DefaultKokpitCatalog
import com.autokokpit.player.data.IptvChannel
import com.autokokpit.player.data.KokpitRepository
import com.autokokpit.player.data.KokpitTheme
import com.autokokpit.player.data.ParkedLocation
import com.autokokpit.player.data.PlaybackMode
import com.autokokpit.player.data.WebShortcut
import com.autokokpit.player.data.XtreamCredentials
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(UnstableApi::class)
class AutoKokpitController private constructor(context: Context) : KokpitOverlayCallbacks {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val repository = KokpitRepository(appContext)
    private val surfaceRenderer = CarSurfaceRenderer(appContext)
    val assistantManager = KokpitAssistantManager(appContext, repository, scope)

    private var surfaceDetachSafetyJob: Job? = null
    private var mediaSession: MediaSession? = null
    private var hasGreetedThisSession = false

    private val _channels = MutableStateFlow<List<IptvChannel>>(emptyList())
    val channels: StateFlow<List<IptvChannel>> = _channels.asStateFlow()

    private val _webShortcuts = MutableStateFlow(repository.getCustomShortcuts())
    val webShortcuts: StateFlow<List<WebShortcut>> = _webShortcuts.asStateFlow()

    private val _favoriteIds = MutableStateFlow(repository.getFavoriteIds())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _hiddenCategories = MutableStateFlow(repository.getHiddenCategories())
    val hiddenCategories: StateFlow<Set<String>> = _hiddenCategories.asStateFlow()

    private val _currentChannel = MutableStateFlow(DefaultKokpitCatalog.emptyPlaceholderChannel)
    val currentChannel: StateFlow<IptvChannel> = _currentChannel.asStateFlow()

    private val _playbackMode = MutableStateFlow(PlaybackMode.YOUTUBE)
    val playbackMode: StateFlow<PlaybackMode> = _playbackMode.asStateFlow()

    private val _currentYouTubeUrl = MutableStateFlow(repository.getLastYouTubeUrl())
    val currentYouTubeUrl: StateFlow<String> = _currentYouTubeUrl.asStateFlow()

    private val _isYouTubeSignedIn = MutableStateFlow(hasYouTubeLoginCookies())
    val isYouTubeSignedIn: StateFlow<Boolean> = _isYouTubeSignedIn.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isIptvLineActive = MutableStateFlow(false)
    val isIptvLineActive: StateFlow<Boolean> = _isIptvLineActive.asStateFlow()

    private val _isCarConnected = MutableStateFlow(false)
    val isCarConnected: StateFlow<Boolean> = _isCarConnected.asStateFlow()

    private val _kokpitTheme = MutableStateFlow(repository.getKokpitTheme())
    val kokpitTheme: StateFlow<KokpitTheme> = _kokpitTheme.asStateFlow()

    private val _sponsorBlockEnabled = MutableStateFlow(repository.isSponsorBlockEnabled())
    val sponsorBlockEnabled: StateFlow<Boolean> = _sponsorBlockEnabled.asStateFlow()

    private val _dataSaverEnabled = MutableStateFlow(repository.isDataSaverEnabled())
    val dataSaverEnabled: StateFlow<Boolean> = _dataSaverEnabled.asStateFlow()

    private val _parkedLocation = MutableStateFlow(repository.getParkedLocation())
    val parkedLocation: StateFlow<ParkedLocation?> = _parkedLocation.asStateFlow()

    private val _voiceAssistantLog = MutableStateFlow("Sesli komut için 🎙️ Mikrofona dokunun")
    val voiceAssistantLog: StateFlow<String> = _voiceAssistantLog.asStateFlow()

    private val _statusMessage = MutableStateFlow("AutoKokpit hazırlanıyor...")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private var onCarUiInvalidate: (() -> Unit)? = null
    private var onCarSearchScreenOpen: ((String) -> Unit)? = null
    private var onRequestCarPermissions: (() -> Unit)? = null
    private var onCarMapSwitchRequested: (() -> Unit)? = null
    private var onCarAppFinishRequested: (() -> Unit)? = null
    private var keepAliveInBackgroundForMaps: Boolean = false

    val exoPlayer: ExoPlayer = createExoPlayer()

    init {
        surfaceRenderer.currentTheme = _kokpitTheme.value
        surfaceRenderer.sponsorBlockEnabled = _sponsorBlockEnabled.value
        surfaceRenderer.dataSaverEnabled = _dataSaverEnabled.value
        applyExoPlayerDataSaver(_dataSaverEnabled.value)
        setupSteeringWheelMediaSession()

        assistantManager.onGpsUpdateForMap = { lat, lon, bearing, topHud, subHud ->
            surfaceRenderer.updateLiveGpsOnMap(lat, lon, bearing, topHud, subHud)
        }

        // Tek-cihaz (1-connection) IPTV ban koruması: Açılışta sunucuya otomatik bağlanılmaz!
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                repository.loadInitialChannels()
            }
            _channels.value = loaded
            if (loaded.isNotEmpty()) {
                val lastId = repository.getLastChannelId()
                val savedChannel = if (lastId != null) loaded.find { it.id == lastId } else null
                _currentChannel.value = savedChannel ?: loaded.first()
                _playbackMode.value = PlaybackMode.IPTV
                _statusMessage.value = "Hazır • ${loaded.size} kanal yüklü • 🛡️ IPTV hattı kapalı (Güvende)"
            } else {
                _currentChannel.value = DefaultKokpitCatalog.emptyPlaceholderChannel
                _playbackMode.value = PlaybackMode.YOUTUBE
                _statusMessage.value = "Hazır • Kendi M3U veya Xtream IPTV listenizi ekleyebilirsiniz"
            }
            if (_isCarConnected.value) {
                surfaceRenderer.updateIdleMediaSummary(currentNowPlayingSummary(), exoPlayer.isPlaying)
                refreshKokpitOverlayIfVisible()
            }
            onCarUiInvalidate?.invoke()
        }
    }

    private fun createExoPlayer(): ExoPlayer {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 15) ExoPlayerLib/2.19.1")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        val mediaSourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(appContext, httpFactory)
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                        _isPlaying.value = isPlayingNow
                        _isIptvLineActive.value = isPlayingNow && _playbackMode.value == PlaybackMode.IPTV
                        onCarUiInvalidate?.invoke()
                    }

                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        assistantManager.attachAudioSession(audioSessionId)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        val msg = "Yayın hatası (${error.errorCodeName})"
                        _statusMessage.value = msg
                        surfaceRenderer.showOsdMessage("⚠️ $msg")
                    }
                })
            }
    }

    /**
     * Direksiyon Tuşları (⏭ / ⏮ / ⏯) Entegrasyonu:
     * MediaSession üzerinden gelen Next/Prev/Play/Pause komutlarını yakalar,
     * böylece direksiyondaki tuş IPTV'de kanal değiştirir, YouTube'da ise videoyu +15/-15 sn sarar!
     */
    private fun setupSteeringWheelMediaSession() {
        runCatching {
            val forwardingPlayer = object : ForwardingPlayer(exoPlayer) {
                override fun getAvailableCommands(): Player.Commands {
                    return super.getAvailableCommands()
                        .buildUpon()
                        .add(COMMAND_SEEK_TO_NEXT)
                        .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(COMMAND_SEEK_TO_PREVIOUS)
                        .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .add(COMMAND_PLAY_PAUSE)
                        .build()
                }

                override fun isCommandAvailable(command: Int): Boolean {
                    if (command == COMMAND_SEEK_TO_NEXT ||
                        command == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
                        command == COMMAND_SEEK_TO_PREVIOUS ||
                        command == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
                    ) {
                        return true
                    }
                    return super.isCommandAvailable(command)
                }

                override fun seekToNext() {
                    nextChannel()
                }

                override fun seekToNextMediaItem() {
                    nextChannel()
                }

                override fun seekToPrevious() {
                    previousChannel()
                }

                override fun seekToPreviousMediaItem() {
                    previousChannel()
                }

                override fun play() {
                    if (_playbackMode.value == PlaybackMode.YOUTUBE || _playbackMode.value == PlaybackMode.WEB) {
                        surfaceRenderer.webPlayPause()
                    } else {
                        super.play()
                    }
                }

                override fun pause() {
                    if (_playbackMode.value == PlaybackMode.YOUTUBE || _playbackMode.value == PlaybackMode.WEB) {
                        surfaceRenderer.webPlayPause()
                    } else {
                        stopStreamCompletely()
                    }
                }
            }

            mediaSession = MediaSession.Builder(appContext, forwardingPlayer)
                .setId("AutoKokpitPublicMediaSession")
                .build()
        }
    }

    fun setCarUiInvalidator(callback: (() -> Unit)?) {
        onCarUiInvalidate = callback
    }

    fun setCarPermissionRequester(callback: (() -> Unit)?) {
        onRequestCarPermissions = callback
    }

    fun setCarSearchOpener(callback: ((String) -> Unit)?) {
        onCarSearchScreenOpen = callback
    }

    fun setCarMapSwitcher(callback: (() -> Unit)?) {
        onCarMapSwitchRequested = callback
    }

    fun setCarAppFinisher(callback: (() -> Unit)?) {
        onCarAppFinishRequested = callback
    }

    fun prepareBackgroundPlaybackForMaps() {
        keepAliveInBackgroundForMaps = true
        surfaceDetachSafetyJob?.cancel()
        surfaceDetachSafetyJob = null
        _statusMessage.value = "🗺️ Harita öne alındı • 🔊 Yayın arka planda devam ediyor"
        surfaceRenderer.showOsdMessage("🗺️ Haritaya geçiliyor (Yayın arkada devam eder)")
    }

    fun switchToCarMapsKeepingBackgroundAudio() {
        prepareBackgroundPlaybackForMaps()
        val switcher = onCarMapSwitchRequested
        if (switcher != null) {
            switcher.invoke()
        } else {
            openExternalNavigationApp(preferYandex = false)
        }
    }

    /**
     * Tek-Cihaz (1-Connection) IPTV Ban Koruması:
     * Sadece pause() değil, stop() + clearMediaItems() çağırarak IPTV sunucusundaki HTTP soketini anında kapatır.
     */
    fun stopStreamCompletely() {
        runCatching {
            exoPlayer.playWhenReady = false
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
            _isPlaying.value = false
            _isIptvLineActive.value = false
            surfaceRenderer.updateIdleMediaSummary(currentNowPlayingSummary(), false)
        }
    }

    fun onCarSurfaceAvailable(surface: Surface, width: Int, height: Int, dpi: Int) {
        surfaceDetachSafetyJob?.cancel()
        surfaceDetachSafetyJob = null
        keepAliveInBackgroundForMaps = false
        _isCarConnected.value = true

        val title = currentNowPlayingSummary()
        surfaceRenderer.attachSurface(
            surface = surface,
            width = width,
            height = height,
            dpi = dpi,
            exoPlayer = exoPlayer,
            mode = _playbackMode.value,
            initialYoutubeUrl = _currentYouTubeUrl.value,
            osdTitle = title,
            initialLat = assistantManager.lastKnownLat,
            initialLon = assistantManager.lastKnownLon,
            initialBearing = assistantManager.lastKnownBearing,
            callbacks = this,
            onUrlChanged = { newUrl ->
                _currentYouTubeUrl.value = newUrl
                repository.saveLastYouTubeUrl(newUrl)
            }
        )
        surfaceRenderer.updateIdleMediaSummary(title, exoPlayer.isPlaying)

        if (!hasGreetedThisSession) {
            hasGreetedThisSession = true
            assistantManager.speakWelcomeGreetingIfEnabled()
        }

        if (_playbackMode.value == PlaybackMode.IPTV &&
            !exoPlayer.isPlaying &&
            exoPlayer.mediaItemCount == 0
        ) {
            showKokpitOverlayOnCar()
        }

        _statusMessage.value = "Araç ekranına bağlandı (${width}x${height})"
    }

    fun onCarSurfaceDestroyed() {
        _isCarConnected.value = false
        surfaceRenderer.detachSurface(exoPlayer)

        if (keepAliveInBackgroundForMaps) {
            _statusMessage.value = "🗺️ Harita önde • 🔊 AutoKokpit arka planda çalmaya devam ediyor"
            return
        }

        _statusMessage.value = "Araç ekranı gizlendi (Geri vites koruması aktif)"

        // Geri vites kamerası için 45 sn tolerans; ekran geri gelmezse IPTV hattını tamamen kapat!
        surfaceDetachSafetyJob?.cancel()
        surfaceDetachSafetyJob = scope.launch {
            delay(45_000)
            if (!_isCarConnected.value && !keepAliveInBackgroundForMaps) {
                stopStreamCompletely()
                _statusMessage.value = "Araç bağlantısı kapandı • 🛡️ IPTV hattı serbest bırakıldı"
            }
        }
    }

    fun onCarSessionEnded() {
        surfaceDetachSafetyJob?.cancel()
        surfaceDetachSafetyJob = null
        keepAliveInBackgroundForMaps = false
        _isCarConnected.value = false
        hasGreetedThisSession = false
        stopStreamCompletely()
        surfaceRenderer.releaseAll(exoPlayer)

        // Arabadan inerken park konumunu otomatik kaydet ("Arabam Nerede?") ve açıksa Telegram'a gönder!
        val savedLoc = assistantManager.captureParkedLocation()
        if (savedLoc != null) {
            _parkedLocation.value = savedLoc
            if (repository.isTelegramAutoParkEnabled()) {
                assistantManager.sendParkedLocationToTelegram(savedLoc)
            }
        }
        _statusMessage.value = "Android Auto kapandı • 🛡️ IPTV hattı kapatıldı ve park yeri kaydedildi"
    }

    private fun buildQuickKokpitChannels(): List<IptvChannel> {
        val favSet = _favoriteIds.value
        val favChannels = _channels.value.filter { it.id in favSet }
        return if (favChannels.size >= 4) {
            favChannels
        } else {
            (favChannels + _channels.value).distinctBy { it.id }
        }
    }

    fun showKokpitOverlayOnCar() {
        surfaceRenderer.showKokpitDashboard(
            quickChannels = buildQuickKokpitChannels(),
            shortcuts = _webShortcuts.value,
            nowPlayingText = currentNowPlayingSummary(),
            isIptvLineActive = _isIptvLineActive.value,
            eqPresetName = assistantManager.currentEqPresetName
        )
    }

    private fun refreshKokpitOverlayIfVisible() {
        surfaceRenderer.refreshKokpitDashboardIfVisible(
            quickChannels = buildQuickKokpitChannels(),
            shortcuts = _webShortcuts.value,
            nowPlayingText = currentNowPlayingSummary(),
            isIptvLineActive = _isIptvLineActive.value,
            eqPresetName = assistantManager.currentEqPresetName
        )
    }

    fun toggleKokpitOverlayOnCar() {
        surfaceRenderer.toggleKokpitDashboard(
            quickChannels = buildQuickKokpitChannels(),
            shortcuts = _webShortcuts.value,
            nowPlayingText = currentNowPlayingSummary(),
            isIptvLineActive = _isIptvLineActive.value,
            eqPresetName = assistantManager.currentEqPresetName
        )
    }

    /**
     * 📺 Araç ekranında IPTV butonuna basıldığında kafa karıştıran gri Android Auto listesi yerine
     * 0 ms gecikmeyle doğrudan ekranda Görsel IPTV Kategorilerini (Spor, Ulusal, Haber, Favoriler...) açar.
     */
    fun openIptvCategoriesOnCar() {
        surfaceRenderer.openVisualIptvCategoryBrowser(
            allChannels = _channels.value,
            favoriteIds = _favoriteIds.value,
            hiddenCategories = _hiddenCategories.value,
            currentChannelId = _currentChannel.value.id
        )
    }

    /**
     * ▶️ Araç ekranında YouTube butonuna basıldığında hiçbir ara menü çıkarmadan
     * doğrudan YouTube Ana Sayfasını / aktif YouTube ekranını açar.
     */
    fun openYouTubeHomeOnCar() {
        surfaceRenderer.hideKokpitOverlays()
        val currentUrl = _currentYouTubeUrl.value
        if (_playbackMode.value != PlaybackMode.YOUTUBE) {
            switchToYouTube(currentUrl.ifBlank { "https://m.youtube.com" })
        } else {
            switchToYouTube("https://m.youtube.com")
        }
    }

    fun toggleCarKeyboardOverlay() {
        surfaceRenderer.toggleOnScreenKeyboard()
    }

    fun currentNowPlayingSummary(): String {
        return when (_playbackMode.value) {
            PlaybackMode.IPTV -> {
                if (_channels.value.isEmpty() || _currentChannel.value.streamUrl.isBlank()) {
                    "📺 IPTV Listesi Eklenmedi"
                } else {
                    "📺 ${_currentChannel.value.name} (${_currentChannel.value.group})"
                }
            }
            PlaybackMode.YOUTUBE -> "▶️ YouTube Video"
            PlaybackMode.WEB -> "🌐 Web Video"
        }
    }

    fun toggleFavoriteChannel(channelId: String) {
        _favoriteIds.value = repository.toggleFavorite(channelId)
        onCarUiInvalidate?.invoke()
    }

    fun toggleHiddenCategory(category: String) {
        _hiddenCategories.value = repository.toggleHiddenCategory(category)
        onCarUiInvalidate?.invoke()
    }

    fun restoreAllHiddenCategories() {
        _hiddenCategories.value = repository.clearHiddenCategories()
        _statusMessage.value = "Gizlenen tüm kategoriler geri getirildi"
        onCarUiInvalidate?.invoke()
    }

    fun selectChannel(channel: IptvChannel) {
        if (channel.streamUrl.isBlank()) {
            _statusMessage.value = "⚠️ Önce M3U linkinizi veya Xtream hesabınızı ekleyin"
            surfaceRenderer.showOsdMessage("⚠️ Önce telefon uygulamasından M3U / Xtream listenizi yükleyin")
            return
        }
        _currentChannel.value = channel
        repository.saveLastChannelId(channel.id)
        _playbackMode.value = PlaybackMode.IPTV
        surfaceRenderer.hideKokpitOverlays()
        surfaceRenderer.updateMode(
            PlaybackMode.IPTV,
            exoPlayer,
            "📺 ${channel.name} (${channel.group})",
            isIptvLineActive = true
        )
        startExoStream(
            url = channel.streamUrl,
            title = channel.name,
            subtitle = channel.group,
            userAgent = channel.userAgent,
            referer = channel.referer,
            isIptv = true
        )
        _statusMessage.value = "🟢 IPTV Oynatılıyor: ${channel.name}"
        onCarUiInvalidate?.invoke()
    }

    private fun startExoStream(
        url: String,
        title: String,
        subtitle: String,
        userAgent: String?,
        referer: String?,
        isIptv: Boolean
    ) {
        // Önceki bağlantıyı tamamen kapat ki sunucuda anlık çift bağlantı (overlap) oluşmasın
        stopStreamCompletely()

        val headers = mutableMapOf<String, String>()
        referer?.takeIf { it.isNotBlank() }?.let { headers["Referer"] = it }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(
                userAgent?.takeIf { it.isNotBlank() }
                    ?: "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
            )
            .setDefaultRequestProperties(headers)
            .setAllowCrossProtocolRedirects(true)

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(subtitle)
                    .build()
            )
            .build()

        val mediaSource = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(appContext, httpFactory)
        ).createMediaSource(mediaItem)

        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        _isIptvLineActive.value = isIptv
    }

    fun nextChannel() {
        when (_playbackMode.value) {
            PlaybackMode.YOUTUBE, PlaybackMode.WEB -> {
                surfaceRenderer.seekWebVideo(15)
            }

            PlaybackMode.IPTV -> {
                val visibleList = getVisibleChannelsList()
                if (visibleList.isEmpty()) return
                val idx = visibleList.indexOfFirst { it.id == _currentChannel.value.id }
                val nextIdx = if (idx in 0 until visibleList.lastIndex) idx + 1 else 0
                selectChannel(visibleList[nextIdx])
            }
        }
    }

    fun previousChannel() {
        when (_playbackMode.value) {
            PlaybackMode.YOUTUBE, PlaybackMode.WEB -> {
                surfaceRenderer.seekWebVideo(-15)
            }

            PlaybackMode.IPTV -> {
                val visibleList = getVisibleChannelsList()
                if (visibleList.isEmpty()) return
                val idx = visibleList.indexOfFirst { it.id == _currentChannel.value.id }
                val prevIdx = if (idx > 0) idx - 1 else visibleList.lastIndex
                selectChannel(visibleList[prevIdx])
            }
        }
    }

    private fun getVisibleChannelsList(): List<IptvChannel> {
        val hidden = _hiddenCategories.value
        val filtered = _channels.value.filter { it.group !in hidden }
        return filtered.ifEmpty { _channels.value }
    }

    fun navigateBack() {
        when (_playbackMode.value) {
            PlaybackMode.YOUTUBE, PlaybackMode.WEB -> surfaceRenderer.webGoBack()
            else -> previousChannel()
        }
    }

    fun exitApplication() {
        runCatching {
            surfaceDetachSafetyJob?.cancel()
            surfaceDetachSafetyJob = null
            stopStreamCompletely()
            surfaceRenderer.releaseAll(exoPlayer)
            _isCarConnected.value = false
            _statusMessage.value = "AutoKokpit kapatıldı • 🛡️ IPTV bağlantısı sonlandırıldı"
        }
    }

    fun seekMedia(deltaSeconds: Int) {
        surfaceRenderer.seekWebVideo(deltaSeconds)
    }

    fun switchToIptvMode(autoPlayCurrent: Boolean = false) {
        _playbackMode.value = PlaybackMode.IPTV
        surfaceRenderer.updateMode(
            PlaybackMode.IPTV,
            exoPlayer,
            "📺 ${_currentChannel.value.name}",
            isIptvLineActive = _isIptvLineActive.value
        )
        if (autoPlayCurrent && !exoPlayer.isPlaying && _currentChannel.value.streamUrl.isNotBlank()) {
            selectChannel(_currentChannel.value)
        }
        onCarUiInvalidate?.invoke()
    }

    fun switchToYouTube(url: String? = null) {
        // YouTube'a geçildiğinde IPTV sunucu bağlantısını tamamen kes (Tek-cihaz ban koruması!)
        stopStreamCompletely()
        _playbackMode.value = PlaybackMode.YOUTUBE
        val targetUrl = url?.trim()?.takeIf { it.isNotEmpty() } ?: _currentYouTubeUrl.value
        val normalizedUrl = normalizeWebUrl(targetUrl)
        _currentYouTubeUrl.value = normalizedUrl
        repository.saveLastYouTubeUrl(normalizedUrl)
        surfaceRenderer.updateMode(
            PlaybackMode.YOUTUBE,
            exoPlayer,
            "▶️ YouTube / Web Modu",
            isIptvLineActive = false
        )
        if (url != null) {
            surfaceRenderer.loadWebUrl(normalizedUrl)
        }
        _statusMessage.value = "▶️ YouTube Modu (🛡️ IPTV hattı kapalı): $normalizedUrl"
        onCarUiInvalidate?.invoke()
    }

    fun searchYouTube(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val encoded = Uri.encode(clean)
        switchToYouTube("https://m.youtube.com/results?search_query=$encoded")
    }

    fun togglePlayPause() {
        when (_playbackMode.value) {
            PlaybackMode.IPTV -> {
                if (exoPlayer.isPlaying) {
                    stopStreamCompletely()
                    _statusMessage.value = "⏹ IPTV durduruldu (🛡️ Sunucu bağlantısı kapatıldı)"
                    surfaceRenderer.showOsdMessage("⏹ Durduruldu (IPTV Hattı Serbest)")
                } else {
                    selectChannel(_currentChannel.value)
                }
            }

            PlaybackMode.YOUTUBE, PlaybackMode.WEB -> {
                surfaceRenderer.webPlayPause()
            }
        }
        onCarUiInvalidate?.invoke()
    }

    fun toggleFullscreenOrAspectRatio() {
        when (_playbackMode.value) {
            PlaybackMode.IPTV -> surfaceRenderer.toggleAspectRatio()
            PlaybackMode.YOUTUBE, PlaybackMode.WEB -> surfaceRenderer.toggleWebVideoFullscreen()
        }
    }

    fun cycleYouTubeSpeed() {
        if (_playbackMode.value != PlaybackMode.YOUTUBE) {
            switchToYouTube()
        }
        surfaceRenderer.cycleWebPlaybackSpeed()
    }

    fun openYouTubeQualitySettings() {
        if (_playbackMode.value != PlaybackMode.YOUTUBE) {
            switchToYouTube()
        }
        surfaceRenderer.openWebVideoSettings()
    }

    fun setKokpitTheme(theme: KokpitTheme) {
        repository.saveKokpitTheme(theme)
        _kokpitTheme.value = theme
        surfaceRenderer.applyKokpitTheme(theme)
        surfaceRenderer.showOsdMessage("🎨 Kokpit Teması: ${theme.title}")
    }

    fun setSponsorBlockEnabled(enabled: Boolean) {
        repository.setSponsorBlockEnabled(enabled)
        _sponsorBlockEnabled.value = enabled
        surfaceRenderer.sponsorBlockEnabled = enabled
    }

    /**
     * 🍃 Mobil İnternet Kota Dostu (Veri Tasarrufu) Modu:
     * Açık olduğunda IPTV (ExoPlayer) yayınlarını 480p / ~1.1 Mbps ile sınırlar,
     * YouTube videolarını ise 360p düşük veri moduna zorlar (~%75 kota tasarrufu sağlar).
     */
    fun toggleDataSaverMode(): Boolean {
        val next = !_dataSaverEnabled.value
        setDataSaverEnabled(next)
        return next
    }

    fun setDataSaverEnabled(enabled: Boolean) {
        repository.setDataSaverEnabled(enabled)
        _dataSaverEnabled.value = enabled
        applyExoPlayerDataSaver(enabled)
        surfaceRenderer.applyDataSaverMode(enabled)
        _statusMessage.value = if (enabled) {
            "🍃 Veri Tasarrufu AÇIK (360p/480p • %75 Daha Az Mobil Veri)"
        } else {
            "🎬 Tam Kalite (HD) Modu Aktif"
        }
        onCarUiInvalidate?.invoke()
    }

    private fun applyExoPlayerDataSaver(enabled: Boolean) {
        runCatching {
            val builder = exoPlayer.trackSelectionParameters.buildUpon()
            if (enabled) {
                builder.setMaxVideoSize(854, 480)
                builder.setMaxVideoBitrate(1_100_000)
            } else {
                builder.clearVideoSizeConstraints()
                builder.setMaxVideoBitrate(Int.MAX_VALUE)
            }
            exoPlayer.trackSelectionParameters = builder.build()
        }
    }

    fun addWebShortcut(title: String, url: String) {
        _webShortcuts.value = repository.addCustomShortcut(title, url)
        _statusMessage.value = "Yeni web kısayolu eklendi: $title"
    }

    fun toggleSplitMapOnCar() {
        switchToCarMapsKeepingBackgroundAudio()
    }

    fun captureAndSendParkLocationManual(sendTelegram: Boolean = false, onStatus: ((String) -> Unit)? = null) {
        val loc = assistantManager.captureParkedLocation("Manuel park kaydı")
        if (loc != null) {
            _parkedLocation.value = loc
            if (sendTelegram) {
                assistantManager.sendParkedLocationToTelegram(loc) { _, msg ->
                    _statusMessage.value = msg
                    onStatus?.invoke(msg)
                }
            } else {
                val msg = "📍 Park konumu kaydedildi"
                _statusMessage.value = msg
                onStatus?.invoke(msg)
            }
        } else {
            val msg = "⚠️ Konum alınamadı; konum iznini ve GPS'i kontrol edin"
            _statusMessage.value = msg
            onStatus?.invoke(msg)
        }
    }

    fun startMapNavigationTo(destinationQuery: String) {
        val clean = destinationQuery.trim()
        if (clean.isEmpty()) {
            switchToCarMapsKeepingBackgroundAudio()
            return
        }
        prepareBackgroundPlaybackForMaps()
        runCatching {
            val uri = Uri.parse("google.navigation:q=${Uri.encode(clean)}")
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            switchToCarMapsKeepingBackgroundAudio()
        }
        val msg = "🗺️ '$clean' için Harita açıldı (Yayın arka planda devam ediyor)"
        _statusMessage.value = msg
        _voiceAssistantLog.value = msg
        surfaceRenderer.showOsdMessage(msg)
    }

    /**
     * 🎙️ Türkçe Sesli Komut & Yapay Zeka Asistanı Tetikleyici
     */
    fun triggerVoiceAssistant() {
        if (!assistantManager.hasMicrophonePermission()) {
            onRequestCarPermissions?.invoke()
            val msg = "⚠️ Mikrofon izni gerekli: Lütfen telefon ekranındaki izni onaylayın"
            _voiceAssistantLog.value = msg
            surfaceRenderer.showOsdMessage(msg)
            return
        }

        // Hoparlör sesinin mikrofonu bastırmaması için dinleme süresince sesi geçici kıs
        val prevVolume = exoPlayer.volume
        runCatching { exoPlayer.volume = 0.15f }

        surfaceRenderer.showOsdMessage("🎙️ SİZİ DİNLİYORUM... Konuşabilirsiniz")
        assistantManager.startVoiceListening(
            onStatus = { status ->
                _voiceAssistantLog.value = status
                surfaceRenderer.showOsdMessage(status)
            },
            onCommandRecognized = { spokenText ->
                runCatching { exoPlayer.volume = prevVolume }
                processSpokenCommand(spokenText)
            },
            onFinishedListening = {
                runCatching { exoPlayer.volume = prevVolume }
            }
        )
    }

    fun processSpokenCommand(rawText: String) {
        val text = rawText.trim()
        val lower = text.lowercase(Locale("tr", "TR"))
        _voiceAssistantLog.value = "🗣️ \"$text\""
        surfaceRenderer.showOsdMessage("🗣️ \"$text\"")

        // 0. Haritaya Geçiş & Sesli Navigasyon Komutları ("Haritayı aç", "Navigasyona geç", "Yandex aç", "Google Haritalar")
        if (lower.contains("yandex")) {
            prepareBackgroundPlaybackForMaps()
            openExternalNavigationApp(preferYandex = true)
            assistantManager.speakText("Yandex Navigasyon açılıyor, yayın arka planda devam edecek.")
            return
        }
        if (lower.contains("google harita") ||
            lower.contains("google maps") ||
            lower.contains("haritayı aç") ||
            lower.contains("harita aç") ||
            lower.contains("haritaya geç") ||
            lower.contains("navigasyona geç") ||
            lower.contains("navigasyonu aç")
        ) {
            switchToCarMapsKeepingBackgroundAudio()
            assistantManager.speakText("Harita ön plana alınıyor, yayın arka planda devam edecek.")
            return
        }
        if (lower.contains("yol tarifi") ||
            lower.contains("navigasyon") ||
            lower.contains("götür") ||
            lower.startsWith("hedef ") ||
            lower.startsWith("haritada ")
        ) {
            val dest = lower
                .replace("beni", "")
                .replace("yol tarifi", "")
                .replace("navigasyon", "")
                .replace("haritada", "")
                .replace("hedef", "")
                .replace("götür", "")
                .replace("'e", "")
                .replace("'a", "")
                .replace("'ye", "")
                .replace("'ya", "")
                .replace("aç", "")
                .trim()
            if (dest.isNotEmpty()) {
                startMapNavigationTo(dest)
                return
            }
        }

        // 1. Sistem & Kokpit Sesli Kontrol Komutları (Ses seviyesi, Ekran Boyutu, Kota Modu, Ekolayzır, Telefonu Kullan)
        if (lower.contains("sesi aç") || lower.contains("sesi yükselt") || lower.contains("ses ver")) {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI)
            am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, 0)
            assistantManager.speakText("Ses yükseltildi.")
            return
        }
        if (lower.contains("sesi kıs") || lower.contains("sesi azalt") || lower.contains("sessize al")) {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, android.media.AudioManager.FLAG_SHOW_UI)
            am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_LOWER, 0)
            assistantManager.speakText("Ses kısıldı.")
            return
        }
        if (lower.contains("kota") || lower.contains("veri tasarrufu")) {
            val state = toggleDataSaverMode()
            assistantManager.speakText(if (state) "Kota dostu veri tasarrufu modu açıldı." else "Tam kalite moduna geçildi.")
            return
        }
        if (lower.contains("tam ekran") || lower.contains("ölçeği büyüt") || lower.contains("ekran oranı")) {
            toggleFullscreenOrAspectRatio()
            assistantManager.speakText("Ekran boyutu değiştirildi.")
            return
        }
        if (lower.contains("ekolayzır") || lower.contains("bas aç") || lower.contains("ses efekti")) {
            val preset = assistantManager.cycleEqPreset()
            assistantManager.speakText("Ekolayzır $preset moduna alındı.")
            return
        }
        if (lower.contains("ana sayfa") || lower.contains("kokpit")) {
            toggleKokpitOverlayOnCar()
            assistantManager.speakText("Kokpit ana ekranı açıldı.")
            return
        }

        // 1b. Duraklat / Devam Et / Durdur
        if (lower == "duraklat" || lower == "durdur" || lower == "kapat") {
            togglePlayPause()
            assistantManager.speakText("Tamam, durduruldu.")
            return
        }
        if (lower == "devam et" || lower == "oynat" || lower == "başlat") {
            togglePlayPause()
            assistantManager.speakText("Oynatılıyor.")
            return
        }

        // 2. İleri / Geri Sarma ("30 saniye ileri sar", "2 dakika ileri", "geri sar")
        val seekRegex = Regex("(\\d+)?\\s*(saniye|dakika)?\\s*(ileri|geri)\\s*(sar|al)?")
        val seekMatch = seekRegex.find(lower)
        if (seekMatch != null && (lower.contains("sar") || lower.contains("ileri") || lower.contains("geri"))) {
            val amount = seekMatch.groupValues[1].toIntOrNull() ?: 15
            val unit = seekMatch.groupValues[2]
            val dir = seekMatch.groupValues[3]
            val seconds = (if (unit == "dakika") amount * 60 else amount) * (if (dir == "geri") -1 else 1)
            seekMedia(seconds)
            assistantManager.speakText("${kotlin.math.abs(seconds)} saniye $dir sarıldı.")
            return
        }

        // 3. YouTube Araması ("YouTube'da ... aç/ara", "YouTube ...")
        if (lower.contains("youtube")) {
            val query = lower
                .replace("youtube'da", "")
                .replace("youtubeda", "")
                .replace("youtube", "")
                .replace("aç", "")
                .replace("ara", "")
                .replace("oynat", "")
                .trim()
            if (query.isNotEmpty()) {
                searchYouTube(query)
                assistantManager.speakText("YouTube'da $query açılıyor.")
            } else {
                switchToYouTube("https://m.youtube.com")
                assistantManager.speakText("YouTube ana sayfası açılıyor.")
            }
            return
        }

        // 4. IPTV Kanal Açma (Doğal Türkçe Ekler + Yanlış Duyulan Kanal Adı Düzeltici + Bulanık/Fuzzy Eşleştirme)
        val cleanChannelTarget = stripTurkishSpokenFillers(lower)
        val phoneticTarget = normalizeTurkishPhonetics(cleanChannelTarget)

        if (phoneticTarget.length >= 2 && _channels.value.isNotEmpty()) {
            val matchedChannel = findBestMatchingChannel(phoneticTarget)
            if (matchedChannel != null) {
                selectChannel(matchedChannel)
                assistantManager.speakText("${matchedChannel.name} açılıyor.")
                return
            }
        }

        // 4b. Dijital Sinema Platformu Kısayollarını Sesle Açma ("Netflix aç", "Disney Plus aç", "Tabii aç", "Exxen aç")
        if (phoneticTarget.length >= 3) {
            val matchedShortcut = _webShortcuts.value.firstOrNull { sc ->
                val normSc = normalizeTurkishPhonetics(sc.title)
                normSc == phoneticTarget || normSc.contains(phoneticTarget) || phoneticTarget.contains(normSc)
            }
            if (matchedShortcut != null) {
                switchToYouTube(matchedShortcut.url)
                assistantManager.speakText("${matchedShortcut.title} açılıyor.")
                return
            }
        }

        // 5. Doğrudan YouTube Araması ("Gemini API anahtarı ekleyin" uyarısı çıkarmadan)
        val fallbackQuery = cleanChannelTarget.ifEmpty { text }
        searchYouTube(fallbackQuery)
        assistantManager.speakText("YouTube'da $fallbackQuery açılıyor.")
    }

    // --- KokpitOverlayCallbacks ---
    override fun onVoiceCommandRequested() {
        triggerVoiceAssistant()
    }

    override fun onSwitchToIptv() {
        openIptvCategoriesOnCar()
    }

    fun openExternalNavigationApp(preferYandex: Boolean = false) {
        val activeDest = assistantManager.getActiveDestination()
        val pm = appContext.packageManager
        val hasYandexNavi = pm.getLaunchIntentForPackage("ru.yandex.yandexnavi") != null
        val hasYandexMaps = pm.getLaunchIntentForPackage("ru.yandex.yandexmaps") != null
        val hasGoogleMaps = pm.getLaunchIntentForPackage("com.google.android.apps.maps") != null

        val launched = runCatching {
            if (preferYandex && (hasYandexNavi || hasYandexMaps)) {
                val uri = if (activeDest != null) {
                    Uri.parse("yandexnavi://build_route_on_map?lat_to=${activeDest.first}&lon_to=${activeDest.second}")
                } else {
                    Uri.parse("yandexnavi://")
                }
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri).apply {
                    setPackage(if (hasYandexNavi) "ru.yandex.yandexnavi" else "ru.yandex.yandexmaps")
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
                "🧭 Yandex Navigasyon açıldı"
            } else if (hasGoogleMaps) {
                val intent = if (activeDest != null) {
                    android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        Uri.parse("google.navigation:q=${activeDest.first},${activeDest.second}")
                    ).apply {
                        setPackage("com.google.android.apps.maps")
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                } else {
                    pm.getLaunchIntentForPackage("com.google.android.apps.maps")!!.apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                appContext.startActivity(intent)
                "📍 Google Haritalar açıldı"
            } else {
                val geoUri = if (activeDest != null) {
                    Uri.parse("geo:${activeDest.first},${activeDest.second}?q=${Uri.encode(activeDest.third)}")
                } else {
                    Uri.parse("geo:${assistantManager.lastKnownLat},${assistantManager.lastKnownLon}")
                }
                appContext.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, geoUri).apply {
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                "🗺️ Harita uygulaması açıldı"
            }
        }.getOrElse {
            "⚠️ ${if (preferYandex) "Yandex Navigasyon" else "Google Haritalar"} telefonda bulunamadı"
        }

        _statusMessage.value = launched
        surfaceRenderer.showOsdMessage(launched)
    }

    override fun onSwitchToYouTube() {
        openYouTubeHomeOnCar()
    }

    override fun onOpenKokpitDashboard() {
        showKokpitOverlayOnCar()
    }

    override fun onStartDefaultIptvPlay() {
        selectChannel(_currentChannel.value)
    }

    override fun onOpenExternalNav(preferYandex: Boolean) {
        prepareBackgroundPlaybackForMaps()
        openExternalNavigationApp(preferYandex)
    }

    override fun onExitCarApp() {
        keepAliveInBackgroundForMaps = false
        exitApplication()
        onCarAppFinishRequested?.invoke()
    }

    override fun onCycleEqualizer() {
        val preset = assistantManager.cycleEqPreset()
        _statusMessage.value = "🎛️ Ekolayzır: $preset"
        surfaceRenderer.showOsdMessage("🎛️ Ekolayzır: $preset")
    }

    override fun onToggleSplitMap() {
        toggleSplitMapOnCar()
    }

    override fun onToggleDataSaver() {
        toggleDataSaverMode()
    }

    override fun onOpenNativeCarSearch() {
        onCarSearchScreenOpen?.invoke(_playbackMode.value.name)
    }

    override fun onSearchIptvSubmitted(query: String) {
        val lower = query.lowercase(Locale("tr", "TR"))
        val found = _channels.value.firstOrNull { it.name.lowercase(Locale("tr", "TR")).contains(lower) }
        if (found != null) {
            selectChannel(found)
        } else {
            surfaceRenderer.showOsdMessage("⚠️ '$query' için kanal bulunamadı")
        }
    }

    override fun onSearchYouTubeSubmitted(query: String) {
        searchYouTube(query)
    }

    override fun onSearchMapNavigationSubmitted(destinationQuery: String) {
        startMapNavigationTo(destinationQuery)
    }

    override fun onSelectChannel(channel: IptvChannel) {
        selectChannel(channel)
    }

    override fun onSelectShortcut(shortcut: WebShortcut) {
        switchToYouTube(shortcut.url)
    }

    private fun stripTurkishSpokenFillers(lower: String): String {
        return lower
            .replace("lütfen", "")
            .replace("açar mısın", "")
            .replace("açar mısınız", "")
            .replace("açabilir misin", "")
            .replace("koyar mısın", "")
            .replace("izleyelim", "")
            .replace("dinleyelim", "")
            .replace("kanalını", "")
            .replace("kanalı", "")
            .replace("televizyonunu", "")
            .replace("televizyonu", "")
            .replace("tv'yi", "tv")
            .replace("tvyi", "tv")
            .replace("'yi", "")
            .replace("'yı", "")
            .replace("'yu", "")
            .replace("'yü", "")
            .replace("'i", "")
            .replace("'ı", "")
            .replace("'u", "")
            .replace("'ü", "")
            .replace("aç", "")
            .replace("oynat", "")
            .replace("başlat", "")
            .replace("koy", "")
            .trim()
    }

    private fun normalizeTurkishPhonetics(input: String): String {
        return input.lowercase(Locale("tr", "TR"))
            .replace("şov", "show")
            .replace("sov", "show")
            .replace("beyin", "bein")
            .replace("be in", "bein")
            .replace("biin", "bein")
            .replace("efem", "fm")
            .replace("pover", "power")
            .replace("pavır", "power")
            .replace("foks", "fox")
            .replace("ti vi", "tv")
            .replace("tivi", "tv")
            .replace(" bir", " 1")
            .replace(" iki", " 2")
            .replace(" üç", " 3")
            .replace(" dört", " 4")
            .replace(" beş", " 5")
            .replace("hd", "")
            .replace("4k", "")
            .replace("fhd", "")
            .replace("tr:", "")
            .replace("sd:", "")
            .replace(Regex("[^a-z0-9ğüşıöç ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun findBestMatchingChannel(phoneticTarget: String): IptvChannel? {
        val list = _channels.value
        if (list.isEmpty()) return null
        list.firstOrNull { ch ->
            val normCh = normalizeTurkishPhonetics(ch.name)
            normCh == phoneticTarget || normCh.contains(phoneticTarget) || phoneticTarget.contains(normCh)
        }?.let { return it }

        val targetTokens = phoneticTarget.split(" ").filter { it.length >= 2 }
        if (targetTokens.isEmpty()) return null
        return list.maxByOrNull { ch ->
            val normCh = normalizeTurkishPhonetics(ch.name)
            targetTokens.count { tok -> normCh.contains(tok) }
        }?.takeIf { ch ->
            val normCh = normalizeTurkishPhonetics(ch.name)
            targetTokens.count { tok -> normCh.contains(tok) } > 0
        }
    }

    // --- YouTube Oturum & Çerez Senkronizasyonu ---
    fun hasYouTubeLoginCookies(): Boolean {
        return runCatching {
            val cookieManager = CookieManager.getInstance()
            val ytCookies = cookieManager.getCookie("https://m.youtube.com").orEmpty()
            val googleCookies = cookieManager.getCookie("https://accounts.google.com").orEmpty()
            ytCookies.contains("SAPISID=") ||
                ytCookies.contains("LOGIN_INFO=") ||
                ytCookies.contains("__Secure-3PSID=") ||
                googleCookies.contains("SID=")
        }.getOrDefault(false)
    }

    fun syncYouTubeSession(targetUrl: String? = null) {
        runCatching { CookieManager.getInstance().flush() }
        val signedIn = hasYouTubeLoginCookies()
        _isYouTubeSignedIn.value = signedIn
        if (!targetUrl.isNullOrBlank()) {
            switchToYouTube(targetUrl)
        } else {
            surfaceRenderer.reloadWeb()
        }
        _statusMessage.value = if (signedIn) {
            "YouTube hesabı aktif • Araç ekranı senkronize edildi"
        } else {
            "YouTube sayfası yenilendi"
        }
    }

    fun signOutYouTube() {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies {
                cm.flush()
                _isYouTubeSignedIn.value = false
                surfaceRenderer.loadWebUrl("https://m.youtube.com")
                _statusMessage.value = "YouTube oturumu kapatıldı"
            }
        }
    }

    fun onCarSurfaceClick(x: Float, y: Float) {
        surfaceRenderer.performClickAt(x, y)
    }

    fun onCarSurfaceScroll(distanceX: Float, distanceY: Float) {
        surfaceRenderer.performScroll(distanceX, distanceY)
    }

    fun moveCarCursor(deltaX: Float, deltaY: Float) {
        surfaceRenderer.moveCursorBy(deltaX, deltaY)
    }

    fun clickCarCursor() {
        surfaceRenderer.clickAtCurrentCursor()
    }

    fun scrollCarWeb(dy: Float) {
        surfaceRenderer.performScroll(0f, dy)
    }

    fun refreshPlaylistFromUrl(url: String, onComplete: ((Boolean, String) -> Unit)? = null) {
        scope.launch {
            _statusMessage.value = "M3U listesi indiriliyor..."
            val result = repository.fetchAndSaveM3uPlaylist(url)
            result.onSuccess { list ->
                _channels.value = list
                if (list.isNotEmpty() && _currentChannel.value.id !in list.map { it.id }) {
                    _currentChannel.value = list.first()
                }
                val msg = "${list.size} kanal başarıyla yüklendi! (🛡️ Sunucu bağlantısı kapalı)"
                _statusMessage.value = msg
                onCarUiInvalidate?.invoke()
                onComplete?.invoke(true, msg)
            }.onFailure { err ->
                val msg = "Hata: ${err.localizedMessage ?: "Liste yüklenemedi"}"
                _statusMessage.value = msg
                onComplete?.invoke(false, msg)
            }
        }
    }

    fun refreshFromXtream(creds: XtreamCredentials, onComplete: ((Boolean, String) -> Unit)? = null) {
        scope.launch {
            _statusMessage.value = "Xtream Codes sunucusuna bağlanılıyor..."
            val result = repository.fetchFromXtreamCodes(creds)
            result.onSuccess { list ->
                _channels.value = list
                if (list.isNotEmpty() && _currentChannel.value.id !in list.map { it.id }) {
                    _currentChannel.value = list.first()
                }
                val liveCount = list.count { it.categoryType.name == "LIVE_TV" }
                val movieCount = list.count { it.categoryType.name == "MOVIES" }
                val seriesCount = list.count { it.categoryType.name == "SERIES" }
                val msg = "Xtream Yüklendi: $liveCount Canlı TV • $movieCount Film • $seriesCount Dizi"
                _statusMessage.value = msg
                onCarUiInvalidate?.invoke()
                onComplete?.invoke(true, msg)
            }.onFailure { err ->
                val msg = "Xtream Hatası: ${err.localizedMessage ?: "Giriş başarısız"}"
                _statusMessage.value = msg
                onComplete?.invoke(false, msg)
            }
        }
    }

    fun importRawM3u(rawText: String, onComplete: ((Boolean, String) -> Unit)? = null) {
        val result = repository.saveRawM3uContent(rawText)
        result.onSuccess { list ->
            _channels.value = list
            if (list.isNotEmpty()) {
                _currentChannel.value = list.first()
            }
            val msg = "${list.size} kanal metinden eklendi!"
            _statusMessage.value = msg
            onCarUiInvalidate?.invoke()
            onComplete?.invoke(true, msg)
        }.onFailure { err ->
            val msg = "Hata: ${err.localizedMessage ?: "Geçersiz M3U formatı"}"
            _statusMessage.value = msg
            onComplete?.invoke(false, msg)
        }
    }

    fun clearAllChannels() {
        stopStreamCompletely()
        val empty = repository.clearAllChannels()
        _channels.value = empty
        _currentChannel.value = DefaultKokpitCatalog.emptyPlaceholderChannel
        _statusMessage.value = "IPTV listesi temizlendi"
        onCarUiInvalidate?.invoke()
    }

    private fun normalizeWebUrl(input: String): String {
        val trimmed = input.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        if (trimmed.contains(".") && !trimmed.contains(" ")) {
            return "https://$trimmed"
        }
        return "https://m.youtube.com/results?search_query=${Uri.encode(trimmed)}"
    }

    companion object {
        @Volatile
        private var instance: AutoKokpitController? = null

        fun getInstance(context: Context): AutoKokpitController {
            return instance ?: synchronized(this) {
                instance ?: AutoKokpitController(context).also { instance = it }
            }
        }
    }
}
