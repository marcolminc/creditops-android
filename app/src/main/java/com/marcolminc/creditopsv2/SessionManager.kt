package com.marcolminc.creditopsv2

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

class SessionManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("creditops_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    fun saveAuth(response: AuthResponse) {
        prefs.edit().putString("auth_token", response.accessToken).apply()
        prefs.edit().putString("user_data", gson.toJson(response.user)).apply()
    }

    fun getUser(): User? {
        val json = prefs.getString("user_data", null) ?: return null
        return gson.fromJson(json, User::class.java)
    }

    fun saveUser(user: User) {
        prefs.edit().putString("user_data", gson.toJson(user)).apply()
    }

    fun getToken(): String? = prefs.getString("auth_token", null)

    fun getAuthHeader(): String? = getToken()?.let { "Bearer $it" }

    fun clear() {
        prefs.edit().clear().apply()
    }
}
