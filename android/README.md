# Hoodie Android

Kotlin ile yazılmış Android istemcisi. View sistemi (XML + ViewBinding), Material 3,
tek Activity + Navigation Component kullanır; Compose ve Google Play Services kullanılmaz.
Harita osmdroid (OpenStreetMap) ile gösterilir.

## Dosya düzeni

```
android/
├─ build.gradle.kts            Kök: eklenti sürümleri
├─ gradle/libs.versions.toml   Tüm sürümler (version catalog)
└─ app/
   ├─ build.gradle.kts         SDK sürümleri, BuildConfig, bağımlılıklar
   └─ src/main/
      ├─ AndroidManifest.xml   İzinler (internet, konum), Application ve Activity
      ├─ res/
      │  ├─ layout/            activity_main + her ekranın fragment_*.xml'i + liste satırları (item_*.xml)
      │  ├─ navigation/nav_graph.xml   Ekranlar ve aralarındaki geçişler
      │  ├─ values/            strings.xml (tüm metinler, Türkçe), themes.xml, colors.xml
      │  └─ xml/network_security_config.xml   Şifresiz HTTP yalnızca 10.0.2.2 için açık
      └─ java/com/hoodie/app/
         ├─ HoodieApp.kt       Application sınıfı (osmdroid ayarları)
         ├─ MainActivity.kt    Tek Activity: araç çubuğu + NavHostFragment
         ├─ data/
         │  ├─ remote/         Retrofit: ApiService (endpoint'ler), ApiClient, dto/ (ağ modelleri)
         │  ├─ local/          Room: AppDatabase, FavoritePlaceEntity, FavoriteDao (çevrimdışı favoriler)
         │  └─ repo/           Repository'ler: ViewModel'leri ağ/yerel veri ayrıntısından ayırır
         ├─ ui/                Her ekran kendi paketinde: XxxFragment + XxxViewModel
         │  ├─ auth/           Giriş / kayıt
         │  ├─ explore/        Harita ve yakındaki mekanlar
         │  ├─ detail/         Mekan detayı (+ ReviewAdapter)
         │  ├─ add/            Mekan ekleme
         │  └─ saved/          Kaydedilen mekanlar (+ SavedPlacesAdapter)
         └─ util/TokenStore.kt Giriş token'ını saklar
```

Ekran akışı: Giriş → Keşfet → (Mekan Detayı | Mekan Ekle | Kaydedilenler). Yeni bir ekran
eklerken `ui/` altına paket açın, `res/layout/` içine düzenini ekleyin ve `nav_graph.xml`'e
tanımlayın.

## Gereksinimler

- JDK 17
- Android SDK: **platform 36** ve **build-tools 36.0.0**
- Bir emülatör (Android Studio → Device Manager). Play Store'suz imaj yeterlidir.

En kolay yol Android Studio'dur: **`android/` klasörünü** açın (depo kökünü değil). Studio
SDK yolunu `local.properties` dosyasına kendisi yazar. Komut satırından derleyecekseniz
`ANDROID_HOME` ortam değişkenini ayarlayın ya da `android/local.properties` dosyası oluşturun:

```properties
sdk.dir=/SDK/yolu/android-sdk
```

`local.properties` makineye özeldir ve git'e girmez.

## Komutlar

Tüm komutlar `android/` klasöründe çalıştırılır (Windows'ta `./gradlew` yerine `gradlew.bat`).

| Komut | Ne yapar |
|-------|----------|
| `./gradlew assembleDebug` | Debug APK üretir → `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew installDebug` | Çalışan emülatöre/cihaza kurar |
| `./gradlew clean` | Derleme çıktılarını siler |

Uygulamayı kurduktan sonra emülatörde **Hoodie** simgesiyle açın.

## Backend bağlantısı

Uygulama API'ye `BuildConfig.API_BASE_URL` = `http://10.0.2.2:8080/` adresinden bağlanır.
`10.0.2.2`, emülatörün içinden bilgisayarınızı gösteren özel adrestir; bu yüzden önce
backend'i bilgisayarınızda başlatın (bkz. [../backend/README.md](../backend/README.md)).

Fiziksel cihazda bu adres çalışmaz. Cihazdan denemek için `app/build.gradle.kts` içindeki
`API_BASE_URL` değerini ve `network_security_config.xml` içindeki izinli adresi
bilgisayarınızın yerel ağ IP'siyle değiştirmeniz gerekir.

## Bağımlılık güncellerken dikkat

Proje `compileSdk 36` ile derlenir. Bazı kütüphanelerin en yeni sürümleri (ör. core-ktx 1.19+,
OkHttp 5.5+, Coil 3.6+) compileSdk 37 ister ve derleme `checkDebugAarMetadata` adımında
hata verir. Sürüm yükseltirken `gradle/libs.versions.toml` içindeki notlara bakın.
