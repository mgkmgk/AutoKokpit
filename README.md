# 🚗 AutoKokpit – Android Auto Multimedya & Navigasyon Kokpiti 🎬🗺️

**AutoKokpit**, Android Auto destekli araç ekranlarında **YouTube**, kullanıcıların kendi **IPTV (M3U / Xtream Codes)** listeleri ve **1/3 Bölünmüş Ekran Türkçe Sesli Navigasyon Haritasını** aynı anda, sıfır gecikmeli bir kokpit arayüzüyle sunan açık kaynaklı bir medya oynatıcıdır.

---

## 📥 İndirme (Hazır APK)

* **AutoKokpit APK (`v2.0`)**: [Releases Sayfasından İndirin](./releases/AutoKokpit-v2.0.apk) *(veya alternatif indirme: [GoFile Linki](https://gofile.io/d/TzjwmJNr))*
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

## ✨ Öne Çıkan Özellikler

* **📺 Kendi IPTV Listenizi (M3U veya Xtream Codes) Oynatın**:
  * Uygulama içerisinde hiçbir yerleşik kanal bulunmaz. Telefon uygulamasındaki **IPTV** sekmesinden kendi **M3U linkinizi**, **#EXTM3U metninizi** veya **Xtream Codes (Sunucu / Kullanıcı Adı / Şifre)** bilgilerinizi girerek kanallarınızı yükleyebilirsiniz.
  * **"Gizle"** butonundan görmek istemediğiniz yabancı ülke/kategori gruplarını gizleyebilirsiniz.
  * Araç ekranında üstteki **TV ikonuna** bastığınızda kanallarınız *Spor, Ulusal, Haber, Sinema* gibi görsel kategoriler halinde 0 ms gecikmeyle açılır.
* **🛡️ Tek-Cihaz (1-Connection) IPTV Ban Koruması**:
  * IPTV izlerken YouTube'a geçtiğinizde, yayını durdurduğunuzda veya araç kontağını kapattığınızda uygulama IPTV sunucu bağlantısını **tamamen keser (`stop + clearMediaItems`)**. Böylece hesabınız açık kalmaz ve tek bağlantılı IPTV üyeliğiniz banlanmaz.
* **▶️ Doğrudan YouTube & SponsorBlock & Sürüş Klavyesi**:
  * Araç ekranında **YouTube** ikonuna bastığınızda doğrudan YouTube Ana Sayfası açılır.
  * Arama kutusuna dokunduğunuzda sürüş sırasında kilitlenmeyen **Büyük Türkçe Ekran Klavyesi** otomatik açılır.
  * Sağdaki **Ekran Oranı** tuşuyla videoyu **%75, %88 veya %100 Tam Ekran** yapabilirsiniz.
* **🗺️ Bölünmüş Ekran (2/3 Video + 1/3 Türkçe Sesli Navigasyon)**:
  * Sol üstteki **Kokpit** menüsünden **"Harita Böl"** tuşuna basarak ekranın bir tarafında video/TV oynarken diğer tarafında canlı haritayı (sol veya sağ) açabilirsiniz.
  * Mikrofona dokunup *"Beni Kadıköy'e götür"* diyerek veya klavyeden hedef yazarak Türkçe sesli yol tarifi başlatabilirsiniz.
* **🍃 Kota Dostu (Veri Tasarrufu) Modu**:
  * Mobil internet kotanızın hızlı bitmemesi için telefon ekranının üstündeki veya araç Kokpit menüsündeki **"🍃 Kota: AÇIK"** butonuna basarak yayınları `360p/480p` ekonomik moda alabilirsiniz (~%75 daha az mobil veri harcar).
* **📍 "Arabam Nerede?" (Otomatik Park Konumu Kaydedici)**:
  * Android Auto bağlantısı kesildiğinde (kontak kapandığında) aracınızın park konumunu otomatik kaydeder; telefondan tek tuşla arabanıza yürüyüş rotası açabilirsiniz.

---

## ⚖️ Yasal Bilgilendirme (Legal Disclaimer)

**AutoKokpit** yalnızca boş bir medya oynatıcı ve araç arayüzüdür; içerisinde **hiçbir yerleşik TV kanalı, radyo istasyonu, M3U listesi veya telifli medya yayını barındırmaz**. Kullanıcılar uygulamaya ekledikleri yayın kaynaklarından kendileri sorumludur.
