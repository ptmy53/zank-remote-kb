# Zank Remote Typing Bridge

Bu proje iki cihaz arasında yazı ve tuş gönderimi sağlar:

- **Alıcı (Android box):** küçük bir Android uygulaması (`android/`) olarak kurulur. Uygulama, metin gönderir (`POST /send`) ve tuş gönderir (`POST /key`). Ayrıca bir web arayüzü sunar (`http://<box-ip>:8765/`).
- **Gönderen (iPhone):** SwiftUI uygulaması (`ios/`) ile metin, kopyala/yapıştır ve tuş butonları kullanılır.

## Kullanım

### Box (Android)

1. Android projesini derleyip cihaza kur (bkz. "Derleme" bölümünde).
2. Ayarlar → Giriş Yöntemleri → **Zank KB**'yi seç ve etkinleştir.
3. Tarayıcı ile `http://<box-ip>:8765/` adresini aç. Metin yazıp **Gönder** butonuna bas (veya klavye ile `POST /send` isteği).
4. Tuş butonları: `enter`, `backspace`, `tab`, `back`, `menu`, `ok`, `up`, `down`, `left`, `right`, `sound`, `channel`.

### iPhone

1. `ios/` klasöründeki SwiftUI kaynaklarını Xcode ile aç (yeni bir iOS projesi oluştur, `ContentView.swift` ve `ZankKBApp.swift` dosyalarını ekleyin).
2. `ContentView.swift` içindeki `baseURL` değişkenindeki IP'yi box'ın IP adresiyle değiştir (ör. `http://192.168.1.100:8765`).
3. Metin yazıp **Gönder** ile box'a gönder; **Kopyala** metni kopyalar, **Yapıştır** kopyalanan metni box'a gönderir.
4. Tuş butonları: Geri (`back`), Çıkış (`menu`), Ses (`sound`), Kanal (`channel`), OK (`ok`), Yön (↑↓←→ -> `up`, `down`, `left`, `right`).

## Derleme

### Android (box)

En basit yol: Android Studio ile `android/` dizirini aç ve derle.

Alternatif (komut satırı):

```bat
set SDK=%LOCALAPPDATA%\Android\Sdk
set BT=%SDK%\build-tools\37.0.0
set aapt2=%BT%\aapt2.exe
set d8=%BT%\lib\d8.jar
set javac=<JDK17>\bin\javac.exe
set androidJar=%SDK%\platforms\android-35\android.jar

rem Kaynakları derle
%aapt2% compile --dir android\res -o android\res.zip
%aapt2% link -o android\out.apk -I %androidJar% --manifest android\AndroidManifest.xml --java android\gen --auto-add-overlay android\res.zip

rem Java kaynaklarını derle (R.java üretildikten sonra)
javac -classpath "android\gen\classes;%androidJar%" -d android\classes android\src\com\subq\zankkb\*.java

rem Dex'e çevir
java -cp %d8% com.android.tools.r8.D8 --classpath %androidJar% --min-api 21 --output android\classes2\classes.dex (android\classes\**\*.class)
```

Not: `android\out.apk` şu anda yalnızca kaynak paketi; `classes.dex` eklenerek tam APK elde edilir.

### iPhone (IPA)

Xcode ile `ios/` dosyalarını içeren bir proje oluştur ve **Product > Build** ile IPA üret. Xcode gerektirir; bu makinede Windows olduğu için IPA burada üretilemez.

## GitHub

Bu klasör bir Git deposu olarak hazırlanmıştır. `gh` ile push edilebilir:

```bat
gh repo create zank-remote-kb --public
cd zank-remote-kb
git init
git add .
git commit -m "Initial"
git push -u origin main
```
