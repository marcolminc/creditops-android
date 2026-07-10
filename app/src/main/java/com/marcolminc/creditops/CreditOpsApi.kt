package com.marcolminc.creditops

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST

interface CreditOpsApi {
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    companion object {
        const val BASE_URL = "https://creditops-api.duckdns.org/api/v1/"
    }
}
