# Zank Remote Typing Bridge

Android box (alıcı) + iPhone (gönderen) için basit yazı/tuş/fare köprüsü.

## İndirme (hazır derlemeler)

GitHub Actions her `main` push'unda derler ve çıktıları "Latest build" release'ine koyar:

- **Android APK:** https://github.com/ptmy53/zank-remote-kb/releases/download/latest/zank-kb.apk
- **iOS IPA (imzasız, TrollStore için):** https://github.com/ptmy53/zank-remote-kb/releases/download/latest/ZankKB.ipa

> Not: IPA imzasızdır; TrollStore ile kurulabilir. Normal App Store/AltStore imzalama akışı için ayrıca imza gerekir.

## Nasıl çalışır

### Android (alıcı / box)
- `android/` küçük bir Android **Erişilebilirlik Servisi** içerir.
- Servis box üzerinde `:8765` HTTP sunucusu açar.
- Uçlar:
  - `POST /send` body = yazılacak metin (odaklı alana `ACTION_SET_TEXT` ile yazar)
  - `POST /key` body = `enter|backspace|tab|back|home|menu|ok|up|down|left|right|volume_up|volume_down`
  - `GET /mouse?dx=&dy=&click=1` fare imleci hareket/tıklama (erişilebilirlik overlay + gesture)

Kurulum:
1. APK'yı box'a kur.
2. Ayarlar > Erişilebilirlik > **Zank KB** servisini aç.
3. Box ve iPhone aynı Wi-Fi'de olsun.
4. iPhone'dan `http://<BOX-IP>:8765/` adresini aç (web arayüzü) ya da iOS uygulamasını kullan.

### iPhone (gönderen)
- `ios/` SwiftUI uygulaması: host/IP alanı, metin gönder, kopyala/yapıştır, tuşlar ve touchpad fare.
- Uygulama içindeki IP'yi box IP'siyle değiştir.

## Kaynak

- `android/` — Android kaynakları (Manifest, kaynaklar, Java)
- `ios/` — SwiftUI kaynakları + `project.yml` (xcodegen)
- `.github/workflows/build.yml` — GitHub Actions: APK + IPA üretir ve release'e yükler

## Yerel derleme (Android)

```bash
# Android SDK + build-tools 35.0.0 + platform android-35 + JDK 17 gerekir
ANDROID_SDK_ROOT=... ./android/build.sh
# çıktı: android/build/zank-kb.apk
```

## Notlar / sınırlar
- Metin yazma, odaklı alanın `ACTION_SET_TEXT` desteklemesine bağlıdır (Zank Remote ile aynı temel mekanizma). WebView/özel inputlarda Android tarafı sınırlayabilir.
- Fare imleci basit bir overlay+gesture yaklaşımıdır; her uygulamada kusursuz olmayabilir.
- Ses/kanal tuşları `VOLUME_UP/DOWN` olarak eşlenmiştir; cihazınıza göre farklılık gösterebilir.