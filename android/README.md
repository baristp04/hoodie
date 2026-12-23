# Hoodie Android

Android client written in Kotlin. It uses the View system (XML + ViewBinding), Material 3 and a
single Activity with the Navigation Component; it does not use Compose or Google Play Services.
The map is drawn with osmdroid (OpenStreetMap).

## File layout

```
android/
├─ build.gradle.kts            Root: plugin versions
├─ gradle/libs.versions.toml   All versions (version catalog)
└─ app/
   ├─ build.gradle.kts         SDK versions, BuildConfig, dependencies
   └─ src/main/
      ├─ AndroidManifest.xml   Permissions (internet, location), Application and Activity
      ├─ res/
      │  ├─ layout/            activity_main + one fragment_*.xml per screen + list rows (item_*.xml)
      │  ├─ navigation/nav_graph.xml   Screens and the transitions between them
      │  ├─ menu/menu_main.xml         Toolbar menu ("Kaydedilenler", "Çıkış yap")
      │  ├─ values/            strings.xml (all UI text, in Turkish), themes.xml, colors.xml
      │  └─ xml/network_security_config.xml   Plain HTTP allowed only for 10.0.2.2
      └─ java/com/hoodie/app/
         ├─ HoodieApp.kt       Application class: osmdroid settings, TokenStore.init,
         │                     FavoriteRepository.init and background sync
         ├─ MainActivity.kt    Single Activity: toolbar + NavHostFragment; start screen, logout,
         │                     back to login when the token is gone (logout or 401)
         ├─ data/
         │  ├─ remote/         Retrofit: AuthApi, PlaceApi, FavoriteApi (endpoints), ApiClient,
         │  │                  ApiError.kt (apiCall { } and ErrorResponse),
         │  │                  dto/ (network models: AuthDto, PlaceDto, ReviewDto, FavoriteDto)
         │  ├─ local/          Room: AppDatabase, FavoritePlaceEntity, FavoriteDao (offline favorites)
         │  └─ repo/           Repositories: keep ViewModels independent of network/local details
         ├─ ui/                One package per screen: XxxFragment + XxxViewModel
         │  ├─ auth/           Login / register
         │  ├─ explore/        Map and nearby places
         │  ├─ detail/         Place detail (+ ReviewAdapter)
         │  ├─ add/            Add a place
         │  ├─ saved/          Saved places (+ SavedPlacesAdapter)
         │  └─ map/            MapSetup.kt: osmdroid settings shared by explore/ and add/ (no screen)
         └─ util/TokenStore.kt Stores the login token
```

Screen flow: Login → Explore → (Place detail | Add place | Saved places). To add a screen,
create a package under `ui/`, add its layout under `res/layout/` and declare it in `nav_graph.xml`.

## Calling the API

```kotlin
// In a repository:
suspend fun nearby(lat: Double, lon: Double): Result<List<PlaceDto>> =
    apiCall { ApiClient.placeApi.getNearbyPlaces(lat, lon) }   // never throws; failure is an ApiError

// In the ViewModel:
repository.nearby(lat, lon)
    .onSuccess { places -> ... }
    .onFailure { e ->
        when (e) {
            is ApiError.Network -> R.string.xxx_error_network        // server unreachable
            is ApiError.Http -> if (e.code == 404) ... else ...      // e.code = HTTP status
            else -> R.string.xxx_error_unknown
        }
    }
```

- Use `ApiClient.placeApi` / `ApiClient.favoriteApi`; never build another Retrofit or
  OkHttpClient. The `Authorization: Bearer <token>` header is added automatically.
- A `401` on a 🔒 request deletes the token and MainActivity opens the login screen by itself;
  screens do not need to handle it.
- Show texts from `strings.xml` chosen by status code; `e.serverMessage` is English and only
  for developers (docs/API.md, "Errors").
- Never log the token or a password.

## Requirements

- JDK 17
- Android SDK: **platform 36** and **build-tools 36.0.0**
- An emulator (Android Studio → Device Manager). An image without the Play Store is enough.

The easiest way is Android Studio: open the **`android/` folder** (not the repository root).
Studio writes the SDK path to `local.properties` by itself. To build from the command line, set
the `ANDROID_HOME` environment variable or create `android/local.properties`:

```properties
sdk.dir=/path/to/android-sdk
```

`local.properties` is machine-specific and ignored by git.

## Commands

Run every command inside `android/` (on Windows use `gradlew.bat` instead of `./gradlew`).

| Command | What it does |
|---------|--------------|
| `./gradlew assembleDebug` | Builds a debug APK → `app/build/outputs/apk/debug/app-debug.apk` |
| `./gradlew installDebug` | Installs it on the running emulator/device |
| `./gradlew clean` | Deletes build output |

After installing, open the app from the **Hoodie** icon on the emulator.

## Connecting to the backend

The app talks to the API at `BuildConfig.API_BASE_URL` = `http://10.0.2.2:8080/`.
`10.0.2.2` is a special address that points from inside the emulator to your computer, so start
the backend on your computer first (see [../backend/README.md](../backend/README.md)).

This address does not work on a physical device. To test on a device, replace the `API_BASE_URL`
value in `app/build.gradle.kts` and the allowed address in `network_security_config.xml` with
your computer's local network IP.

## Updating dependencies

The project compiles with `compileSdk 36`. The newest versions of some libraries (e.g.
core-ktx 1.19+, OkHttp 5.5+, Coil 3.6+) require compileSdk 37 and fail the build at the
`checkDebugAarMetadata` step. Read the notes in `gradle/libs.versions.toml` before upgrading.
