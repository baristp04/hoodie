package com.hoodie.app.data.repo

/**
 * Favori işlemleri: hem backend'e hem yerel Room veritabanına yazar.
 *
 * Depo (repository) katmanı, ViewModel'leri veri kaynağının ayrıntılarından
 * (ağ mı, yerel veritabanı mı) soyutlar.
 *
 * TODO: Favori ekleme/çıkarmayı ApiService'e gönder ve FavoriteDao ile yerelde sakla; listeyi çevrimdışı için Room'dan oku.
 */
class FavoriteRepository
