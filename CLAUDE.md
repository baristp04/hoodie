# Hoodie — Claude için kurallar

- Kaynak koda ayrıntılı **İngilizce** yorum satırları ekle (ders teslimi istiyor).
- Gizli değerleri (DB parolası, JWT sırrı vb.) koda gömme; `.env` kullan.
- Ortamda devenv varsa komutları `devenv shell -- <komut>` ile çalıştır.

## Yapı
- `backend/` — Ktor (Kotlin), paket `com.hoodie`. Derleme: `cd backend && ./gradlew build`
- `android/` — Android (Kotlin, XML + ViewBinding), paket `com.hoodie.app`. Derleme: `cd android && ./gradlew assembleDebug`
- İki Gradle projesi bağımsızdır; DTO'lar iki tarafta ayrı tanımlanır. Sözleşme: `docs/API.md`.
- Android compileSdk 36'ya sabittir; bağımlılık güncellerken compileSdk 37 isteyen sürümleri seçme.
