package com.marcolminc.creditopsv2

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.util.UUID

object DeviceIdentity {
    fun resolveDeviceId(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()

        return androidId
            ?.takeIf { it.isNotBlank() && it != "9774d56d682e549c" }
            ?.let { "android-$it" }
            ?: "android-${UUID.randomUUID()}"
    }

    fun resolveDeviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val raw = when {
            manufacturer.isBlank() && model.isBlank() -> "Android device"
            manufacturer.isBlank() -> model
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
        return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

    fun resolveOsVersion(): String = "Android ${Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString()}"

    fun resolveAppVersion(context: Context): String? {
        return runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName
        }.getOrNull()
    }
}
