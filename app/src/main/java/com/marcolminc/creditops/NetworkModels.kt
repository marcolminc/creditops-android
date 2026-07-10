package com.marcolminc.creditops

import com.google.gson.annotations.SerializedName

data class LoginRequest(
    val phone: String,
    val pin: String,
    @SerializedName("device_id") val deviceId: String? = null,
    @SerializedName("device_name") val deviceName: String? = null
)

data class AuthResponse(
    @SerializedName("token_type") val tokenType: String,
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("user") val user: User
)

data class User(
    val id: Int,
    val name: String,
    val phone: String,
    val role: String,
    @SerializedName("branch_id") val branchId: Int?,
    @SerializedName("region_id") val regionId: Int?,
    val status: String,
    @SerializedName("must_change_pin") val mustChangePin: Boolean = false,
    val permissions: List<String> = emptyList()
)
