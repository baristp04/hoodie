# Hoodie

A location-based city guide. Users see nearby places on a map, add places, leave reviews with
a 1–5 rating, save places as favorites and view their favorites offline.

| Layer | Technology |
|-------|------------|
| Android client | Kotlin, XML + ViewBinding, Material 3, Navigation, Room, Retrofit, osmdroid (OpenStreetMap) |
| Backend | Kotlin, Ktor (Netty), Exposed, HikariCP, JWT |
| Database | Neon PostgreSQL |

## Folders

```
android/    Android app                   → android/README.md
backend/    Ktor server                   → backend/README.md
docs/       API.md — client/server contract, DEMO.md — demo scenario, test records,
            stitch_pages/ — concept designs of the app's screens
```

The two Gradle projects are independent: each has its own Gradle wrapper and there is no shared
module. Request/response models (DTOs) are defined separately on each side; the contract that
keeps them in sync is [docs/API.md](docs/API.md). If an endpoint changes, update that file first.

## Quick start

Requirements: **JDK 17**, plus the **Android SDK** for the app (it comes with Android Studio).

1. Create `backend/.env` from [backend/.env.example](backend/.env.example) and fill in the values
   (details: [backend/README.md](backend/README.md)).
2. Start the backend:
   ```sh
   cd backend
   ./gradlew run
   ```
3. Start an emulator and install the app (details: [android/README.md](android/README.md)):
   ```sh
   cd android
   ./gradlew installDebug
   ```

On Windows use `gradlew.bat` instead of `./gradlew`.

## Demo and tests

[docs/DEMO.md](docs/DEMO.md) is a step-by-step walkthrough of the whole app. The manual test
records are in the same folder:

| File | Covers |
|------|--------|
| [ROLE_A_AUTH_TEST.md](docs/ROLE_A_AUTH_TEST.md) | Register, login, logout, session, error responses |
| [ROLE_B_PHYSICAL_TEST.md](docs/ROLE_B_PHYSICAL_TEST.md) | Map, location and adding a place on a physical device |
| [ROLE_C_OFFLINE_TEST.md](docs/ROLE_C_OFFLINE_TEST.md) | Offline favorites, sync and reviews |
| [ROLE_B_C_INTEGRATION_TEST.md](docs/ROLE_B_C_INTEGRATION_TEST.md) | Adding a place together with details, reviews and favorites |

## Secrets

The database connection string (and the optional JWT secret) are never written in code; they are
read from environment variables. Keep them in `backend/.env`, which `./gradlew run` loads automatically.
`.env` files are ignored by git; ask the team for the values. The list of variables is in
[backend/README.md](backend/README.md).
