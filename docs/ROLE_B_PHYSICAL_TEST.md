# Role B physical Android device test

The physical-device integration check was performed on the application at
`edb6dfb` (Phase 3 Explore and Add Place feedback improvements).

## Test environment

- Samsung Galaxy A70, Android 11 (API 30), dark theme, Turkish device language.
- USB debugging with the debug APK and the actual Ktor backend.
- Temporary device build used `http://127.0.0.1:8080/` and allowed cleartext
  traffic only for that loopback host. USB forwarding used
  `adb reverse tcp:8080 tcp:8080`. Both tracked configuration files were
  restored after assembling the test APK.
- The configured Neon database timed out during its SSL handshake. An isolated
  PostgreSQL 16 container with the project's development seed data was used
  for this run. The Ktor routes and Android repository implementation were
  exercised directly.

## Results

| Scenario | Result |
| --- | --- |
| Install and launch the debug APK on Android 11 | Passed |
| Sign in using a development seed account | Passed |
| Load OpenStreetMap tiles and nearby place markers | Passed |
| Tap a marker and navigate to the detail destination | Passed |
| Pan the map and search an empty area | Passed |
| Lose the backend connection, show an error, reconnect and search again | Passed |
| Deny location permission and continue using Explore | Passed |
| Grant permission with device Location disabled | Passed |
| Enable device Location and obtain a physical location fix | Passed |
| Show the current-location action in Add Place | Passed |
| Tap the Add Place map to change the selected coordinates | Passed |
| Submit an empty form and display required-field errors | Passed |
| Create a place without a photo and return to the refreshed map | Passed |
| Select a photo, create a place and upload the photo | Passed |
| Preserve the draft name and category through screen rotation | Passed |

The nearby API confirmed three distinct test places, including one without a
photo and two with photos. Both stored photos matched the generated PNG fixture
byte-for-byte when retrieved through the backend.

Automated selection of the temporary photos through the Android 11 document
picker was unreliable because its media index displayed incorrect file size
metadata. Manual selection of the generated image succeeded. Corrupt-image
rejection and forced photo-upload retry were verified in the earlier emulator
integration tests; those specific error scenarios were not reproduced on this
physical device.

## Cleanup

The test installation, generated phone files, backend photo files, USB
forwarding and disposable database were removed. Location and display rotation
settings were restored. The temporary device configuration, test fixture data
and device identifiers are excluded from the repository.
