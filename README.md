# Jarvis

Türkçe sesli yapay zeka asistanı (Android 8+).

## APK alma
- Android Studio: klasörü açın, Run'a basın.
- GitHub: dosyaları bir depoya yükleyin (.github klasörü dahil). Actions > APK > jarvis-apk dosyasını indirin.

## İlk kullanım
1. console.anthropic.com adresinden API anahtarı alın (kullanım ücretlidir).
2. Uygulamaya girin, "Başlat"a dokunun, mikrofon izni verin, "Hey Jarvis" deyin.

Anahtar yalnızca telefonda saklanır. APK'yı anahtarınız girili halde başkasına vermeyin.

## Google Play için AAB
1. Bir yükleme anahtarı oluşturun ve güvenli bir yerde saklayın:
   `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000`
2. GitHub > Settings > Secrets and variables > Actions:
   - Secrets: `KEYSTORE_BASE64` (`base64 -w0 upload.jks` çıktısı), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`
   - Variables: `REPORT_URL` (JSON POST kabul eden https form adresi)
3. Actions > Play AAB > Run workflow, ardından jarvis-aab dosyasını indirin.

Anahtar dosyasını depoya eklemeyin.
