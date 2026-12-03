package com.hoodie.db

// Exposed tablo tanımları bu dosyaya yazılacak.
// Her tablo `object Xxx : Table("xxx")` (veya LongIdTable) olarak tanımlanır.
//
// TODO: Planlanan tablolar ve sütunlar:
//
// users
//   - id            : long, birincil anahtar (otomatik artan)
//   - email         : varchar, benzersiz
//   - password_hash : varchar (BCrypt)
//   - display_name  : varchar
//   - created_at    : timestamp
//
// places
//   - id          : long, birincil anahtar
//   - name        : varchar
//   - description : text, boş olabilir
//   - category    : varchar (örn. kafe, restoran, park, müze)
//   - latitude    : double
//   - longitude   : double
//   - address     : varchar, boş olabilir
//   - created_by  : users.id'ye yabancı anahtar
//   - created_at  : timestamp
//
// photos
//   - id         : long, birincil anahtar
//   - place_id   : places.id'ye yabancı anahtar (mekan silinirse silinir)
//   - file_path  : varchar (uploads/ altındaki dosya adı)
//   - created_at : timestamp
//
// reviews
//   - id         : long, birincil anahtar
//   - place_id   : places.id'ye yabancı anahtar
//   - user_id    : users.id'ye yabancı anahtar
//   - rating     : integer, 1-5 arası (check kısıtı)
//   - comment    : text, boş olabilir
//   - created_at : timestamp
//
// favorites
//   - user_id    : users.id'ye yabancı anahtar
//   - place_id   : places.id'ye yabancı anahtar
//   - created_at : timestamp
//   - birincil anahtar: (user_id, place_id) — aynı mekan iki kez favorilenemez
