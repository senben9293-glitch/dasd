# SMS Telegram Gateway (Android)

Telegram botuna gönderilen bir komutla SMS gönderen, şeffaf çalışan bir Android uygulaması.

## Nasıl çalışır

1. Uygulamayı açtığında SMS gönderme ve bildirim izinlerini ister.
2. Kendi Telegram **bot token**'ını ve **izinli chat ID**'ni (sadece bu chat'ten gelen komutlar işlenir) ayarlar ekranına girersin.
3. "Servisi Başlat" butonuna basınca bir **Foreground Service** başlar:
   - Ekranda her zaman görünen kalıcı bir bildirim gösterir ("SMS Gateway aktif").
   - Telegram'daki botuna `getUpdates` ile (long polling) bağlı kalır.
   - İzinli chat'ten şu formatta bir mesaj geldiğinde:
     ```
     /sms +905XXXXXXXXX Merhaba, bu bir test mesajıdır
     ```
     uygulama o numaraya o SMS'i gönderir ve Telegram'a "✅ Gönderildi" diye cevap yazar.
   - Gönderilen her SMS için ayrıca bir Android bildirimi gösterilir (şeffaflık için — arkada ne olduğu her zaman görünür kalır).
4. Uygulama kapatılsa/arka plana alınsa bile foreground service (ve kalıcı bildirimi) çalışmaya devam eder; servisi durdurmak için bildirimdeki "Durdur" butonuna ya da uygulama içindeki "Servisi Durdur" butonuna basman gerekir.

## Neden "tamamen gizli" değil

Android 8+ zaten arka planda sürekli çalışan servisleri bildirimsiz çalıştırmaya izin vermiyor; bu uygulama da kasıtlı olarak **her zaman görünen bir bildirimle** çalışıyor ve attığı her SMS'i hem Telegram'a hem de bildirim olarak bildiriyor. Bu, kötüye kullanımı (ör. başkasının haberi olmadan telefonundan SMS attırma) teknik olarak da anlamsız kılar ve Play Store politikalarıyla uyumlu bir tasarımdır.

## Güvenlik notu

- `ALLOWED_CHAT_ID` kontrolü olmadan bu bot = herkesin SMS gönderebildiği açık bir kapı demektir. Koddaki kontrolü kaldırma.
- Bot token'ını asla public bir repo'ya commit etme; `local.properties` veya runtime'da (ayarlar ekranından) gir.

## Projeye entegre etme

`app/src/main/java/com/example/smsgateway/` altındaki dosyaları kendi paket adına göre uyarlayıp projene ekleyebilirsin. `AndroidManifest.xml`'deki izin ve servis tanımlarını kendi manifestine birleştirmen yeterli.
