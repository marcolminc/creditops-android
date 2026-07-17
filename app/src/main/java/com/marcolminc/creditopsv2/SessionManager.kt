package com.marcolminc.creditopsv2

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

class SessionManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = appContext.getSharedPreferences("creditops_prefs", Context.MODE_PRIVATE)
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

    fun getOrCreateDeviceId(context: Context): String {
        prefs.getString("device_id", null)?.let { return it }
        val resolved = DeviceIdentity.resolveDeviceId(context)
        prefs.edit().putString("device_id", resolved).apply()
        return resolved
    }

    fun getDeviceName(): String = prefs.getString("device_name", null)
        ?: DeviceIdentity.resolveDeviceName().also { prefs.edit().putString("device_name", it).apply() }

    fun getDevicePlatform(): String = "android"

    fun getAppVersion(context: Context): String? = DeviceIdentity.resolveAppVersion(context)

    fun getOsVersion(): String = DeviceIdentity.resolveOsVersion()

    fun clearSessionOnly() {
        prefs.edit()
            .remove("auth_token")
            .remove("user_data")
            .apply()
    }

    fun clear() {
        val deviceId = prefs.getString("device_id", null)
        val deviceName = prefs.getString("device_name", null)
        prefs.edit().clear().apply()
        prefs.edit()
            .putString("device_id", deviceId)
            .putString("device_name", deviceName)
            .apply()
    }

    fun clearForRemoteWipe() {
        val deviceId = prefs.getString("device_id", null)
        val deviceName = prefs.getString("device_name", null)
        prefs.edit().clear().apply()
        appContext.getSharedPreferences("creditops_onboarding_drafts", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        prefs.edit()
            .putString("device_id", deviceId)
            .putString("device_name", deviceName)
            .apply()
    }
}
