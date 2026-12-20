# Role C: offline favorites and sync test

Phase 3 test list for the favorites (Room) and the server sync. Run it on the emulator
or on a physical device. The backend must be running and `API_BASE_URL` must reach it.

## How the sync works

- Screens read the favorites only from Room. Every change is written to Room first,
  marked `syncState` = 1 (pending add) or 2 (pending remove), then sent to the server.
- `FavoriteRepository.sync()` sends pending changes, then replaces the synced rows with
  `GET /favorites`. It runs when the saved places screen opens, after login, and when the
  network comes back (`ConnectivityManager` callback started in `HoodieApp`).
- On logout the local table is emptied, so another user never sees it.

## Test cases

Preparation: log in, open a place from the map, make sure it loads.

| # | Steps | Expected |
|---|-------|----------|
| 1 | Online: tap the favorite button on a place | Button text changes to "Favorilerden çıkar"; snackbar "Favorilere eklendi."; the place is in Saved places; `GET /favorites` lists it | Passed
| 2 | Online: tap it again | Removed from Saved places and from `GET /favorites` | Passed
| 3 | Add favorites online, turn on airplane mode, open Saved places | List is still shown from Room; snackbar says it could not sync | Passed
| 4 | Offline: open a favorite from the list | Detail opens from the stored copy with the red "Çevrimdışı kopya" notice; no review form | Passed
| 5 | Offline: open a place that is not a favorite | Error screen with a retry button (no crash) | Passed
| 6 | Offline, on a loaded detail screen: tap favorite | Snackbar "Bağlantı yok: değişiklik cihaza kaydedildi…"; place appears in the list with "Eşitlenmeyi bekliyor" | Passed
| 7 | Continue from 6: turn the network back on, wait a few seconds | The "Eşitlenmeyi bekliyor" label disappears; `GET /favorites` now contains the place | Passed
| 8 | Offline: remove a synced favorite from its detail screen | It disappears from the list at once; after the network returns it is gone on the server | Passed
| 9 | Offline: add a favorite, then remove it again, then go online | Nothing remains on the server and in the list | Passed
| 10 | Add a favorite on the server with curl (`POST /favorites`), open Saved places | The new favorite shows up after the sync (server to Room) | Passed
| 11 | Remove a favorite on the server with curl, press "Eşitle" | It disappears from the list | Passed
| 12 | Log out, log in as another user | The list is empty or shows only that user's favorites | Passed
| 13 | Write a review (rating + text), then a rating-only review | Both appear at the top of the list; the average rating updates | Passed
| 14 | Send a review without choosing a rating | Snackbar asks for a rating; nothing is sent | Passed

## Known limits

- A favorite change made offline is lost if the token expires (401) before the network
  returns, because the token deletion logs the user out and the table is emptied.
- Opening the detail of a non-favorite place needs a connection.
- A place deleted on the server is dropped from the list at the next sync.
