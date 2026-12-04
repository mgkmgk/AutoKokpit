package com.autokokpit.player.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

class KokpitRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("autokokpit_public_prefs", Context.MODE_PRIVATE)
    private val cacheFile = File(appContext.filesDir, "cached_kokpit_playlist.m3u")

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getSavedM3uUrl(): String = prefs.getString("saved_m3u_url", "") ?: ""

    fun saveM3uUrl(url: String) {
        prefs.edit().putString("saved_m3u_url", url.trim()).apply()
    }

    fun getXtreamCredentials(): XtreamCredentials {
        return XtreamCredentials(
            serverUrl = prefs.getString("xtream_server", "") ?: "",
            username = prefs.getString("xtream_user", "") ?: "",
            password = prefs.getString("xtream_pass", "") ?: ""
        )
    }

    fun saveXtreamCredentials(creds: XtreamCredentials) {
        prefs.edit()
            .putString("xtream_server", creds.serverUrl.trim())
            .putString("xtream_user", creds.username.trim())
            .putString("xtream_pass", creds.password.trim())
            .apply()
    }

    fun getLastChannelId(): String? = prefs.getString("last_channel_id", null)

    fun saveLastChannelId(id: String) {
        prefs.edit().putString("last_channel_id", id).apply()
        addRecentChannelId(id)
    }

    fun getLastYouTubeUrl(): String =
        prefs.getString("last_youtube_url", "https://m.youtube.com") ?: "https://m.youtube.com"

    fun saveLastYouTubeUrl(url: String) {
        prefs.edit().putString("last_youtube_url", url).apply()
    }

    fun getFavoriteIds(): Set<String> =
        prefs.getStringSet("favorite_channel_ids", emptySet())?.toSet() ?: emptySet()

    fun toggleFavorite(channelId: String): Set<String> {
        val current = getFavoriteIds().toMutableSet()
        if (current.contains(channelId)) {
            current.remove(channelId)
        } else {
            current.add(channelId)
        }
        prefs.edit().putStringSet("favorite_channel_ids", current).apply()
        return current
    }

    fun getHiddenCategories(): Set<String> =
        prefs.getStringSet("hidden_categories", emptySet())?.toSet() ?: emptySet()

    fun getPinnedPhoneApps(): Set<String> =
        prefs.getStringSet("pinned_phone_apps", emptySet())?.toSet() ?: emptySet()

    fun togglePinnedPhoneApp(packageName: String): Set<String> {
        val current = getPinnedPhoneApps().toMutableSet()
        if (current.contains(packageName)) {
            current.remove(packageName)
        } else {
            current.add(packageName)
        }
        prefs.edit().putStringSet("pinned_phone_apps", current).apply()
        return current
    }

    fun toggleHiddenCategory(category: String): Set<String> {
        val current = getHiddenCategories().toMutableSet()
        if (current.contains(category)) {
            current.remove(category)
        } else {
            current.add(category)
        }
        prefs.edit().putStringSet("hidden_categories", current).apply()
        return current
    }

    fun clearHiddenCategories(): Set<String> {
        prefs.edit().remove("hidden_categories").apply()
        return emptySet()
    }

    fun getRecentChannelIds(): List<String> {
        val raw = prefs.getString("recent_channel_ids", "") ?: ""
        return raw.split("|").filter { it.isNotBlank() }
    }

    private fun addRecentChannelId(channelId: String) {
        val current = getRecentChannelIds().toMutableList()
        current.remove(channelId)
        current.add(0, channelId)
        val trimmed = current.take(18)
        prefs.edit().putString("recent_channel_ids", trimmed.joinToString("|")).apply()
    }

    fun getKokpitTheme(): KokpitTheme {
        val name = prefs.getString("kokpit_theme", KokpitTheme.ALTIN.name) ?: KokpitTheme.ALTIN.name
        return runCatching { KokpitTheme.valueOf(name) }.getOrDefault(KokpitTheme.ALTIN)
    }

    fun saveKokpitTheme(theme: KokpitTheme) {
        prefs.edit().putString("kokpit_theme", theme.name).apply()
    }

    fun isVoiceGreetingEnabled(): Boolean = prefs.getBoolean("voice_greeting_enabled", true)

    fun setVoiceGreetingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("voice_greeting_enabled", enabled).apply()
    }

    fun isSponsorBlockEnabled(): Boolean = prefs.getBoolean("sponsor_block_enabled", true)

    fun setSponsorBlockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("sponsor_block_enabled", enabled).apply()
    }

    fun isDataSaverEnabled(): Boolean = prefs.getBoolean("data_saver_enabled", false)

    fun setDataSaverEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("data_saver_enabled", enabled).apply()
    }

    fun getCustomShortcuts(): List<WebShortcut> {
        val raw = prefs.getString("custom_web_shortcuts", null) ?: return DefaultKokpitCatalog.defaultWebShortcuts
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<WebShortcut>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    WebShortcut(
                        id = obj.optString("id", "web_$i"),
                        title = obj.optString("title", "Web Kısayolu"),
                        subtitle = obj.optString("subtitle", ""),
                        url = obj.optString("url", "https://m.youtube.com")
                    )
                )
            }
            if (list.isEmpty()) DefaultKokpitCatalog.defaultWebShortcuts else list
        }.getOrDefault(DefaultKokpitCatalog.defaultWebShortcuts)
    }

    fun addCustomShortcut(title: String, url: String): List<WebShortcut> {
        val current = getCustomShortcuts().toMutableList()
        val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        current.add(
            0,
            WebShortcut(
                id = "custom_${System.currentTimeMillis()}",
                title = title.trim().ifEmpty { "Web Kısayolu" },
                subtitle = normalized,
                url = normalized
            )
        )
        saveShortcutsList(current)
        return current
    }

    private fun saveShortcutsList(list: List<WebShortcut>) {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = org.json.JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("subtitle", item.subtitle)
            obj.put("url", item.url)
            arr.put(obj)
        }
        prefs.edit().putString("custom_web_shortcuts", arr.toString()).apply()
    }

    fun getParkedLocation(): ParkedLocation? {
        if (!prefs.contains("parked_lat") || !prefs.contains("parked_lon")) return null
        val lat = prefs.getString("parked_lat", null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString("parked_lon", null)?.toDoubleOrNull() ?: return null
        val time = prefs.getLong("parked_time", 0L)
        val note = prefs.getString("parked_note", "Son park konumu") ?: "Son park konumu"
        return ParkedLocation(lat, lon, time, note)
    }

    fun saveParkedLocation(lat: Double, lon: Double, note: String = "Android Auto kapanırken otomatik kaydedildi"): ParkedLocation {
        val loc = ParkedLocation(lat, lon, System.currentTimeMillis(), note)
        prefs.edit()
            .putString("parked_lat", lat.toString())
            .putString("parked_lon", lon.toString())
            .putLong("parked_time", loc.timestampMillis)
            .putString("parked_note", note)
            .apply()
        return loc
    }

    fun getTelegramBotToken(): String = prefs.getString("telegram_bot_token", "") ?: ""

    fun saveTelegramBotToken(token: String) {
        prefs.edit().putString("telegram_bot_token", token.trim()).apply()
    }

    fun getTelegramChatId(): String = prefs.getString("telegram_chat_id", "") ?: ""

    fun saveTelegramChatId(chatId: String) {
        prefs.edit().putString("telegram_chat_id", chatId.trim()).apply()
    }

    fun isTelegramAutoParkEnabled(): Boolean = prefs.getBoolean("telegram_auto_park_enabled", false)

    fun setTelegramAutoParkEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("telegram_auto_park_enabled", enabled).apply()
    }

    fun loadInitialChannels(): List<IptvChannel> {
        if (cacheFile.exists()) {
            val cached = runCatching { parseM3u(cacheFile.readText()) }.getOrNull()
            if (!cached.isNullOrEmpty()) return cached
        }
        return emptyList()
    }

    suspend fun fetchAndSaveM3uPlaylist(url: String): Result<List<IptvChannel>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "Geçerli bir http:// veya https:// M3U adresi girin"
            }
            val request = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "Mozilla/5.0 (Android 15; AutoKokpit/2.0) VLC/3.0.20")
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Sunucu hatası: HTTP ${response.code}")
                }
                val bodyText = response.body?.string().orEmpty()
                val parsed = parseM3u(bodyText)
                require(parsed.isNotEmpty()) { "M3U listesinde oynatılabilir kanal bulunamadı" }
                cacheFile.writeText(bodyText)
                saveM3uUrl(cleanUrl)
                parsed
            }
        }
    }

    suspend fun fetchFromXtreamCodes(creds: XtreamCredentials): Result<List<IptvChannel>> = withContext(Dispatchers.IO) {
        runCatching {
            var base = creds.serverUrl.trim().removeSuffix("/")
            if (!base.startsWith("http://") && !base.startsWith("https://")) {
                base = "http://$base"
            }
            val u = Uri.encode(creds.username.trim())
            val p = Uri.encode(creds.password.trim())
            require(u.isNotEmpty() && p.isNotEmpty()) { "Kullanıcı adı ve şifre boş olamaz" }

            saveXtreamCredentials(creds.copy(serverUrl = base))
            val m3uPlusUrl = "$base/get.php?username=$u&password=$p&type=m3u_plus&output=ts"
            fetchAndSaveM3uPlaylist(m3uPlusUrl).getOrThrow()
        }
    }

    fun saveRawM3uContent(rawText: String): Result<List<IptvChannel>> {
        return runCatching {
            val parsed = parseM3u(rawText)
            require(parsed.isNotEmpty()) { "Metin içinde geçerli #EXTINF veya yayın adresi bulunamadı" }
            cacheFile.writeText(rawText)
            parsed
        }
    }

    fun clearAllChannels(): List<IptvChannel> {
        runCatching { if (cacheFile.exists()) cacheFile.delete() }
        return emptyList()
    }

    fun parseM3u(content: String): List<IptvChannel> {
        val result = ArrayList<IptvChannel>(4096)
        var currentName = ""
        var currentGroup = "Genel"
        var currentLogo: String? = null
        var currentUa: String? = null
        var currentRef: String? = null
        var index = 1

        content.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    currentGroup = extractAttribute(line, "group-title")?.ifBlank { "Genel" } ?: "Genel"
                    currentLogo = extractAttribute(line, "tvg-logo")
                    currentUa = extractAttribute(line, "http-user-agent")
                    currentRef = extractAttribute(line, "http-referrer")
                    val commaIndex = line.lastIndexOf(',')
                    currentName = if (commaIndex >= 0 && commaIndex < line.lastIndex) {
                        line.substring(commaIndex + 1).trim()
                    } else {
                        "Kanal $index"
                    }
                }

                line.startsWith("#EXTVLCOPT:http-user-agent=", ignoreCase = true) -> {
                    currentUa = line.substringAfter("=").trim()
                }

                line.startsWith("#EXTVLCOPT:http-referrer=", ignoreCase = true) -> {
                    currentRef = line.substringAfter("=").trim()
                }

                !line.startsWith("#") && (
                    line.startsWith("http://", ignoreCase = true) ||
                        line.startsWith("https://", ignoreCase = true) ||
                        line.startsWith("rtmp://", ignoreCase = true) ||
                        line.startsWith("rtsp://", ignoreCase = true)
                    ) -> {
                    val finalName = currentName.ifBlank { "Kanal $index" }
                    val catType = detectCategoryType(currentGroup, finalName, line)
                    result.add(
                        IptvChannel(
                            id = "ch_${index}_${line.hashCode()}",
                            name = finalName,
                            group = currentGroup,
                            streamUrl = line,
                            logoUrl = currentLogo,
                            userAgent = currentUa,
                            referer = currentRef,
                            categoryType = catType
                        )
                    )
                    index++
                    currentName = ""
                    currentLogo = null
                }
            }
        }
        return result
    }

    private fun detectCategoryType(group: String, name: String, url: String): StreamCategoryType {
        val lowerUrl = url.lowercase()
        val lowerGroup = group.lowercase()
        return when {
            lowerUrl.contains("/series/") ||
                lowerGroup.contains("dizi") ||
                lowerGroup.contains("series") ||
                Regex("s\\d{1,2}\\s*e\\d{1,2}", RegexOption.IGNORE_CASE).containsMatchIn(name) -> {
                StreamCategoryType.SERIES
            }

            lowerUrl.contains("/movie/") ||
                lowerUrl.endsWith(".mp4") ||
                lowerUrl.endsWith(".mkv") ||
                lowerUrl.endsWith(".avi") ||
                lowerGroup.contains("film") ||
                lowerGroup.contains("movie") ||
                lowerGroup.contains("vod") ||
                lowerGroup.contains("sinema") -> {
                StreamCategoryType.MOVIES
            }

            else -> StreamCategoryType.LIVE_TV
        }
    }

    private fun extractAttribute(extInfLine: String, attr: String): String? {
        val marker = "$attr=\""
        val start = extInfLine.indexOf(marker, ignoreCase = true)
        if (start == -1) return null
        val valStart = start + marker.length
        val end = extInfLine.indexOf('"', valStart)
        if (end == -1) return null
        return extInfLine.substring(valStart, end).trim()
    }
}
