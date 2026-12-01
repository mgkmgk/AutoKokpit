# 🚗 AutoKokpit – Android Auto Multimedya & Navigasyon Kokpiti 🎬🗺️

**AutoKokpit**, Android Auto destekli araç ekranlarında **YouTube**, kullanıcıların kendi **IPTV (M3U / Xtream Codes)** listeleri ve **1/3 Bölünmüş Ekran Türkçe Sesli Navigasyon Haritasını** aynı anda, sıfır gecikmeli bir kokpit arayüzüyle sunan açık kaynaklı bir medya oynatıcıdır.

---

## 📥 İndirme (Hazır APK – v2.2)

* **AutoKokpit APK (`v2.2`)**: [AutoKokpit-v2.2.apk İndir](./releases/AutoKokpit-v2.2.apk) *(Doğrudan link: https://github.com/mgkmgk/AutoKokpit/raw/main/releases/AutoKokpit-v2.2.apk)*
* **KingInstaller APK (`v1.3` - Araç ekranında görünmesi için kurucu araç)**: [KingInstaller.apk İndir](https://github.com/fcaronte/KingInstaller/releases/download/1.3/KingInstaller.apk)

---

## 🛠️ Adım Adım Kurulum (Araç Ekranında %100 Görünmesi İçin)

Google, Play Store dışından normal yöntemle kurulan video uygulamalarını Android Auto menüsünde varsayılan olarak gizler. Uygulamanın araç ekranında sorunsuz çıkması için lütfen şu sırayla kurun:

### 1. Adım – Android Auto Geliştirici Modunu ve Bilinmeyen Kaynakları Açın *(1 Kez Yapılır)*
1. Telefonunuzdan **Ayarlar -> Bağlı Cihazlar -> Android Auto** menüsüne girin.
2. En aşağı inip **Sürüm** yazısına arka arkaya **10 kez** dokunun ve *"Geliştirici modu etkinleştirilsin mi?"* uyarısına **Tamam** deyin.
3. Sağ üstteki **⋮ (3 nokta)** menüsüne dokunup **Geliştirici Ayarları**'na girin:
   - **"Uygulama Modu" (Application Mode)** kısmını **"Geliştirici" (Developer)** yapın.
   - En alttaki **"Bilinmeyen Kaynaklar" (Unknown Sources)** kutucuğunu işaretleyin.
   *(Not: Samsung telefonlarda kurulumdan önce `Ayarlar -> Güvenlik ve Gizlilik -> Otomatik Engelleyici` özelliğini kapalı konuma getirin).*

### 2. Adım – APK'yı KingInstaller ile Kurun *(Çok Önemli!)*
1. İndirdiğiniz **AutoKokpit APK** dosyasına doğrudan tıklayarak kurmayın!
2. Önce **KingInstaller** uygulamasını telefonunuza kurup açın.
3. KingInstaller içinden **"Select File"** butonuna basıp indirdiğiniz **AutoKokpit APK** dosyasını seçin ve **"Install as Google Play"** diyerek kurun.
   *(Not: Android 14 / 15 / 16 cihazlarda bu adım uygulamanın araç ekranında çıkması için şarttır).*

### 3. Adım – Uygulamayı İlk Kez Telefonda Açın
* Kurulum bitince AutoKokpit'i ilk kez **telefonunuzda açın** ve Sesli Komut / Navigasyon için istediği **Mikrofon** ile **Konum** izinlerini onaylayın. Artık aracınıza bağlayabilirsiniz!

---

## ✨ Öne Çıkan Özellikler (v2.2)

* **🗺️ Coolwalk Bölünmüş Kokpit & 3D Koyu Navigasyon Haritası**:
  * Araç çalıştırıldığında siyah ekran yerine doğrudan **solda canlı 3D Koyu Harita**, **sağ üstte TV/YouTube penceresi** ve **sağ altta hızlı uygulama ikonları** (*Hedef • YouTube • Sinema • TV*) açılır.
  * 3D eğimli sürüş kamerası (MapLibre GL) aracın gidiş yönüne göre pürüzsüz döner; **sokak isimleri asla ters dönmez** ve mavi yön oku her zaman **ileri** bakar.
  * Harita üstünde yüzen koyu yeşil yön kartı, altta canlı hız/süre bandı, **`🚦 Trafik`** katmanı ve tek tuşla **`📍 Maps` / `🧭 Yandex`** geçiş butonları bulunur.
  * **`⛶`** tuşuyla tek dokunuşta **Coolwalk Kokpit → 1/3 Harita + 2/3 Geniş Video → %100 Tam Ekran Video** arasında geçiş yapılır.
* **📺 Kendi IPTV Listenizi (M3U veya Xtream Codes) Oynatın**:
  * Uygulama içerisinde hiçbir yerleşik kanal bulunmaz. Telefon uygulamasındaki **IPTV** sekmesinden kendi **M3U linkinizi**, **#EXTM3U metninizi** veya **Xtream Codes (Sunucu / Kullanıcı Adı / Şifre)** bilgilerinizi girerek kanallarınızı yükleyebilirsiniz.
  * **"Gizle"** butonundan görmek istemediğiniz yabancı ülke/kategori gruplarını gizleyebilirsiniz.
  * Araç ekranında üstteki **TV ikonuna** bastığınızda kanallarınız *Spor, Ulusal, Haber, Sinema* gibi görsel kategoriler halinde 0 ms gecikmeyle açılır.
* **🛡️ Tek-Cihaz (1-Connection) IPTV Ban Koruması**:
  * IPTV izlerken YouTube'a geçtiğinizde, yayını durdurduğunuzda veya araç kontağını kapattığınızda uygulama IPTV sunucu bağlantısını **tamamen keser (`stop + clearMediaItems`)**. Böylece hesabınız açık kalmaz ve tek bağlantılı IPTV üyeliğiniz banlanmaz.
* **🎬 8 Hazır Dijital Sinema & Dizi Platformu + YouTube & SponsorBlock**:
  * **YouTube, Netflix, Disney+, Amazon Prime Video, TRT Tabii, Exxen, TOD TV, Max / BluTV, PuhuTV** tek dokunuşluk kartlar olarak hazırdır.
  * Arama kutusuna dokunduğunuzda sürüş sırasında kilitlenmeyen **Büyük Türkçe Ekran Klavyesi** otomatik açılır.
  * Sağdaki **Ekran Oranı** tuşuyla videoyu **%75, %88 veya %100 Tam Ekran** yapabilirsiniz.
* **🎙️ Gelişmiş Türkçe Sesli Komut & Yanlış Duyma Düzeltici**:
  * *"şov tv aç"*, *"beyin spor bir"*, *"trt bir"*, *"Netflix aç"*, *"Beni Kadıköy'e götür"*, *"Yandex aç"*, *"sesi aç/kıs"*, *"kota modunu aç"*, *"ekolayzır"* gibi doğal Türkçe komutları anlar ve uygular.
* **🍃 Kota Dostu (Veri Tasarrufu) Modu**:
  * Mobil internet kotanızın hızlı bitmemesi için telefon ekranının üstündeki veya araç Kokpit menüsündeki **"🍃 Kota: AÇIK"** butonuna basarak yayınları `360p/480p` ekonomik moda alabilirsiniz (~%75 daha az mobil veri harcar).
* **📍 "Arabam Nerede?" (Otomatik Park Konumu Kaydedici)**:
  * Android Auto bağlantısı kesildiğinde (kontak kapandığında) aracınızın park konumunu otomatik kaydeder; telefondan tek tuşla arabanıza yürüyüş rotası açabilirsiniz.

---

## ⚖️ Yasal Bilgilendirme (Legal Disclaimer)

**AutoKokpit** yalnızca boş bir medya oynatıcı ve araç arayüzüdür; içerisinde **hiçbir yerleşik TV kanalı, radyo istasyonu, M3U listesi veya telifli medya yayını barındırmaz**. Kullanıcılar uygulamaya ekledikleri yayın kaynaklarından kendileri sorumludur.
