# Demo scenario

A walkthrough of the whole app on one emulator, for the presentation. Two accounts are used: a new
one, and the seed account `ayse@hoodie.dev` / `test123`. Texts in **bold** are what the app shows.

## Before the presentation

1. Start the backend (`cd backend && ./gradlew run`) and wait for `Responding at http://0.0.0.0:8080`.
   `curl http://localhost:8080/health` must print `ok`.
2. Start the emulator and install the app (`cd android && ./gradlew installDebug`). If the app was
   used before, clear its data so it starts on the login screen without a location permission:
   ```sh
   adb shell pm clear com.hoodie.app
   ```
3. Set the emulator's location to Moda, where the sample places are (longitude comes first):
   ```sh
   adb emu geo fix 29.0253 40.9862
   ```
4. Put a photo (JPEG, PNG or WebP, at most 5 MB) on the emulator by dragging the file onto its window.
5. Do not restart the backend from here on: without `JWT_SECRET`, a restart logs everyone out.

The new account and the new place stay in the database. For a second rehearsal use another e-mail,
otherwise step 2 answers that the e-mail is taken.
The place counts below assume a database with only the sample data; places added earlier raise them.

## Steps

| # | Do | The audience sees | Worth saying |
|---|----|-------------------|--------------|
| 1 | Enter `test@hoodie.dev` and a wrong password, tap **Giriş yap** | **E-posta veya parola hatalı.** | The message does not reveal whether the e-mail exists |
| 2 | Tap **Hesabın yok mu? Kayıt ol**, enter a name, a new e-mail and a password, tap **Kayıt ol** | The Keşfet map opens | The password is stored only as a BCrypt hash; the app keeps a JWT valid for 7 days |
| 3 | Tap the round location button (crosshair) on the map, allow the location | The map moves to Moda; **Aranan bölgenin 2 km çevresinde 9 mekan bulundu.** | The server searches around the point and sorts by distance |
| 3a | Type `modern` in the search bar, then clear it with the cross; tap the **Kafe** chip, then **Tümü** | The map moves to İstanbul Modern; **“modern” için 20 km çevrede 1 mekan bulundu.** Then the 9 places again, only the cafe, and all 9 | A text search looks 20 km far instead of 2 km; both filters run on the server |
| 4 | Tap **Mekan ekle**, enter a name, choose **Kafe**, set **Açılış** and **Kapanış**, tap a point on the small map, choose the photo, tap **Mekanı kaydet** | Back on the map with one more marker; the count is now 10 | The place is created first, then the photo is uploaded |
| 5 | Tap the new marker, then the panel that opens below the map | The panel shows the name, category and distance; then the detail screen with the photo, the opening hours with **Açık** or **Kapalı**, **Henüz puan yok** and **Ekleyen:** followed by your name | |
| 6 | Tap the heart on the photo | The heart is filled; **Favorilere eklendi.** | |
| 7 | Choose 4 stars, write a comment, tap **Gönder** | The review appears; the rating is 4,0 with 1 review | |
| 7a | Tap the share button on the photo, close the sheet, tap **Yol tarifi al**, then go back to the app | The share sheet with the name, address, rating and a map link; then the route in Google Maps | Both use implicit intents. Without Google Maps the route opens in the browser |
| 7b | Go back, tap the **Konser** chip, tap a marker, open its details; go back and tap **Tümü** | The panel shows the date next to the category, the details show start and end | Events have dates instead of opening hours; the map leaves out events that are over |
| 8 | Go back, tap the heart at the top of the map | Your name and e-mail; the new place is in the list under **Favoriler** | The list is read from Room, not from the network |
| 9 | Turn on airplane mode, tap the place in the list | The detail opens with **Çevrimdışı kopya gösteriliyor…** | |
| 10 | Tap the heart twice (remove, then add again), go back | **Eşitlenmeyi bekliyor** under the place | The change is saved on the device first |
| 11 | Turn off airplane mode, wait a few seconds | The label disappears by itself | The app syncs when the connection returns |
| 11a | Tap the **Eklediklerim** tab, tap ⋮ next to the new place → **Düzenle**, change the name, tap **Değişiklikleri kaydet** | **Değişiklikler kaydedildi.**; the new name is in the list | Only the user who added a place can change it; the server answers others with 403 |
| 11b | Tap ⋮ → **Sil**, rotate the device, tap **Vazgeç** | The question stays open after the rotation | Step 14 needs the place, so it is not deleted here |
| 12 | Tap **Çıkış yap** next to your name | Login screen; Back closes the app | |
| 13 | Log in as `ayse@hoodie.dev` / `test123`, tap the heart at the top of the map | **Henüz favori mekanın yok…** | Favorites belong to the account; the local copy is deleted at logout |
| 14 | Go back, open the new place from its marker and panel, give it 5 stars, tap **Gönder** | The rating becomes 4,5 with 2 reviews | Places and reviews are shared by all users |

Airplane mode can be switched in the quick settings or with
`adb shell cmd connectivity airplane-mode enable` (and `disable`).

## If something goes wrong

| Problem | What to do |
|---------|------------|
| **Sunucuya bağlanılamadı…** | Check that airplane mode is off and `curl http://localhost:8080/health` prints `ok` |
| The app returns to the login screen | The backend was restarted; log in again |
| **Konum alınamadı…** | Run the `adb emu geo fix` command again, then tap the location button |
| Map tiles do not load | Check that the emulator has internet access; tiles come from OpenStreetMap, not from our server |
| Two markers overlap | Zoom in on the map. In step 4, choose a point away from the existing markers |

## Rehearsal

The steps were run at `c95b71e` on an Android API 36 emulator with the actual backend and a
disposable local PostgreSQL database; all of them gave the results above. Two differences from the
table: step 2 was done with a new account, but steps 3–12 with the seed account `test@hoodie.dev`,
and the emulator had no window, so location, airplane mode and the photo were set with `adb`.

That rehearsal used the screens before the redesign; the table was then updated to the new buttons.
Steps 7b, 11a and 11b, the profile and the new place counts were added later and have not been
rehearsed on an emulator yet.
