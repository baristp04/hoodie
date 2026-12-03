package com.hoodie.app.data.remote

/**
 * Retrofit ve OkHttp istemcisini oluşturan tekil (singleton) nesne.
 *
 * TODO: Kurulacak yapı:
 *  1. Json { ignoreUnknownKeys = true } ayarlı bir kotlinx.serialization örneği.
 *  2. OkHttpClient: her isteğe TokenStore'daki JWT'yi
 *     "Authorization: Bearer <token>" başlığı olarak ekleyen bir Interceptor.
 *  3. Retrofit.Builder()
 *       .baseUrl(BuildConfig.API_BASE_URL)
 *       .client(okHttpClient)
 *       .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
 *  4. `val api: ApiService` — retrofit.create(ApiService::class.java)
 */
object ApiClient
