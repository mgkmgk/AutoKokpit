# 🚗 AutoKokpit `v2.3` – Android Auto Multimedya Kokpiti 🎬📺🎙️

![Version](https://img.shields.io/badge/Sürüm-v2.3-10B981?style=for-the-badge)
![Android Auto](https://img.shields.io/badge/Android%20Auto-Destekli-0284C7?style=for-the-badge)
![License](https://img.shields.io/badge/Lisans-MIT-F59E0B?style=for-the-badge)

**AutoKokpit**, Android Auto destekli araç ekranlarında **YouTube**, **8 Dijital Sinema Platformu** ve kullanıcıların kendi **IPTV (M3U / Xtream Codes)** listelerini sıfır gecikmeli tam ekran bir kokpit arayüzüyle sunan açık kaynaklı medya oynatıcıdır.

---

## 📥 İndirme (Hazır APK – v2.3)

* **🟢 AutoKokpit APK (`v2.3` – Yeni Neon Zümrüt Simge)**: [AutoKokpit-v2.3.apk İndir](https://github.com/mgkmgk/AutoKokpit/releases/download/v2.3/AutoKokpit-v2.3.apk)
  *(Doğrudan indirme linki: https://github.com/mgkmgk/AutoKokpit/releases/download/v2.3/AutoKokpit-v2.3.apk)*
* **🔧 KingInstaller APK (`v1.3` – Araç ekranında görünmesi için kurucu araç)**: [KingInstaller.apk İndir](https://github.com/fcaronte/KingInstaller/releases/download/1.3/KingInstaller.apk)

---

## ✨ v2.3 Öne Çıkan Özellikler

* **🗺️ Tek Tuşla Haritaya Geç – Yayın Arkada Kesintisiz Devam Etsin!**
  * Araç ekranının sağ üstündeki **`⊞ Kokpit • 📺 TV • ▶️ YouTube • 🗺️ Harita`** butonlarından **`🗺️ Harita`** ikonuna dokunduğunuzda (veya sesli *"Haritayı aç"* / *"Yandex aç"* dediğinizde) araçtaki orijinal **Google Haritalar / Yandex Navigasyon** ön plana gelir.
  * Siz navigasyondan yolunuzu takip ederken **IPTV veya YouTube sesiniz arka planda kesintisiz çalmaya**, direksiyon tuşlarınız (`⏭ / ⏮ / ⏯`) çalışmaya devam eder!
* **✈️ Araç Kapanınca Telegram'a Otomatik Park Konumu (`📍 Arabam Nerede?`)**
  * Kontak kapatılıp Android Auto bağlantısı kesildiğinde aracınızın GPS park konumu otomatik kaydedilir ve dilerseniz **Telegram botunuz üzerinden hem harita pini hem de Google Haritalar yürüyüş linki** olarak telefonunuza gönderilir.
  * Uygulama içindeki **`🔍 ID Bul`** butonu sayesinde Chat ID aramanıza gerek kalmadan 30 saniyede kurulur.
* **📺 Kendi IPTV Listenizi (M3U veya Xtream Codes) Oynatın**
  * Uygulama içerisinde hiçbir yerleşik kanal bulunmaz. Telefon uygulamasındaki **IPTV** sekmesinden kendi **M3U linkinizi**, **#EXTM3U metninizi** veya **Xtream Codes (Sunucu / Kullanıcı Adı / Şifre)** bilgilerinizi girerek kanallarınızı yükleyebilirsiniz.
  * **"Gizle"** butonundan görmek istemediğiniz ülke/kategori gruplarını gizleyebilirsiniz.
  * Araç ekranında üstteki **📺 TV** ikonuna bastığınızda kanallarınız *Spor, Ulusal, Haber, Sinema* gibi görsel kategoriler halinde **0 ms gecikmeyle** açılır.
* **🛡️ Tek-Cihaz (1-Connection) IPTV Ban Koruması**
  * YouTube'a geçtiğinizde, yayını durdurduğunuzda, **✖ Çıkış** dediğinizde veya araç kontağını kapattığınızda uygulama IPTV sunucu bağlantısını **tamamen keser (`stop + clearMediaItems`)**. Böylece tek bağlantılı IPTV üyeliğiniz güvende kalır.
* **🎬 8 Hazır Dijital Sinema Platformu + YouTube & SponsorBlock**
  * **YouTube, Netflix, Disney+, Amazon Prime Video, TRT Tabii, Exxen, TOD TV, Max / BluTV, PuhuTV** tek dokunuşluk kartlar olarak hazırdır.
  * Sürüş sırasında kilitlenmeyen **Büyük Türkçe Ekran Klavyesi**, otomatik **SponsorBlock** ve **%75 / %88 / %100 Tam Ekran** ölçeklendirme desteklidir.
* **🎙️ Gelişmiş Doğal Türkçe Sesli Komut & Yanlış Duyma Düzeltici**
  * *"Şov TV'yi aç"*, *"Beyin spor bir"*, *"TRT bir"*, *"Netflix aç"*, *"Haritaya geç"*, *"Yandex aç"*, *"Sesi aç / kıs"*, *"Kota modunu aç"*, *"Ekolayzır"* gibi doğal Türkçe komutları ve yanlış telaffuzları anlayıp anında uygular.
* **🍃 Kota Dostu (Veri Tasarrufu) Modu**
  * Tek dokunuşla **`🍃 Kota: AÇIK`** modunu etkinleştirerek yayınları `360p/480p` ekonomik akışa alabilirsiniz (~%75 daha az mobil veri tüketir).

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
1. İndirdiğiniz **`AutoKokpit-v2.3.apk`** dosyasına doğrudan tıklayarak kurmayın!
2. Önce **KingInstaller** uygulamasını telefonunuza kurup açın.
3. KingInstaller içinden **"Select File"** butonuna basıp **`AutoKokpit-v2.3.apk`** dosyasını seçin ve **"Install as Google Play"** diyerek kurun.
   *(Not: Android 14 / 15 / 16 cihazlarda bu adım uygulamanın araç ekranında çıkması için şarttır).*

### 3. Adım – Uygulamayı İlk Kez Telefonda Açın
* Kurulum bitince AutoKokpit'i ilk kez **telefonunuzda açın** ve Sesli Komut / Park Konumu için istediği **Mikrofon** ile **Konum** izinlerini onaylayın. Artık aracınıza bağlayabilirsiniz!

---

## ✈️ Telegram Otomatik Park Konumu Kurulumu (30 Saniye)
1. Telegram'da **`@BotFather`** sohbetini açın → `/newbot` yazıp botunuza bir isim verin → verdiği **Bot Token**'ı kopyalayın.
2. Oluşturduğunuz botu açıp **`/start`** yazın.
3. AutoKokpit telefon uygulamasında **Navigasyon & AI** sekmesine inin → Token'ı yapıştırın → **`🔍 ID Bul`** butonuna basın → **"Araç kapanınca Telegram'a otomatik konum at"** anahtarını açın.

---

## ⚖️ Yasal Bilgilendirme (Legal Disclaimer)

**AutoKokpit** yalnızca boş bir medya oynatıcı ve araç arayüzüdür; içerisinde **hiçbir yerleşik TV kanalı, radyo istasyonu, M3U listesi veya telifli medya yayını barındırmaz**. Kullanıcılar uygulamaya ekledikleri yayın kaynaklarından kendileri sorumludur.
