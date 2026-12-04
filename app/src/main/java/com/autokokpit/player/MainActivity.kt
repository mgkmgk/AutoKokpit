package com.autokokpit.player

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.autokokpit.player.data.IptvChannel
import com.autokokpit.player.data.KokpitTheme
import com.autokokpit.player.data.PlaybackMode
import com.autokokpit.player.data.StreamCategoryType
import com.autokokpit.player.data.XtreamCredentials
import com.autokokpit.player.player.AutoKokpitController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var controller: AutoKokpitController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        controller = AutoKokpitController.getInstance(this)

        setContent {
            val darkScheme = darkColorScheme(
                primary = Color(0xFFF59E0B),
                secondary = Color(0xFF38BDF8),
                background = Color(0xFF0B0F17),
                surface = Color(0xFF151C28),
                onPrimary = Color.Black,
                onBackground = Color(0xFFF0F6FC),
                onSurface = Color(0xFFF0F6FC)
            )

            MaterialTheme(colorScheme = darkScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AutoKokpitPhoneApp(
                        controller = controller,
                        onExitApp = {
                            controller.exitApplication()
                            finishAndRemoveTask()
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!isChangingConfigurations && !controller.isCarConnected.value) {
            controller.stopStreamCompletely()
        }
    }
}

private fun readClipboardText(context: Context): String {
    return runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
    }.getOrDefault("")
}

@Composable
private fun kokpitTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color(0xFFF1F5F9),
    focusedContainerColor = Color(0xFF0D131F),
    unfocusedContainerColor = Color(0xFF0D131F),
    focusedBorderColor = Color(0xFFF59E0B),
    unfocusedBorderColor = Color(0xFF475569),
    focusedLabelColor = Color(0xFFFBBF24),
    unfocusedLabelColor = Color(0xFF94A3B8),
    cursorColor = Color(0xFFF59E0B)
)

@Composable
fun AutoKokpitPhoneApp(
    controller: AutoKokpitController,
    onExitApp: () -> Unit = {}
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showPhonePreview by remember { mutableStateOf(false) }

    val channels by controller.channels.collectAsState()
    val currentChannel by controller.currentChannel.collectAsState()
    val playbackMode by controller.playbackMode.collectAsState()
    val isCarConnected by controller.isCarConnected.collectAsState()
    val isPlaying by controller.isPlaying.collectAsState()
    val isIptvLineActive by controller.isIptvLineActive.collectAsState()
    val dataSaverEnabled by controller.dataSaverEnabled.collectAsState()
    val statusMessage by controller.statusMessage.collectAsState()
    val currentYouTubeUrl by controller.currentYouTubeUrl.collectAsState()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.RECORD_AUDIO] == true) {
            controller.assistantManager.startLiveGpsTracking()
        }
    }

    // Uygulama telefonda ilk açıldığında mikrofon (Sesli Komut) ve konum (Sesli Navigasyon) izinlerini otomatik iste
    LaunchedEffect(Unit) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasLoc = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic || !hasLoc) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        } else {
            controller.assistantManager.startLiveGpsTracking()
        }
    }

    val requestMicAndListen = {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            controller.triggerVoiceAssistant()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.RECORD_AUDIO,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Scaffold(
        topBar = {
            TopKokpitHeader(
                currentSummary = controller.currentNowPlayingSummary(),
                playbackMode = playbackMode,
                hasChannels = channels.isNotEmpty(),
                isCarConnected = isCarConnected,
                isPlaying = isPlaying,
                isIptvLineActive = isIptvLineActive,
                dataSaverEnabled = dataSaverEnabled,
                statusMessage = statusMessage,
                showPhonePreview = showPhonePreview,
                onTogglePreview = {
                    val next = !showPhonePreview
                    showPhonePreview = next
                    if (!isCarConnected) {
                        if (next && currentChannel.streamUrl.isNotBlank()) {
                            controller.selectChannel(currentChannel)
                        } else {
                            controller.stopStreamCompletely()
                        }
                    }
                },
                onToggleDataSaver = { controller.toggleDataSaverMode() },
                onStopIptvLine = { controller.stopStreamCompletely() },
                onToggleCarKokpit = { controller.toggleKokpitOverlayOnCar() },
                onVoiceCommand = requestMicAndListen,
                onBack = { controller.navigateBack() },
                onPrev = { controller.previousChannel() },
                onPlayPause = { controller.togglePlayPause() },
                onNext = { controller.nextChannel() },
                onFullscreen = { controller.toggleFullscreenOrAspectRatio() },
                onExitApp = onExitApp
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF151C28)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.LiveTv, contentDescription = null) },
                    label = { Text("IPTV", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.SmartDisplay, contentDescription = null) },
                    label = { Text("YouTube & Web", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Mic, contentDescription = null) },
                    label = { Text("Navigasyon & AI", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Gamepad, contentDescription = null) },
                    label = { Text("Kumanda", maxLines = 1, softWrap = false, fontSize = 11.sp) }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showPhonePreview && !isCarConnected && playbackMode == PlaybackMode.IPTV && channels.isNotEmpty()) {
                PhoneMiniVideoPreview(controller = controller)
            }

            when (selectedTab) {
                0 -> IptvAndXtreamTabScreen(
                    controller = controller,
                    channels = channels,
                    currentChannel = currentChannel
                )

                1 -> YouTubeAndWebTabScreen(
                    controller = controller,
                    currentUrl = currentYouTubeUrl
                )

                2 -> NavigationAndAssistantTabScreen(
                    controller = controller,
                    onTriggerVoice = requestMicAndListen
                )

                3 -> CarTouchpadRemoteScreen(
                    controller = controller,
                    playbackMode = playbackMode
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PhoneMiniVideoPreview(controller: AutoKokpitController) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(185.dp)
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    player = controller.exoPlayer
                }
            },
            update = { view ->
                if (view.player != controller.exoPlayer) {
                    view.player = controller.exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun TopKokpitHeader(
    currentSummary: String,
    playbackMode: PlaybackMode,
    hasChannels: Boolean,
    isCarConnected: Boolean,
    isPlaying: Boolean,
    isIptvLineActive: Boolean,
    dataSaverEnabled: Boolean,
    statusMessage: String,
    showPhonePreview: Boolean,
    onTogglePreview: () -> Unit,
    onToggleDataSaver: () -> Unit,
    onStopIptvLine: () -> Unit,
    onToggleCarKokpit: () -> Unit,
    onVoiceCommand: () -> Unit,
    onBack: () -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onFullscreen: () -> Unit,
    onExitApp: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF151C28)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            // 1. Satır: Bağlantı Durumu + Kota Dostu (Veri Tasarrufu) + Telefonda İzle + Sağ Üst Net "✖ Çıkış" Butonu
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (isCarConnected) Color(0xFF22C55E) else Color(0xFFF59E0B))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCarConnected) "Araç Bağlı" else "Telefon",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isCarConnected) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 🍃 Tek Tuşla Mobil İnternet Veri Tasarrufu (Kota Dostu) Modu Butonu
                Surface(
                    color = if (dataSaverEnabled) Color(0xFF14532D) else Color(0xFF1E293B),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clickable { onToggleDataSaver() }
                ) {
                    Text(
                        text = if (dataSaverEnabled) "🍃 Kota: AÇIK" else "🍃 Kota: Kapalı",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (dataSaverEnabled) Color(0xFF4ADE80) else Color(0xFFCBD5E1),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }

                if (!isCarConnected && hasChannels && playbackMode == PlaybackMode.IPTV) {
                    Surface(
                        color = if (showPhonePreview) Color(0xFF1E3A8A) else Color(0xFF1E293B),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clickable { onTogglePreview() }
                            .padding(end = 6.dp)
                    ) {
                        Text(
                            text = if (showPhonePreview) "📺 Gizle" else "📺 Test İzle",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF93C5FD),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }

                Surface(
                    color = Color(0xFF3B1219),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.clickable { onExitApp() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Çıkış",
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Çıkış",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF87171),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 2. Satır: Tek-Cihaz IPTV Ban Koruması Bandı
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isIptvLineActive) Color(0xFF1E293B) else Color(0xFF0F291E))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isIptvLineActive) {
                        "🟢 IPTV Hattı Açık (1 Aktif Bağlantı)"
                    } else {
                        "🛡️ IPTV Hattı Kapalı (Ban Koruması Devrede)"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isIptvLineActive) Color(0xFF38BDF8) else Color(0xFF4ADE80),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (isIptvLineActive) {
                    Text(
                        text = "⏹ Hattı Kes",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF87171),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clickable { onStopIptvLine() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 3. Satır: Çalan Kanal / Medya Başlığı + Sürüm Rozeti
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = currentSummary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = Color(0xFF1E293B),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = statusMessage,
                fontSize = 11.sp,
                color = Color(0xFF94A3B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            // 4. Satır: Sıkışmayan, Tek Satır Kompakt Medya Kontrol Barı
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleCarKokpit, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Dashboard,
                        contentDescription = "Araçta Kokpit",
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onVoiceCommand, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Mic,
                        contentDescription = "Sesli Komut",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Geri",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onPrev, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        contentDescription = "Önceki",
                        modifier = Modifier.size(22.dp)
                    )
                }

                Button(
                    onClick = onPlayPause,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPlaying) "Durdur" else "Oynat",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.SkipNext,
                        contentDescription = "Sonraki",
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onFullscreen, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Fullscreen,
                        contentDescription = "Ekran Oranı",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun IptvAndXtreamTabScreen(
    controller: AutoKokpitController,
    channels: List<IptvChannel>,
    currentChannel: IptvChannel
) {
    val context = LocalContext.current
    var isSetupExpanded by remember(channels.isEmpty()) { mutableStateOf(channels.isEmpty()) }
    var sourceInputTab by remember { mutableIntStateOf(0) } // 0: M3U Link, 1: Xtream Hesabı
    var m3uUrlInput by remember { mutableStateOf(controller.repository.getSavedM3uUrl()) }

    val savedXtream = remember { controller.repository.getXtreamCredentials() }
    var xtreamServer by remember { mutableStateOf(savedXtream.serverUrl) }
    var xtreamUser by remember { mutableStateOf(savedXtream.username) }
    var xtreamPass by remember { mutableStateOf(savedXtream.password) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<StreamCategoryType?>(null) }
    var selectedCategory by remember { mutableStateOf("Tümü") }
    var showRawM3uDialog by remember { mutableStateOf(false) }
    var showCategoryVisibilityDialog by remember { mutableStateOf(false) }
    var rawM3uText by remember { mutableStateOf("") }

    val favoriteIds by controller.favoriteIds.collectAsState()
    val hiddenCategories by controller.hiddenCategories.collectAsState()

    val allGroups = remember(channels) {
        channels.map { it.group.ifBlank { "Genel" } }.distinct()
    }

    val visibleCategories = remember(allGroups, hiddenCategories) {
        listOf("Tümü", "⭐ Favoriler") + allGroups.filter { it !in hiddenCategories }
    }

    val filteredChannels = remember(
        channels,
        searchQuery,
        selectedCategory,
        selectedTypeFilter,
        favoriteIds,
        hiddenCategories
    ) {
        channels.filter { ch ->
            val groupVisible = ch.group !in hiddenCategories || selectedCategory == "⭐ Favoriler"
            val matchesType = selectedTypeFilter == null || ch.categoryType == selectedTypeFilter
            val matchesCategory = when (selectedCategory) {
                "Tümü" -> true
                "⭐ Favoriler" -> ch.id in favoriteIds
                else -> ch.group.equals(selectedCategory, ignoreCase = true)
            }
            val matchesSearch = searchQuery.isBlank() ||
                ch.name.contains(searchQuery, ignoreCase = true) ||
                ch.group.contains(searchQuery, ignoreCase = true)
            groupVisible && matchesType && matchesCategory && matchesSearch
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        // 1. Kullanıcı Dostu, Katlanabilir M3U Link & Xtream Hesap Ekleme Kartı
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF151C28)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isSetupExpanded = !isSetupExpanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "➕ IPTV Listesi (M3U / Xtream) Ekle",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = Color(0xFFFBBF24),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isSetupExpanded) {
                                    "M3U linkinizi yapıştırın veya Xtream hesap bilgilerinizi girin"
                                } else {
                                    "Yeni liste yüklemek veya değiştirmek için buraya dokunun"
                                },
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Icon(
                            imageVector = if (isSetupExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Aç / Kapat",
                            tint = Color(0xFFFBBF24)
                        )
                    }

                    AnimatedVisibility(visible = isSetupExpanded) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            // İki Net Sekme Butonu (%50 - %50 genişlik)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { sourceInputTab = 0 },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (sourceInputTab == 0) Color(0xFFF59E0B) else Color(0xFF1E293B)
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "🔗 M3U Linki",
                                        color = if (sourceInputTab == 0) Color.Black else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                Button(
                                    onClick = { sourceInputTab = 1 },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (sourceInputTab == 1) Color(0xFFF59E0B) else Color(0xFF1E293B)
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "🔑 Xtream Hesabı",
                                        color = if (sourceInputTab == 1) Color.Black else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (sourceInputTab == 0) {
                                OutlinedTextField(
                                    value = m3uUrlInput,
                                    onValueChange = { m3uUrlInput = it },
                                    label = { Text("M3U Linkini (.m3u / .m3u8) Buraya Yapıştırın") },
                                    placeholder = { Text("http://sunucu.com:8080/get.php?username=...") },
                                    singleLine = true,
                                    colors = kokpitTextFieldColors(),
                                    trailingIcon = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (m3uUrlInput.isNotEmpty()) {
                                                IconButton(onClick = { m3uUrlInput = "" }) {
                                                    Icon(Icons.Default.Clear, contentDescription = "Temizle")
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    val clip = readClipboardText(context)
                                                    if (clip.isNotEmpty()) m3uUrlInput = clip
                                                }
                                            ) {
                                                Icon(
                                                    Icons.Default.ContentPaste,
                                                    contentDescription = "Panodan Yapıştır",
                                                    tint = Color(0xFFF59E0B)
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            controller.refreshPlaylistFromUrl(m3uUrlInput) { ok, _ ->
                                                if (ok) isSetupExpanded = false
                                            }
                                        },
                                        modifier = Modifier.weight(1.3f),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Kanalları Yükle",
                                            color = Color.Black,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = { showRawM3uDialog = true },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Metin Ekle", maxLines = 1, softWrap = false, fontSize = 12.sp)
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = xtreamServer,
                                    onValueChange = { xtreamServer = it },
                                    label = { Text("Sunucu Adresi (URL : Port)") },
                                    placeholder = { Text("http://sunucu.com:8080") },
                                    singleLine = true,
                                    colors = kokpitTextFieldColors(),
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                val clip = readClipboardText(context)
                                                if (clip.isNotEmpty()) xtreamServer = clip
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.ContentPaste,
                                                contentDescription = "Yapıştır",
                                                tint = Color(0xFFF59E0B)
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = xtreamUser,
                                        onValueChange = { xtreamUser = it },
                                        label = { Text("Kullanıcı Adı") },
                                        singleLine = true,
                                        colors = kokpitTextFieldColors(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = xtreamPass,
                                        onValueChange = { xtreamPass = it },
                                        label = { Text("Şifre") },
                                        singleLine = true,
                                        colors = kokpitTextFieldColors(),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Button(
                                    onClick = {
                                        controller.refreshFromXtream(
                                            XtreamCredentials(xtreamServer, xtreamUser, xtreamPass)
                                        ) { ok, _ ->
                                            if (ok) isSetupExpanded = false
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Xtream Hesabına Bağlan & Yükle",
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            if (channels.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        m3uUrlInput = ""
                                        xtreamServer = ""
                                        xtreamUser = ""
                                        xtreamPass = ""
                                        controller.clearAllChannels()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Yüklü Kanal Listesini Temizle", color = Color(0xFFF87171), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (channels.isEmpty()) {
            // Henüz hiç kanal eklenmediğinde gösterilecek şık bilgi ve yasal uyarı kartı
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "📺 Henüz IPTV Kanal Listesi Yüklenmedi",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = Color(0xFFFBBF24)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Yukarıdaki kutuya kendi M3U linkinizi (.m3u / .m3u8), #EXTM3U metninizi veya Xtream Codes hesap bilgilerinizi girerek kanallarınızı yükleyebilirsiniz.\n\nKanallar yüklendiğinde araç ekranında Spor, Ulusal, Haber, Sinema gibi kategoriler halinde otomatik listelenir.",
                            fontSize = 12.sp,
                            color = Color(0xFFCBD5E1)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "ℹ️ Yasal Bilgilendirme: AutoKokpit yalnızca bir medya oynatıcı arayüzüdür; içerisinde hiçbir yerleşik TV kanalı, radyo veya medya yayını barındırmaz.",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }
        } else {
            // 2. Arama Kutusu + Kategori Gizle/Göster Butonu
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Kanal, Film veya Dizi Ara") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Temizle")
                                }
                            }
                        },
                        singleLine = true,
                        colors = kokpitTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedButton(
                        onClick = { showCategoryVisibilityDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp)
                    ) {
                        Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Gizle (${hiddenCategories.size})",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 3. Canlı TV / Filmler / Diziler & Kategori Sekmeleri
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedTypeFilter == null,
                            onClick = { selectedTypeFilter = null },
                            label = { Text("Tümü (${channels.size})", maxLines = 1, softWrap = false) }
                        )
                        StreamCategoryType.entries.forEach { type ->
                            FilterChip(
                                selected = selectedTypeFilter == type,
                                onClick = {
                                    selectedTypeFilter = if (selectedTypeFilter == type) null else type
                                },
                                label = { Text(type.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        visibleCategories.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                label = { Text(category, maxLines = 1, softWrap = false) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFFF59E0B),
                                    selectedLabelColor = Color.Black
                                )
                            )
                        }
                    }
                }
            }

            // 4. Kanal Listesi
            items(filteredChannels, key = { it.id }) { channel ->
                val isSelected = channel.id == currentChannel.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { controller.selectChannel(channel) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) Color(0xFF2B2111) else Color(0xFF151C28)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = channel.name,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color(0xFFFBBF24) else Color.White,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${channel.group} • ${channel.categoryType.label}",
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { controller.toggleFavoriteChannel(channel.id) }) {
                            val isFav = channel.id in favoriteIds
                            Icon(
                                imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "Favori",
                                tint = if (isFav) Color(0xFFFBBF24) else Color(0xFF94A3B8)
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = "Araçta Oynat",
                            tint = if (isSelected) Color(0xFFF59E0B) else Color(0xFF94A3B8)
                        )
                    }
                }
            }
        }
    }

    if (showCategoryVisibilityDialog) {
        AlertDialog(
            onDismissRequest = { showCategoryVisibilityDialog = false },
            title = { Text("👁️ Kategorileri Gizle / Göster") },
            text = {
                Column(modifier = Modifier.height(340.dp)) {
                    Text(
                        text = "Gizlediğiniz yabancı ülke/kategori grupları araç ekranında kalabalık yapmaz:",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.weight(1f)) {
                        items(allGroups) { grp ->
                            val isHidden = grp in hiddenCategories
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { controller.toggleHiddenCategory(grp) }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = grp,
                                    color = if (isHidden) Color(0xFF64748B) else Color.White,
                                    fontWeight = if (isHidden) FontWeight.Normal else FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null,
                                    tint = if (isHidden) Color(0xFFF87171) else Color(0xFF4ADE80)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showCategoryVisibilityDialog = false }) {
                    Text("Tamam")
                }
            },
            dismissButton = {
                TextButton(onClick = { controller.restoreAllHiddenCategories() }) {
                    Text("Tümünü Göster")
                }
            }
        )
    }

    if (showRawM3uDialog) {
        AlertDialog(
            onDismissRequest = { showRawM3uDialog = false },
            title = { Text("#EXTM3U Metni Yapıştır") },
            text = {
                OutlinedTextField(
                    value = rawM3uText,
                    onValueChange = { rawM3uText = it },
                    label = { Text("#EXTM3U İçeriği") },
                    placeholder = {
                        Text("#EXTM3U\n#EXTINF:-1 group-title=\"Ulusal\",Kanal Adı\nhttps://.../stream.m3u8")
                    },
                    colors = kokpitTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        controller.importRawM3u(rawM3uText)
                        showRawM3uDialog = false
                        isSetupExpanded = false
                    }
                ) {
                    Text("Kanalları Ekle")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRawM3uDialog = false }) {
                    Text("İptal")
                }
            }
        )
    }
}

@Composable
fun YouTubeAndWebTabScreen(
    controller: AutoKokpitController,
    currentUrl: String
) {
    val context = LocalContext.current
    var searchOrUrlInput by remember { mutableStateOf("") }
    var showPhoneYouTubeBrowser by remember { mutableStateOf(false) }
    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var newShortcutTitle by remember { mutableStateOf("") }
    var newShortcutUrl by remember { mutableStateOf("") }
    var browserStartUrl by remember {
        mutableStateOf("https://accounts.google.com/ServiceLogin?service=youtube&continue=https://m.youtube.com")
    }

    val isSignedIn by controller.isYouTubeSignedIn.collectAsState()
    val sponsorBlockEnabled by controller.sponsorBlockEnabled.collectAsState()
    val shortcuts by controller.webShortcuts.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. YouTube Hesap Girişi + AdBlock + SponsorBlock Kartı
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isSignedIn) Color(0xFF12261E) else Color(0xFF151C28)
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isSignedIn) Icons.Default.CheckCircle else Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = if (isSignedIn) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSignedIn) "YouTube Hesabı Bağlı" else "YouTube Hesabı Bağlı Değil",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (isSignedIn) Color(0xFF4ADE80) else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isSignedIn) {
                        TextButton(onClick = { controller.signOutYouTube() }) {
                            Text("Çıkış Yap", fontSize = 12.sp, color = Color(0xFFF87171), maxLines = 1, softWrap = false)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "🛡️ SponsorBlock (Sponsor reklamlarını atla)",
                        fontSize = 12.sp,
                        color = Color(0xFFE2E8F0),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = sponsorBlockEnabled,
                        onCheckedChange = { controller.setSponsorBlockEnabled(it) }
                    )
                }

                Button(
                    onClick = {
                        browserStartUrl = if (isSignedIn) {
                            "https://m.youtube.com"
                        } else {
                            "https://accounts.google.com/ServiceLogin?service=youtube&continue=https://m.youtube.com"
                        }
                        showPhoneYouTubeBrowser = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSignedIn) Color(0xFF2563EB) else Color(0xFFF59E0B)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = if (isSignedIn) Color.White else Color.Black
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSignedIn) "Telefonda YouTube'a Göz At" else "YouTube Hesabımla Giriş Yap",
                        color = if (isSignedIn) Color.White else Color.Black,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 2. Doğrudan Video Arama, İleri/Geri Sarma ve Kalite/Hız Kartı
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151C28)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "YouTube Arama & Web Video Linki",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = searchOrUrlInput,
                    onValueChange = { searchOrUrlInput = it },
                    label = { Text("YouTube'da Ara veya Video Linki Yapıştır") },
                    placeholder = { Text("Örn: Türkçe Pop 2026 veya https://...") },
                    singleLine = true,
                    colors = kokpitTextFieldColors(),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchOrUrlInput.isNotEmpty()) {
                                IconButton(onClick = { searchOrUrlInput = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Temizle")
                                }
                            }
                            IconButton(
                                onClick = {
                                    val clip = readClipboardText(context)
                                    if (clip.isNotEmpty()) searchOrUrlInput = clip
                                }
                            ) {
                                Icon(
                                    Icons.Default.ContentPaste,
                                    contentDescription = "Yapıştır",
                                    tint = Color(0xFFF59E0B)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (searchOrUrlInput.isNotBlank()) {
                                controller.switchToYouTube(searchOrUrlInput)
                            } else {
                                controller.switchToYouTube("https://m.youtube.com")
                            }
                        },
                        modifier = Modifier.weight(1.3f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Araçta Aç", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }

                    OutlinedButton(
                        onClick = {
                            controller.switchToYouTube()
                            controller.toggleFullscreenOrAspectRatio()
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Fullscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ekran Oranı", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { controller.seekMedia(-15) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("⏪ -15 sn", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { controller.seekMedia(15) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("⏩ +15 sn", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { controller.seekMedia(60) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("⏩ +1 dk", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { controller.openYouTubeQualitySettings() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("⚙️ Kalite / Ayarlar", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { controller.cycleYouTubeSpeed() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("⚡ Hız (1x - 2x)", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Aktif Sayfa: $currentUrl",
                    fontSize = 11.sp,
                    color = Color(0xFF38BDF8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 3. Web & YouTube Kısayol Rafı
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🌐 Hızlı YouTube & Web Kısayolları",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = { showAddShortcutDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Site Ekle", fontSize = 12.sp, maxLines = 1, softWrap = false)
            }
        }

        shortcuts.forEach { shortcut ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { controller.switchToYouTube(shortcut.url) },
                colors = CardDefaults.cardColors(containerColor = Color(0xFF151C28)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "▶️ ${shortcut.title}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = shortcut.subtitle,
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.DirectionsCar,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B)
                    )
                }
            }
        }
    }

    if (showAddShortcutDialog) {
        AlertDialog(
            onDismissRequest = { showAddShortcutDialog = false },
            title = { Text("Yeni Web / Video Sitesi Kısayolu") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newShortcutTitle,
                        onValueChange = { newShortcutTitle = it },
                        label = { Text("Kısayol Adı (Örn: Film Sitesi)") },
                        colors = kokpitTextFieldColors(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newShortcutUrl,
                        onValueChange = { newShortcutUrl = it },
                        label = { Text("Web Adresi (https://...)") },
                        colors = kokpitTextFieldColors(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newShortcutUrl.isNotBlank()) {
                            controller.addWebShortcut(newShortcutTitle, newShortcutUrl)
                            newShortcutTitle = ""
                            newShortcutUrl = ""
                            showAddShortcutDialog = false
                        }
                    }
                ) {
                    Text("Ekle")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddShortcutDialog = false }) {
                    Text("İptal")
                }
            }
        )
    }

    if (showPhoneYouTubeBrowser) {
        YouTubePhoneLoginDialog(
            initialUrl = browserStartUrl,
            onSendUrlToCar = { url ->
                controller.syncYouTubeSession(targetUrl = url)
                showPhoneYouTubeBrowser = false
            },
            onDismissAndSync = {
                controller.syncYouTubeSession(targetUrl = null)
                showPhoneYouTubeBrowser = false
            }
        )
    }
}

@Composable
fun NavigationAndAssistantTabScreen(
    controller: AutoKokpitController,
    onTriggerVoice: () -> Unit
) {
    val context = LocalContext.current
    val voiceLog by controller.voiceAssistantLog.collectAsState()
    val parkedLoc by controller.parkedLocation.collectAsState()

    var greetingEnabled by remember { mutableStateOf(controller.repository.isVoiceGreetingEnabled()) }
    var navDestinationInput by remember { mutableStateOf("") }
    var eqPreset by remember { mutableStateOf(controller.assistantManager.currentEqPresetName) }
    var bassEnabled by remember { mutableStateOf(controller.assistantManager.isBassBoostEnabled) }
    var volBoostEnabled by remember { mutableStateOf(controller.assistantManager.isVolumeBoostEnabled) }
    var telegramAutoPark by remember { mutableStateOf(controller.repository.isTelegramAutoParkEnabled()) }
    var telegramBotToken by remember { mutableStateOf(controller.repository.getTelegramBotToken()) }
    var telegramChatId by remember { mutableStateOf(controller.repository.getTelegramChatId()) }
    var telegramStatusMsg by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Türkçe Sesli Komut & Yapay Zeka Asistanı Kartı
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151C28)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "🎙️ AutoKokpit Türkçe Sesli Komut & AI Asistan",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(0xFF38BDF8)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = voiceLog,
                    fontSize = 12.sp,
                    color = Color(0xFFFBBF24),
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onTriggerVoice,
                        modifier = Modifier.weight(1.2f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Konuş & Aç", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { controller.assistantManager.speakWelcomeGreetingIfEnabled() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("🔊 Karşılama Test", maxLines = 1, softWrap = false, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Araca bağlanınca sesli karşıla (\"Hoş geldiniz, AutoKokpit hazır!\")",
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = greetingEnabled,
                        onCheckedChange = {
                            greetingEnabled = it
                            controller.repository.setVoiceGreetingEnabled(it)
                        }
                    )
                }
            }
        }

        // 2. Ses Efektleri: Ekolayzır + Bass Boost + Ses Yükseltici
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151C28)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "🎛️ Araç Ses Güçlendirici & Ekolayzır",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { eqPreset = controller.assistantManager.cycleEqPreset() },
                        modifier = Modifier.weight(1.2f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Equalizer, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("EQ: $eqPreset", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { bassEnabled = controller.assistantManager.toggleBassBoost() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (bassEnabled) "🔊 Bass: Açık" else "Bass: Kapalı",
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    OutlinedButton(
                        onClick = { volBoostEnabled = controller.assistantManager.toggleVolumeBoost() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (volBoostEnabled) "🚀 +Ses: Açık" else "+Ses: Kapalı",
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 3. "Arabam Nerede?" (Otomatik Park Konumu & Telegram Bildirimi)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF151C28)),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color(0xFF10B981))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "📍 Arabam Nerede? & ✈️ Telegram",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            controller.captureAndSendParkLocationManual(sendTelegram = false) { msg ->
                                telegramStatusMsg = msg
                            }
                        }
                    ) {
                        Text("Kaydet", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }
                }

                val loc = parkedLoc
                if (loc != null) {
                    val dateStr = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                        .format(Date(loc.timestampMillis))
                    Text(
                        text = "Son Park: $dateStr (${"%.5f".format(loc.latitude)}, ${"%.5f".format(loc.longitude)})",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val uri = Uri.parse("google.navigation:q=${loc.latitude},${loc.longitude}&mode=w")
                                val mapIntent = Intent(Intent.ACTION_VIEW, uri)
                                runCatching { context.startActivity(mapIntent) }
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("🗺️ Arabama Yürü", fontSize = 11.sp, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = {
                                telegramStatusMsg = "✈️ Telegram'a gönderiliyor..."
                                controller.assistantManager.sendParkedLocationToTelegram(loc) { _, msg ->
                                    telegramStatusMsg = msg
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text("✈️ Telegram'a At", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                } else {
                    Text(
                        text = "Araç kontağı kapandığında park konumunuz otomatik kaydedilir ve açıksa Telegram'a gönderilir.",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "✈️ Araç kapanınca Telegram'a otomatik konum at",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF38BDF8),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = telegramAutoPark,
                        onCheckedChange = {
                            telegramAutoPark = it
                            controller.repository.setTelegramAutoParkEnabled(it)
                        }
                    )
                }

                OutlinedTextField(
                    value = telegramBotToken,
                    onValueChange = {
                        telegramBotToken = it
                        controller.repository.saveTelegramBotToken(it)
                    },
                    label = { Text("Telegram Bot Token (@BotFather)") },
                    singleLine = true,
                    colors = kokpitTextFieldColors(),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val clip = readClipboardText(context)
                                if (clip.isNotBlank()) {
                                    telegramBotToken = clip
                                    controller.repository.saveTelegramBotToken(clip)
                                }
                            }
                        ) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Yapıştır", tint = Color(0xFF10B981))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = telegramChatId,
                        onValueChange = {
                            telegramChatId = it
                            controller.repository.saveTelegramChatId(it)
                        },
                        label = { Text("Telegram Chat ID") },
                        singleLine = true,
                        colors = kokpitTextFieldColors(),
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedButton(
                        onClick = {
                            telegramStatusMsg = "🔍 Chat ID aranıyor..."
                            controller.assistantManager.detectTelegramChatIdFromBot(telegramBotToken) { ok, res ->
                                if (ok) {
                                    telegramChatId = res
                                    telegramStatusMsg = "✅ Chat ID bulundu: $res"
                                } else {
                                    telegramStatusMsg = res
                                }
                            }
                        },
                        modifier = Modifier.weight(0.75f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp)
                    ) {
                        Text("🔍 ID Bul", fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        telegramStatusMsg = "✈️ Test park konumu Telegram'a gönderiliyor..."
                        controller.captureAndSendParkLocationManual(sendTelegram = true) { msg ->
                            telegramStatusMsg = msg
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("✈️ Şu Anki Konumu Telegram'a Test Gönder", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }

                if (telegramStatusMsg.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = telegramStatusMsg,
                        fontSize = 11.sp,
                        color = Color(0xFFFBBF24),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun CarTouchpadRemoteScreen(
    controller: AutoKokpitController,
    playbackMode: PlaybackMode
) {
    val activeTheme by controller.kokpitTheme.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = { controller.toggleKokpitOverlayOnCar() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.Dashboard, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Kokpit", maxLines = 1, softWrap = false, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { controller.toggleSplitMapOnCar() },
                modifier = Modifier.weight(1.2f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Harita (Arkada Çal)", color = Color.White, maxLines = 1, softWrap = false, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { controller.toggleCarKeyboardOverlay() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.Keyboard, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Klavye", maxLines = 1, softWrap = false, fontSize = 11.sp)
            }
        }

        // Kokpit Teması Seçici
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            KokpitTheme.entries.forEach { theme ->
                FilterChip(
                    selected = activeTheme == theme,
                    onClick = { controller.setKokpitTheme(theme) },
                    label = { Text("🎨 ${theme.title}", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF151C28))
                .border(2.dp, Color(0xFF334155), RoundedCornerShape(18.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        controller.moveCarCursor(dragAmount.x * 1.35f, dragAmount.y * 1.35f)
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { controller.clickCarCursor() },
                        onDoubleTap = { controller.toggleFullscreenOrAspectRatio() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.TouchApp,
                    contentDescription = null,
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Sürükle: İmleci Taşı • Tek Dokun: Tıkla • Çift Dokun: Oran",
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8)
                )
                Text(
                    text = "Aktif Mod: ${playbackMode.name}",
                    fontSize = 12.sp,
                    color = Color(0xFF38BDF8)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { controller.navigateBack() },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Geri", maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { controller.scrollCarWeb(-320f) },
                modifier = Modifier.weight(1f)
            ) {
                Text("▲ Yukarı", maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { controller.scrollCarWeb(320f) },
                modifier = Modifier.weight(1f)
            ) {
                Text("▼ Aşağı", maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { controller.seekMedia(-15) },
                modifier = Modifier.weight(1f)
            ) {
                Text("⏪ -15 sn", maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { controller.seekMedia(15) },
                modifier = Modifier.weight(1f)
            ) {
                Text("⏩ +15 sn", maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = { controller.toggleFullscreenOrAspectRatio() },
                modifier = Modifier.weight(1f)
            ) {
                Text("📐 Oran", maxLines = 1, softWrap = false, fontSize = 12.sp)
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePhoneLoginDialog(
    initialUrl: String,
    onSendUrlToCar: (String) -> Unit,
    onDismissAndSync: () -> Unit
) {
    var activeWebUrl by remember { mutableStateOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Dialog(
        onDismissRequest = onDismissAndSync,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0B0F17)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF151C28))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            val wv = webViewRef
                            if (wv != null && wv.canGoBack()) {
                                wv.goBack()
                            } else {
                                onDismissAndSync()
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri", tint = Color.White)
                    }

                    Button(
                        onClick = {
                            CookieManager.getInstance().flush()
                            onSendUrlToCar(activeWebUrl)
                        }
                    ) {
                        Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Araçta Aç", fontSize = 12.sp, maxLines = 1, softWrap = false)
                    }

                    TextButton(onClick = onDismissAndSync) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = Color(0xFF4ADE80))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kaydet", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                loadWithOverviewMode = true
                                useWideViewPort = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                userAgentString =
                                    "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"
                            }
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank()) {
                                        activeWebUrl = url
                                    }
                                    CookieManager.getInstance().flush()
                                }
                            }

                            loadUrl(initialUrl)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}
