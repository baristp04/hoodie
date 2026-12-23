# Role A: login, session and error response test

Test list for register, login, logout, the stored session and the JSON error responses.
Performed at `c95b71e`.

## Environment

- Android API 36 emulator (Pixel 6, portrait unless noted) with the debug APK.
- The actual Ktor backend, without `JWT_SECRET`, so every server start uses a new secret.
- A disposable local PostgreSQL 18 database filled by the server's own seed. The shared Neon
  database was not used.

## App

"Token" is the value `TokenStore` keeps in SharedPreferences. Its presence was checked directly
on the device after each step that should store or delete it.

### Form and server errors

| # | Steps | Expected | Result |
|---|-------|----------|--------|
| 1 | Open the app for the first time | Login screen; no menu in the toolbar | Passed |
| 2 | Submit the empty login form | "E-posta adresini gir." and "Parolanı gir." under the fields | Passed |
| 3 | E-mail `abc`, password `123` | "Geçerli bir e-posta adresi gir." and "Parola en az 6 karakter olmalı." | Passed |
| 4 | Existing e-mail, wrong password | "E-posta veya parola hatalı."; no token | Passed |
| 5 | Unknown e-mail | The same message as in 4, so it does not reveal which e-mails exist | Passed |
| 6 | Switch to register, leave the display name empty | "Görünen adını gir." | Passed |
| 7 | Register with an e-mail that is already used | "Bu e-posta adresiyle zaten bir hesap var."; no token | Passed |
| 8 | Submit with Wi-Fi and mobile data off | "Sunucuya bağlanılamadı. İnternet bağlantını kontrol edip tekrar dene."; no token | Passed |

### Login and session

| # | Steps | Expected | Result |
|---|-------|----------|--------|
| 9 | Register as `Demo@Hoodie.dev` | Keşfet opens; token stored | Passed |
| 10 | Log in to the same account as `demo@hoodie.dev` | Keşfet opens; letter case does not matter | Passed |
| 11 | Submit while the server does not answer (process paused) | Progress bar shown; fields and buttons disabled | Passed |
| 12 | Rotate the device during 11, then let the server answer | Still loading after the rotation; the login then completes | Passed |
| 13 | Close the app completely and open it again | Keşfet opens without a login | Passed |
| 14 | The same as 13 without a connection | Keşfet opens; being offline does not log the user out | Passed |

### Logout and rejected tokens

| # | Steps | Expected | Result |
|---|-------|----------|--------|
| 15 | Menu → Çıkış yap | Login screen; token deleted; menu hidden | Passed |
| 16 | Press Back after 15 | The app closes; no protected screen comes back | Passed |
| 17 | Log out from the Kaydedilenler screen | Login screen; token deleted | Passed |
| 18 | Damage the stored token, open the app | Server answers `401`; token deleted; login screen | Passed |
| 19 | Restart the server, open the app | As in 18, because the new secret rejects old tokens | Passed |
| 20 | Delete the signed-in user from the database, open the app | `GET /auth/me` answers `404`; token deleted; login screen | Passed |

## API

Checked with `curl`. Every error body has the form `{"error": "..."}`.

| # | Request | Expected | Result |
|---|---------|----------|--------|
| 21 | Register with ` Api@Hoodie.dev ` (spaces, capitals) | `201`; the response contains `api@hoodie.dev` | Passed |
| 22 | Register the same e-mail again | `409` | Passed |
| 23 | Register with a 5-character password, with an e-mail without `@`, with missing fields | `400` for each | Passed |
| 24 | Login with a body that is not valid JSON | `400` | Passed |
| 25 | Login with a wrong password, and with an unknown e-mail | `401` with the same message | Passed |
| 26 | `GET /auth/me` with a valid token, without one, with a broken one | `200`, `401`, `401` | Passed |
| 27 | `GET /favorites`, `POST /places`, `POST /places/1/reviews` without a token | `401` for each | Passed |
| 28 | Unknown route; `GET /auth/login` | `404`; `405` | Passed |

## Logs

After the whole run, including the [demo scenario](DEMO.md), logcat and the server log contained
no token and no password, and the app had not crashed.

## Notes

- In landscape the progress bar is below the visible part of the login form; scroll down to see
  it. The disabled fields and buttons are visible without scrolling.
- Not tested: expiry of a token after 7 days. The server rejects an expired token and a broken
  token in the same way (`401`), and the app's reaction to `401` is covered by 18 and 19.
