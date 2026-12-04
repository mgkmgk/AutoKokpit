package com.autokokpit.player.player

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import com.autokokpit.player.data.KokpitRepository
import com.autokokpit.player.data.ParkedLocation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class NavStep(
    val instructionTr: String,
    val roadName: String,
    val distanceMeters: Double,
    val lat: Double,
    val lon: Double,
    var announced500m: Boolean = false,
    var announced120m: Boolean = false
)

data class ActiveRouteData(
    val destinationTitle: String,
    val destLat: Double,
    val destLon: Double,
    val totalDistanceKm: Double,
    val totalDurationMin: Int,
    val geoJsonCoordsJs: String,
    val steps: List<NavStep>
)

class KokpitAssistantManager(
    private val context: Context,
    private val repository: KokpitRepository,
    private val scope: CoroutineScope
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var lastPartialSpeech: String = ""

    private var locationListener: LocationListener? = null
    private var activeRoute: ActiveRouteData? = null
    private var currentStepIndex: Int = 0
    var lastKnownLat: Double = 39.9255
        private set
    var lastKnownLon: Double = 32.8663
        private set
    var lastKnownBearing: Float = -1f
        private set
    private var prevBearingLocation: Location? = null

    var onGpsUpdateForMap: ((Double, Double, Float, String, String) -> Unit)? = null

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    var currentEqPresetName: String = "Normal"
        private set
    var isBassBoostEnabled: Boolean = false
        private set
    var isVolumeBoostEnabled: Boolean = false
        private set

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    init {
        mainHandler.post {
            runCatching {
                tts = TextToSpeech(context.applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val trLocale = Locale("tr", "TR")
                        tts?.language = trLocale
                        isTtsReady = true
                    }
                }
            }
            seedInitialGpsLocation()
        }
    }

    @SuppressLint("MissingPermission")
    private fun seedInitialGpsLocation() {
        runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val best = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            ).mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                .maxByOrNull { it.time }
            if (best != null) {
                lastKnownLat = best.latitude
                lastKnownLon = best.longitude
                if (best.hasBearing() && best.bearing != 0f) {
                    lastKnownBearing = ((best.bearing % 360f) + 360f) % 360f
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startLiveGpsTracking() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

        if (!hasPerm) return
        mainHandler.post {
            runCatching {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                if (locationListener != null) return@post

                val listener = object : LocationListener {
                    override fun onLocationChanged(loc: Location) {
                        lastKnownLat = loc.latitude
                        lastKnownLon = loc.longitude
                        val prevLoc = prevBearingLocation
                        val movedMeters = if (prevLoc != null) prevLoc.distanceTo(loc) else Float.MAX_VALUE
                        if (loc.hasBearing() && loc.speed >= 1.5f) {
                            lastKnownBearing = ((loc.bearing % 360f) + 360f) % 360f
                            prevBearingLocation = Location(loc)
                        } else if (prevLoc != null && movedMeters >= 5f) {
                            val computedBearing = prevLoc.bearingTo(loc)
                            lastKnownBearing = ((computedBearing % 360f) + 360f) % 360f
                            prevBearingLocation = Location(loc)
                        } else if (prevLoc == null) {
                            if (loc.hasBearing() && loc.bearing != 0f) {
                                lastKnownBearing = ((loc.bearing % 360f) + 360f) % 360f
                            }
                            prevBearingLocation = Location(loc)
                        }
                        evaluateTurnByTurnVoiceProgress(loc)
                    }

                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                locationListener = listener

                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1500L, 3f, listener)
                }
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2500L, 5f, listener)
                }
            }
        }
    }

    fun stopLiveGpsTracking() {
        mainHandler.post {
            runCatching {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                locationListener?.let { lm.removeUpdates(it) }
                locationListener = null
            }
        }
    }

    private fun evaluateTurnByTurnVoiceProgress(loc: Location) {
        val speedKmh = if (loc.hasSpeed()) (loc.speed * 3.6f).roundToInt().coerceAtLeast(0) else 0
        val route = activeRoute ?: run {
            val topLabel = if (speedKmh >= 5) "Canlı 3D Sürüş" else "3D Navigasyon Hazır"
            val subLabel = if (speedKmh >= 5) "🚗 $speedKmh km/s • Hedef için 🔍" else "📍 Canlı 3D Harita • Hedef Seç"
            onGpsUpdateForMap?.invoke(
                loc.latitude,
                loc.longitude,
                lastKnownBearing,
                topLabel,
                subLabel
            )
            return
        }

        val steps = route.steps
        if (currentStepIndex >= steps.size) {
            onGpsUpdateForMap?.invoke(
                loc.latitude,
                loc.longitude,
                lastKnownBearing,
                "🏁 ${route.destinationTitle}",
                "Hedefe ulaştınız"
            )
            return
        }

        val step = steps[currentStepIndex]
        val distResult = FloatArray(1)
        Location.distanceBetween(loc.latitude, loc.longitude, step.lat, step.lon, distResult)
        val distMeters = distResult[0].roundToInt()

        val destDistResult = FloatArray(1)
        Location.distanceBetween(loc.latitude, loc.longitude, route.destLat, route.destLon, destDistResult)
        val remainingKm = (destDistResult[0] / 1000.0)
        val remainingMin = ((remainingKm / 55.0) * 60.0).roundToInt().coerceAtLeast(1)

        val topHud = "${distMeters} m sonra ${step.instructionTr}"
        val subHud = "🎯 ${route.destinationTitle} • %.1f km • ~%d dk".format(remainingKm, remainingMin)

        onGpsUpdateForMap?.invoke(loc.latitude, loc.longitude, lastKnownBearing, topHud, subHud)

        if (!step.announced500m && distMeters in 320..560) {
            step.announced500m = true
            speakText("$distMeters metre sonra ${step.instructionTr}")
        }

        if (!step.announced120m && distMeters <= 135) {
            step.announced120m = true
            speakText("Şimdi ${step.instructionTr}")
        }

        if (distMeters <= 38) {
            currentStepIndex++
            if (currentStepIndex >= steps.size) {
                speakText("${route.destinationTitle} hedefinize ulaştınız.")
            }
        }
    }

    fun searchAndStartVoiceNavigation(
        destinationQuery: String,
        onStatus: (String) -> Unit,
        onRouteReady: (ActiveRouteData) -> Unit
    ) {
        val cleanQuery = destinationQuery.trim()
        if (cleanQuery.isEmpty()) return

        seedInitialGpsLocation()
        startLiveGpsTracking()
        onStatus("🗺️ '$cleanQuery' için rota hesaplanıyor...")

        scope.launch {
            val routeResult = withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = Uri.encode(cleanQuery)
                    val geoUrl = "https://nominatim.openstreetmap.org/search?format=json&limit=1&accept-language=tr&q=$encoded"
                    val geoReq = Request.Builder()
                        .url(geoUrl)
                        .header("User-Agent", "AutoKokpit/2.0 (Android Auto Navigation)")
                        .build()

                    var destLat = 0.0
                    var destLon = 0.0
                    var displayTitle = cleanQuery

                    httpClient.newCall(geoReq).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        val arr = JSONArray(body)
                        if (arr.length() == 0) {
                            error("'$cleanQuery' konumu bulunamadı")
                        }
                        val first = arr.getJSONObject(0)
                        destLat = first.getString("lat").toDouble()
                        destLon = first.getString("lon").toDouble()
                        displayTitle = first.optString("display_name", cleanQuery)
                            .substringBefore(",")
                            .ifBlank { cleanQuery }
                    }

                    val startLat = lastKnownLat
                    val startLon = lastKnownLon
                    val osrmUrl = "https://router.project-osrm.org/route/v1/driving/$startLon,$startLat;$destLon,$destLat?overview=full&geometries=geojson&steps=true"
                    val osrmReq = Request.Builder()
                        .url(osrmUrl)
                        .header("User-Agent", "AutoKokpit/2.0")
                        .build()

                    httpClient.newCall(osrmReq).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        val json = JSONObject(body)
                        val routes = json.optJSONArray("routes")
                        if (routes == null || routes.length() == 0) {
                            error("Bu hedefe karayolu rotası oluşturulamadı")
                        }
                        val r0 = routes.getJSONObject(0)
                        val totalDistKm = r0.optDouble("distance", 0.0) / 1000.0
                        val totalDurMin = (r0.optDouble("duration", 0.0) / 60.0).roundToInt().coerceAtLeast(1)

                        val coordsArr = r0.getJSONObject("geometry").getJSONArray("coordinates")
                        val leafletCoords = StringBuilder("[")
                        for (i in 0 until coordsArr.length()) {
                            val pt = coordsArr.getJSONArray(i)
                            if (i > 0) leafletCoords.append(",")
                            leafletCoords.append("[${pt.getDouble(1)},${pt.getDouble(0)}]")
                        }
                        leafletCoords.append("]")

                        val navSteps = mutableListOf<NavStep>()
                        val legs = r0.optJSONArray("legs")
                        if (legs != null && legs.length() > 0) {
                            val stepsArr = legs.getJSONObject(0).optJSONArray("steps")
                            if (stepsArr != null) {
                                for (s in 0 until stepsArr.length()) {
                                    val st = stepsArr.getJSONObject(s)
                                    val dist = st.optDouble("distance", 0.0)
                                    val road = st.optString("name", "").trim()
                                    val man = st.getJSONObject("maneuver")
                                    val type = man.optString("type", "")
                                    val modifier = man.optString("modifier", "")
                                    val locArr = man.getJSONArray("location")
                                    val sLon = locArr.getDouble(0)
                                    val sLat = locArr.getDouble(1)

                                    if (type == "depart" && s == 0) continue
                                    val trText = buildTurkishManeuverText(type, modifier, road)
                                    navSteps.add(
                                        NavStep(
                                            instructionTr = trText,
                                            roadName = road,
                                            distanceMeters = dist,
                                            lat = sLat,
                                            lon = sLon
                                        )
                                    )
                                }
                            }
                        }

                        ActiveRouteData(
                            destinationTitle = displayTitle,
                            destLat = destLat,
                            destLon = destLon,
                            totalDistanceKm = totalDistKm,
                            totalDurationMin = totalDurMin,
                            geoJsonCoordsJs = leafletCoords.toString(),
                            steps = navSteps
                        )
                    }
                }
            }

            routeResult.onSuccess { route ->
                activeRoute = route
                currentStepIndex = 0
                onRouteReady(route)
                val firstStepMsg = route.steps.firstOrNull()?.let {
                    "İlk yönlendirme: ${it.instructionTr}."
                } ?: ""
                val speech = "${route.destinationTitle} için rota başlatıldı. Mesafe %.1f kilometre, tahmini süre %d dakika. $firstStepMsg".format(
                    Locale("tr", "TR"),
                    route.totalDistanceKm,
                    route.totalDurationMin
                )
                onStatus("🗺️ Rota Aktif: ${route.destinationTitle} (%.1f km • %d dk)".format(route.totalDistanceKm, route.totalDurationMin))
                speakText(speech)
            }.onFailure { err ->
                val msg = "Rota hatası: ${err.localizedMessage ?: "Hedef bulunamadı"}"
                onStatus("⚠️ $msg")
                speakText("Hedef bulunamadı, lütfen tekrar söyleyin.")
            }
        }
    }

    fun getActiveDestination(): Triple<Double, Double, String>? {
        val r = activeRoute ?: return null
        return Triple(r.destLat, r.destLon, r.destinationTitle)
    }

    private fun buildTurkishManeuverText(type: String, modifier: String, road: String): String {
        val roadSuffix = if (road.isNotBlank()) "$road yönüne " else ""
        return when {
            type == "arrive" -> "hedefinize ulaşacaksınız"
            type == "roundabout" || type == "rotary" -> "kavşaktan ${roadSuffix}dönün"
            modifier.contains("sharp right") -> "${roadSuffix}keskin sağa dönün"
            modifier.contains("slight right") -> "${roadSuffix}hafif sağdan devam edin"
            modifier.contains("right") -> "${roadSuffix}sağa dönün"
            modifier.contains("sharp left") -> "${roadSuffix}keskin sola dönün"
            modifier.contains("slight left") -> "${roadSuffix}hafif soldan devam edin"
            modifier.contains("left") -> "${roadSuffix}sola dönün"
            modifier.contains("uturn") -> "${roadSuffix}U dönüşü yapın"
            else -> "${roadSuffix}düz devam edin"
        }
    }

    fun attachAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        runCatching {
            equalizer?.release()
            bassBoost?.release()
            loudnessEnhancer?.release()

            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = isBassBoostEnabled
                if (strengthSupported) setStrength(if (isBassBoostEnabled) 750.toShort() else 0)
            }
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                enabled = isVolumeBoostEnabled
                setTargetGain(if (isVolumeBoostEnabled) 600 else 0)
            }
        }
    }

    fun cycleEqPreset(): String {
        val presets = listOf("Normal", "Pop & Vokal", "Rock & Güçlü", "Sinema & Derin", "Net Konuşma")
        val nextIdx = (presets.indexOf(currentEqPresetName) + 1) % presets.size
        currentEqPresetName = presets[nextIdx]

        runCatching {
            val eq = equalizer ?: return@runCatching
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val min = range[0].toInt()
            val max = range[1].toInt()
            val mid = (min + max) / 2
            val boost = (max - mid) / 2

            for (b in 0 until bands) {
                val level = when (currentEqPresetName) {
                    "Pop & Vokal" -> if (b in 1..3) mid + boost else mid
                    "Rock & Güçlü" -> if (b == 0 || b == bands - 1) mid + boost else mid
                    "Sinema & Derin" -> if (b <= 1) mid + (boost * 1.3).toInt() else mid + (boost / 3)
                    "Net Konuşma" -> if (b >= 2) mid + boost else mid - (boost / 2)
                    else -> mid
                }
                eq.setBandLevel(b.toShort(), level.coerceIn(min, max).toShort())
            }
        }
        return currentEqPresetName
    }

    fun toggleBassBoost(): Boolean {
        isBassBoostEnabled = !isBassBoostEnabled
        runCatching {
            bassBoost?.apply {
                enabled = isBassBoostEnabled
                if (strengthSupported) setStrength(if (isBassBoostEnabled) 800.toShort() else 0)
            }
        }
        return isBassBoostEnabled
    }

    fun toggleVolumeBoost(): Boolean {
        isVolumeBoostEnabled = !isVolumeBoostEnabled
        runCatching {
            loudnessEnhancer?.apply {
                enabled = isVolumeBoostEnabled
                setTargetGain(if (isVolumeBoostEnabled) 700 else 0)
            }
        }
        return isVolumeBoostEnabled
    }

    fun speakText(text: String) {
        if (!isTtsReady) return
        mainHandler.post {
            runCatching {
                tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "autokokpit_tts_${System.currentTimeMillis()}")
            }
        }
    }

    /**
     * Araca bağlanıldığında genel karşılama mesajı: "Hoş geldiniz, AutoKokpit hazır!"
     */
    fun speakWelcomeGreetingIfEnabled() {
        if (!repository.isVoiceGreetingEnabled()) return
        speakText("Hoş geldiniz, AutoKokpit hazır!")
    }

    @SuppressLint("MissingPermission")
    fun captureParkedLocation(note: String = "Android Auto bağlantısı kesildiğinde kaydedildi"): ParkedLocation? {
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            val bestLoc = providers
                .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
                .maxByOrNull { it.time }

            if (bestLoc != null) {
                lastKnownLat = bestLoc.latitude
                lastKnownLon = bestLoc.longitude
                repository.saveParkedLocation(bestLoc.latitude, bestLoc.longitude, note)
            } else {
                null
            }
        }.getOrNull()
    }

    fun hasMicrophonePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun startVoiceListening(
        onStatus: (String) -> Unit,
        onCommandRecognized: (String) -> Unit,
        onFinishedListening: () -> Unit = {}
    ) {
        mainHandler.post {
            if (!hasMicrophonePermission()) {
                onStatus("⚠️ Mikrofon izni gerekli: Lütfen telefon ekranında çıkan mikrofon iznini onaylayın")
                onFinishedListening()
                return@post
            }

            runCatching {
                lastPartialSpeech = ""
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
                speechRecognizer = recognizer

                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        onStatus("🎙️ DİNLİYORUM... (Kanal adı, YouTube videosu veya gideceğiniz yeri söyleyin)")
                    }

                    override fun onBeginningOfSpeech() {
                        onStatus("🎙️ Konuşmanız algılanıyor...")
                    }

                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        onStatus("⏳ Komut işleniyor...")
                    }

                    override fun onError(error: Int) {
                        onFinishedListening()
                        if (lastPartialSpeech.isNotBlank()) {
                            val captured = lastPartialSpeech.trim()
                            lastPartialSpeech = ""
                            onCommandRecognized(captured)
                            return
                        }
                        val errMsg = when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                "⚠️ Mikrofon izni verilmemiş (Telefondan izin verin)"
                            SpeechRecognizer.ERROR_AUDIO ->
                                "⚠️ Mikrofon meşgul (Araç Bluetooth/Asistan mikrofonu tutuyor olabilir)"
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "⚠️ İnternet bağlantısı zayıf, ses çözümlenemedi"
                            else -> "🎙️ Ses duyulamadı, lütfen tekrar dokunup konuşun"
                        }
                        onStatus(errMsg)
                    }

                    override fun onResults(results: Bundle?) {
                        onFinishedListening()
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.trim().orEmpty().ifEmpty { lastPartialSpeech.trim() }
                        lastPartialSpeech = ""
                        if (best.isNotEmpty()) {
                            onCommandRecognized(best)
                        } else {
                            onStatus("🎙️ Ses anlaşılamadı")
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val part = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (part.isNotEmpty()) {
                            lastPartialSpeech = part
                            onStatus("🎙️ \"$part...\"")
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "tr-TR")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
                }
                recognizer.startListening(intent)
            }.onFailure { err ->
                onFinishedListening()
                onStatus("⚠️ Ses servisi başlatılamadı: ${err.localizedMessage ?: "Google Ses Tanıma kontrol edin"}")
            }
        }
    }

    /**
     * ✈️ Araç Kapatıldığında (veya Manuel Testte) Park Konumunu Telegram'a Otomatik Gönderir
     */
    fun sendParkedLocationToTelegram(
        loc: ParkedLocation,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val token = repository.getTelegramBotToken().trim()
        val chatId = repository.getTelegramChatId().trim()
        if (token.isBlank() || chatId.isBlank()) {
            onResult?.invoke(false, "⚠️ Telegram Bot Token ve Chat ID girilmemiş")
            return
        }

        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val jsonMedia = "application/json; charset=utf-8".toMediaType()
                    val locPayload = JSONObject().apply {
                        put("chat_id", chatId)
                        put("latitude", loc.latitude)
                        put("longitude", loc.longitude)
                    }
                    val locReq = Request.Builder()
                        .url("https://api.telegram.org/bot$token/sendLocation")
                        .post(locPayload.toString().toRequestBody(jsonMedia))
                        .build()

                    httpClient.newCall(locReq).execute().use { resp ->
                        if (!resp.isSuccessful) {
                            val errBody = resp.body?.string().orEmpty().take(120)
                            error("Telegram HTTP ${resp.code}: $errBody")
                        }
                    }

                    val timeStr = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("tr", "TR"))
                        .format(java.util.Date(loc.timestampMillis))
                    val textBody = "🚗 Aracınız Park Edildi!\n🕒 $timeStr\n📍 Google Haritalar: https://maps.google.com/?q=${loc.latitude},${loc.longitude}"
                    val msgPayload = JSONObject().apply {
                        put("chat_id", chatId)
                        put("text", textBody)
                        put("disable_web_page_preview", false)
                    }
                    val msgReq = Request.Builder()
                        .url("https://api.telegram.org/bot$token/sendMessage")
                        .post(msgPayload.toString().toRequestBody(jsonMedia))
                        .build()
                    runCatching { httpClient.newCall(msgReq).execute().close() }

                    "✅ Park konumu Telegram'a gönderildi!"
                }
            }
            result.onSuccess { msg ->
                onResult?.invoke(true, msg)
            }.onFailure { err ->
                onResult?.invoke(false, "⚠️ Telegram hatası: ${err.localizedMessage ?: "Gönderilemedi"}")
            }
        }
    }

    fun detectTelegramChatIdFromBot(token: String, onResult: (Boolean, String) -> Unit) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) {
            onResult(false, "⚠️ Önce Telegram Bot Token'ı yapıştırın")
            return
        }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url("https://api.telegram.org/bot$cleanToken/getUpdates")
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) error("Bot Token geçersiz (HTTP ${resp.code})")
                        val json = JSONObject(body)
                        val arr = json.optJSONArray("result")
                        if (arr == null || arr.length() == 0) {
                            error("Henüz mesaj yok! Telegram'dan botunuza /start yazıp tekrar deneyin.")
                        }
                        var foundId = ""
                        for (i in arr.length() - 1 downTo 0) {
                            val item = arr.getJSONObject(i)
                            val msgObj = item.optJSONObject("message")
                                ?: item.optJSONObject("channel_post")
                                ?: item.optJSONObject("my_chat_member")
                            val chatObj = msgObj?.optJSONObject("chat")
                            if (chatObj != null && chatObj.has("id")) {
                                foundId = chatObj.getLong("id").toString()
                                break
                            }
                        }
                        if (foundId.isBlank()) {
                            error("Chat ID bulunamadı; botunuza Telegram'dan merhaba yazıp tekrar deneyin.")
                        }
                        foundId
                    }
                }
            }
            res.onSuccess { id ->
                repository.saveTelegramChatId(id)
                onResult(true, id)
            }.onFailure { err ->
                onResult(false, "⚠️ ${err.localizedMessage ?: "Chat ID alınamadı"}")
            }
        }
    }
}
