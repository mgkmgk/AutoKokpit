package com.autokokpit.player.data

enum class PlaybackMode {
    IPTV,
    YOUTUBE,
    WEB
}

enum class StreamCategoryType(val label: String) {
    LIVE_TV("📺 Canlı TV"),
    MOVIES("🎬 Filmler"),
    SERIES("🍿 Diziler")
}

enum class KokpitTheme(
    val title: String,
    val accentHex: Int,
    val bgTopHex: Int,
    val bgBottomHex: Int
) {
    ALTIN("Altın Kokpit", 0xFFF59E0B.toInt(), 0xFF14110B.toInt(), 0xFF0A0D12.toInt()),
    BUZ_MAVISI("Buz Mavisi", 0xFF38BDF8.toInt(), 0xFF0B1524.toInt(), 0xFF080C14.toInt()),
    TURUNCU_KARBON("Turuncu Karbon", 0xFFF97316.toInt(), 0xFF18110C.toInt(), 0xFF0B0D11.toInt()),
    KIRMIZI_SPOR("Kırmızı Spor", 0xFFEF4444.toInt(), 0xFF1B0D10.toInt(), 0xFF090C10.toInt())
}

data class IptvChannel(
    val id: String,
    val name: String,
    val group: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val userAgent: String? = null,
    val referer: String? = null,
    val categoryType: StreamCategoryType = StreamCategoryType.LIVE_TV
)

data class WebShortcut(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String
)

data class ParkedLocation(
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
    val note: String = "Android Auto bağlantısı kesildiğinde kaydedildi"
)

data class XtreamCredentials(
    val serverUrl: String,
    val username: String,
    val password: String
)

object DefaultKokpitCatalog {

    // Dağıtım sürümünde hiçbir hazır TV kanalı veya yayın linki yer almaz; kullanıcı kendi listesini ekler.
    val starterChannels: List<IptvChannel> = emptyList()

    val emptyPlaceholderChannel = IptvChannel(
        id = "none",
        name = "Henüz IPTV Listesi Eklenmedi",
        group = "Telefondan M3U veya Xtream Ekleyin",
        streamUrl = ""
    )

    val defaultWebShortcuts = listOf(
        WebShortcut(
            id = "yt_home",
            title = "YouTube Ana Sayfa",
            subtitle = "Önerilen videolar ve abonelikler",
            url = "https://m.youtube.com"
        ),
        WebShortcut(
            id = "yt_music",
            title = "YouTube Müzik & Klipler",
            subtitle = "Popüler müzik klipleri ve şarkı listeleri",
            url = "https://m.youtube.com/results?search_query=t%C3%BCrk%C3%A7e+m%C3%BCzik+klipleri"
        ),
        WebShortcut(
            id = "yt_live",
            title = "YouTube Canlı Yayınlar",
            subtitle = "Canlı yayın akışları",
            url = "https://m.youtube.com/results?search_query=canl%C4%B1+yay%C4%B1n"
        ),
        WebShortcut(
            id = "yt_drive",
            title = "4K Doğa & Sürüş Videoları",
            subtitle = "Yüksek çözünürlüklü manzara videoları",
            url = "https://m.youtube.com/results?search_query=4k+scenic+drive+video"
        ),
        WebShortcut(
            id = "web_netflix",
            title = "Netflix",
            subtitle = "Tam ekran sinema, dizi ve film platformu",
            url = "https://www.netflix.com"
        ),
        WebShortcut(
            id = "web_disney",
            title = "Disney+",
            subtitle = "Disney, Marvel, Star Wars ve National Geographic",
            url = "https://www.disneyplus.com"
        ),
        WebShortcut(
            id = "web_prime",
            title = "Amazon Prime Video",
            subtitle = "Prime orijinal dizi ve filmleri",
            url = "https://www.primevideo.com"
        ),
        WebShortcut(
            id = "web_tabii",
            title = "TRT Tabii",
            subtitle = "Dizi, film ve belgesel platformu",
            url = "https://www.tabii.com"
        ),
        WebShortcut(
            id = "web_exxen",
            title = "Exxen",
            subtitle = "Dijital içerik ve spor platformu",
            url = "https://www.exxen.com"
        ),
        WebShortcut(
            id = "web_tod",
            title = "TOD TV",
            subtitle = "Canlı spor ve eğlence platformu",
            url = "https://www.todtv.com.tr"
        ),
        WebShortcut(
            id = "web_blutv",
            title = "Max / BluTV",
            subtitle = "Yerli ve yabancı özel yapımlar",
            url = "https://www.blutv.com"
        ),
        WebShortcut(
            id = "web_puhutv",
            title = "PuhuTV",
            subtitle = "Ücretsiz yerli dizi ve sinema filmleri",
            url = "https://puhutv.com"
        )
    )
}
