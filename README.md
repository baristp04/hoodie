# Hoodie

Konum tabanlı şehir rehberi. Kullanıcı yakındaki mekanları haritada görür, mekan ekler,
yorum ve 1–5 puan bırakır, mekanları favorilere alır ve favorilerini çevrimdışı görüntüler.

| Katman | Teknoloji |
|--------|-----------|
| Android istemci | Kotlin, XML + ViewBinding, Material 3, Navigation, Room, Retrofit, osmdroid (OpenStreetMap) |
| Backend | Kotlin, Ktor (Netty), Exposed, HikariCP, JWT |
| Veritabanı | Neon PostgreSQL |

## Klasörler

```
android/    Android uygulaması           → android/README.md
backend/    Ktor sunucusu                → backend/README.md
docs/       API.md — istemci/sunucu sözleşmesi
```

İki Gradle projesi birbirinden bağımsızdır: her birinin kendi Gradle wrapper'ı vardır ve ortak
modül yoktur. İstek/yanıt modelleri (DTO) iki tarafta ayrı tanımlanır; uyumu sağlayan
sözleşme [docs/API.md](docs/API.md) dosyasıdır. Bir endpoint değişirse önce bu dosyayı güncelleyin.

## Hızlı başlangıç

Gereksinimler: **JDK 17**, Android için ayrıca **Android SDK** (Android Studio ile gelir).

1. Backend'i başlatın (ayrıntı: [backend/README.md](backend/README.md)):
   ```sh
   cd backend
   ./gradlew run
   ```
2. Emülatörü açıp uygulamayı kurun (ayrıntı: [android/README.md](android/README.md)):
   ```sh
   cd android
   ./gradlew installDebug
   ```

Windows'ta `./gradlew` yerine `gradlew.bat` kullanın.

## Gizli değerler

Veritabanı bağlantı bilgileri ve JWT anahtarı koda yazılmaz; ortam değişkenlerinden okunur.
Bunları kök klasördeki `.env` dosyasında tutun. `.env` git'e girmez; değerleri ekipten isteyin.
Gerekli değişkenlerin listesi [backend/README.md](backend/README.md) dosyasında.
