# Zank Remote Typing Bridge

Android box (alÄ±cÄ±) + iPhone (gÃ¶nderen) iÃ§in basit yazÄ±/tuÅŸ/fare kÃ¶prÃ¼sÃ¼.

## Ä°ndirme (hazÄ±r derlemeler)

GitHub Actions her `main` push'unda derler ve Ã§Ä±ktÄ±larÄ± "Latest build" release'ine koyar:

- **Android APK:** https://github.com/ptmy53/zank-remote-kb/releases/latest/download/zank-kb.apk
- **iOS IPA (imzasÄ±z, TrollStore iÃ§in):** https://github.com/ptmy53/zank-remote-kb/releases/latest/download/ZankKB.ipa

> Not: IPA imzasÄ±zdÄ±r; TrollStore ile kurulabilir. Normal App Store/AltStore imzalama akÄ±ÅŸÄ± iÃ§in ayrÄ±ca imza gerekir.

## NasÄ±l Ã§alÄ±ÅŸÄ±r

### Android (alÄ±cÄ± / box)
- `android/` kÃ¼Ã§Ã¼k bir Android **EriÅŸilebilirlik Servisi** iÃ§erir.
- Servis box Ã¼zerinde `:8765` HTTP sunucusu aÃ§ar.
- UÃ§lar:
  - `POST /send` body = yazÄ±lacak metin (odaklÄ± alana `ACTION_SET_TEXT` ile yazar)
  - `POST /key` body = `enter|backspace|tab|back|home|menu|ok|up|down|left|right|volume_up|volume_down`
  - `GET /mouse?dx=&dy=&click=1` fare imleci hareket/tÄ±klama (eriÅŸilebilirlik overlay + gesture)

Kurulum:
1. APK'yÄ± box'a kur.
2. Ayarlar > EriÅŸilebilirlik > **Zank KB** servisini aÃ§.
3. Box ve iPhone aynÄ± Wi-Fi'de olsun.
4. iPhone'dan `http://<BOX-IP>:8765/` adresini aÃ§ (web arayÃ¼zÃ¼) ya da iOS uygulamasÄ±nÄ± kullan.

### iPhone (gÃ¶nderen)
- `ios/` SwiftUI uygulamasÄ±: host/IP alanÄ±, metin gÃ¶nder, kopyala/yapÄ±ÅŸtÄ±r, tuÅŸlar ve touchpad fare.
- Uygulama iÃ§indeki IP'yi box IP'siyle deÄŸiÅŸtir.

## Kaynak

- `android/` â€” Android kaynaklarÄ± (Manifest, kaynaklar, Java)
- `ios/` â€” SwiftUI kaynaklarÄ± + `project.yml` (xcodegen)
- `.github/workflows/build.yml` â€” GitHub Actions: APK + IPA Ã¼retir ve release'e yÃ¼kler

## Yerel derleme (Android)

```bash
# Android SDK + build-tools 35.0.0 + platform android-35 + JDK 17 gerekir
ANDROID_SDK_ROOT=... ./android/build.sh
# Ã§Ä±ktÄ±: android/build/zank-kb.apk
```

## Notlar / sÄ±nÄ±rlar
- Metin yazma, odaklÄ± alanÄ±n `ACTION_SET_TEXT` desteklemesine baÄŸlÄ±dÄ±r (Zank Remote ile aynÄ± temel mekanizma). WebView/Ã¶zel inputlarda Android tarafÄ± sÄ±nÄ±rlayabilir.
- Fare imleci basit bir overlay+gesture yaklaÅŸÄ±mÄ±dÄ±r; her uygulamada kusursuz olmayabilir.
- Ses/kanal tuÅŸlarÄ± `VOLUME_UP/DOWN` olarak eÅŸlenmiÅŸtir; cihazÄ±nÄ±za gÃ¶re farklÄ±lÄ±k gÃ¶sterebilir.