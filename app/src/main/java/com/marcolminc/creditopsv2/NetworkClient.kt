package com.marcolminc.creditopsv2

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

object NetworkClient {
    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val reachabilityClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .writeTimeout(3, TimeUnit.SECONDS)
        .build()

    private val client = OkHttpClient.Builder()
        .addInterceptor { chain ->
            try {
                val response = chain.proceed(chain.request())
                NetworkConnectionMonitor.reportConnectionRestored()
                response
            } catch (e: IOException) {
                NetworkConnectionMonitor.reportIfConnectionFailure(e)
                throw e
            }
        }
        .addInterceptor(logging)
        .build()

    val api: CreditOpsApi by lazy {
        Retrofit.Builder()
            .baseUrl(CreditOpsApi.BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .client(client)
            .build()
            .create(CreditOpsApi::class.java)
    }

    suspend fun isServerReachable(): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(CreditOpsApi.BASE_URL)
                .get()
                .build()

            reachabilityClient.newCall(request).execute().use {
                NetworkConnectionMonitor.reportConnectionRestored()
                true
            }
        } catch (e: IOException) {
            NetworkConnectionMonitor.reportIfConnectionFailure(e)
            false
        }
    }
}
