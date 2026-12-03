# Hoodie Backend

Ktor (Netty) ile yazılmış REST API. `0.0.0.0:8080` adresini dinler ve Neon PostgreSQL
veritabanını kullanır. Endpoint sözleşmesi: [../docs/API.md](../docs/API.md).

## Dosya düzeni

```
backend/
├─ build.gradle.kts          Eklentiler ve bağımlılıklar
├─ gradle/libs.versions.toml Tüm sürümler (version catalog)
├─ uploads/                  Yüklenen fotoğraflar (git'e girmez), /uploads/... adresinden sunulur
└─ src/main/
   ├─ resources/logback.xml  Log ayarları
   └─ kotlin/com/hoodie/
      ├─ Application.kt      main() ve module(): eklentileri sırayla kurar
      ├─ plugins/            Ktor eklentileri, her biri ayrı dosyada
      │  ├─ Serialization.kt   JSON (kotlinx.serialization)
      │  ├─ Security.kt        JWT doğrulama (JWT_SECRET)
      │  ├─ StatusPages.kt     Hata → HTTP durum kodu
      │  ├─ Database.kt        HikariCP + Exposed bağlantısı
      │  └─ Routing.kt         Tüm rotaları bir araya getirir, /health burada
      ├─ routes/             Özellik başına rota dosyaları (fun Route.xxxRoutes())
      │  ├─ AuthRoutes.kt      /auth/register, /auth/login
      │  ├─ PlaceRoutes.kt     /places, /places/{id}, /places/{id}/photos
      │  ├─ ReviewRoutes.kt    /places/{id}/reviews
      │  └─ FavoriteRoutes.kt  /favorites
      ├─ db/
      │  ├─ Tables.kt          Exposed tablo tanımları
      │  └─ Seed.kt            Geliştirme için örnek veriler
      └─ models/Dto.kt       İstek/yanıt modelleri (@Serializable)
```

Yeni bir endpoint eklerken: modeli `models/` altına, rotayı ilgili `routes/` dosyasına yazın.
Yeni bir rota dosyası açarsanız `plugins/Routing.kt` içinden çağırın.

## Gereksinimler

- JDK 17 (`java -version` ile kontrol edin)
- Gradle'ı ayrıca kurmanız gerekmez; `./gradlew` doğru sürümü kendisi indirir.

## Ortam değişkenleri

Sunucu açılırken şu değişkenleri okur. Biri eksikse hangisinin eksik olduğunu söyleyen bir
hata verip durur.

| Değişken | Açıklama |
|----------|----------|
| `DATABASE_URL` | JDBC adresi: `jdbc:postgresql://<neon-host>/<veritabanı>?sslmode=require` |
| `DATABASE_USER` | Veritabanı kullanıcı adı |
| `DATABASE_PASSWORD` | Veritabanı parolası |
| `JWT_SECRET` | JWT imzalama anahtarı (uzun, rastgele bir değer) |

Neon panelindeki bağlantı adresi `postgresql://kullanici:parola@host/db` biçimindedir. Başına
`jdbc:` ekleyin, kullanıcı adını ve parolayı adresten çıkarıp ayrı değişkenlere yazın.

Değerleri kök klasördeki `.env` dosyasında tutun:

```sh
DATABASE_URL=jdbc:postgresql://...
DATABASE_USER=...
DATABASE_PASSWORD=...
JWT_SECRET=...
```

Gradle `.env` dosyasını kendisi okumaz; çalıştırmadan önce değişkenleri terminale yükleyin:

```sh
# macOS / Linux (bash, zsh)
set -a; source ../.env; set +a
```

```powershell
# Windows (PowerShell)
Get-Content ..\.env | ForEach-Object { $k, $v = $_ -split '=', 2; if ($k) { Set-Item "env:$k" $v } }
```

IntelliJ IDEA'dan çalıştırıyorsanız değişkenleri Run Configuration → *Environment variables*
alanına da girebilirsiniz.

## Komutlar

Tüm komutlar `backend/` klasöründe çalıştırılır (Windows'ta `./gradlew` yerine `gradlew.bat`).

| Komut | Ne yapar |
|-------|----------|
| `./gradlew build` | Derler (testler de çalışır) |
| `./gradlew run` | Sunucuyu `http://localhost:8080` adresinde başlatır |
| `./gradlew clean` | Derleme çıktılarını siler |

Sunucunun çalıştığını kontrol edin:

```sh
curl http://localhost:8080/health
# ok
```

Android emülatörü sunucuya `http://10.0.2.2:8080/` adresinden ulaşır.
