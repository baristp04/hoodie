# Hoodie API Sözleşmesi

Android istemcisi ile Ktor backend'i arasındaki sözleşme bu belgedir. İki taraf DTO'larını
ayrı ayrı tanımlar; alan adları ve davranış burada anlatıldığı gibi olmalıdır.

- Temel adres (emülatörden): `http://10.0.2.2:8080/`
- Gövde biçimi: JSON
- Kimlik doğrulama: 🔒 işaretli endpoint'ler `Authorization: Bearer <JWT>` başlığı ister.

> İstek/yanıt örnekleri endpoint'ler yazıldıkça eklenecek.

## Sağlık

### GET /health
Sunucu ayaktaysa `200` ve `ok` metnini döner.

## Kimlik doğrulama

### POST /auth/register
Yeni kullanıcı oluşturur ve oturum açmış kullanıcı için JWT döner.

### POST /auth/login
E-posta ve parolayı doğrular, JWT döner.

## Mekanlar

### GET /places?lat&lon&radius&category&q
Verilen konuma (`lat`, `lon`) `radius` metre içindeki mekanları listeler.
`category` ile kategoriye göre, `q` ile ad/açıklamada metin araması yapılarak filtrelenebilir.

### GET /places/{id}
Tek bir mekanın ayrıntısı: bilgiler, fotoğraflar, ortalama puan ve yorumlar.

### POST /places 🔒
Yeni mekan ekler. Ekleyen kullanıcı token'dan belirlenir.

### POST /places/{id}/photos 🔒
Mekana fotoğraf yükler (multipart). Dosyalar `/uploads/...` adresinden sunulur.

## Yorumlar

### POST /places/{id}/reviews 🔒
Mekana yorum ve 1–5 arası puan ekler.

## Favoriler

### GET /favorites 🔒
Giriş yapan kullanıcının favori mekanlarını listeler.

### POST /favorites 🔒
Bir mekanı favorilere ekler.

### DELETE /favorites 🔒
Bir mekanı favorilerden çıkarır.
