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
      │  ├─ values/            strings.xml (all UI text, in Turkish), themes.xml, colors.xml
      │  └─ xml/network_security_config.xml   Plain HTTP allowed only for 10.0.2.2
      └─ java/com/hoodie/app/
         ├─ HoodieApp.kt       Application class (osmdroid settings)
         ├─ MainActivity.kt    Single Activity: toolbar + NavHostFragment
         ├─ data/
         │  ├─ remote/         Retrofit: AuthApi, PlaceApi, FavoriteApi (endpoints), ApiClient,
         │  │                  dto/ (network models: AuthDto, PlaceDto, ReviewDto, FavoriteDto)
         │  ├─ local/          Room: AppDatabase, FavoritePlaceEntity, FavoriteDao (offline favorites)
         │  └─ repo/           Repositories: keep ViewModels independent of network/local details
         ├─ ui/                One package per screen: XxxFragment + XxxViewModel
         │  ├─ auth/           Login / register
         │  ├─ explore/        Map and nearby places
         │  ├─ detail/         Place detail (+ ReviewAdapter)
         │  ├─ add/            Add a place
         │  └─ saved/          Saved places (+ SavedPlacesAdapter)
         └─ util/TokenStore.kt Stores the login token
```

Screen flow: Login → Explore → (Place detail | Add place | Saved places). To add a screen,
create a package under `ui/`, add its layout under `res/layout/` and declare it in `nav_graph.xml`.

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
