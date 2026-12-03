package com.hoodie.app.util

/**
 * Giriş sonrası backend'in verdiği JWT'yi cihazda saklar.
 *
 * TODO: SharedPreferences (Context.getSharedPreferences) ile yazılacak:
 *  - saveToken(token: String)
 *  - getToken(): String?
 *  - clear()   (çıkış yaparken)
 *  Token hiçbir zaman log'a yazılmamalı.
 */
class TokenStore
