$ErrorActionPreference = 'Stop'

$root = Get-Location
$mainPath = Join-Path $root 'app/src/main/java/com/marcolminc/creditopsv2/MainActivity.kt'
$sessionPath = Join-Path $root 'app/src/main/java/com/marcolminc/creditopsv2/SessionManager.kt'
$handlerPath = Join-Path $root 'app/src/main/java/com/marcolminc/creditopsv2/DeviceCommandHandler.kt'

function Read-Text($path) {
    return [System.IO.File]::ReadAllText($path)
}

function Write-Text($path, $text) {
    [System.IO.File]::WriteAllText($path, $text, [System.Text.UTF8Encoding]::new($false))
}

function Add-Import($text, $importLine, $afterLine) {
    if ($text -match [regex]::Escape($importLine)) { return $text }
    if ($text -match [regex]::Escape($afterLine)) {
        return $text.Replace($afterLine, "$afterLine`r`n$importLine")
    }
    $packageEnd = $text.IndexOf("`n`n")
    if ($packageEnd -ge 0) {
        return $text.Insert($packageEnd + 2, "$importLine`r`n")
    }
    throw "Could not add import $importLine"
}

# ---------------- MainActivity.kt ----------------
$main = Read-Text $mainPath
$main = Add-Import $main 'import android.widget.Toast' 'import android.view.WindowManager'
$main = Add-Import $main 'import androidx.compose.ui.platform.LocalContext' 'import androidx.compose.ui.Modifier'
$main = Add-Import $main 'import kotlinx.coroutines.delay' 'import androidx.compose.ui.unit.dp'

if ($main -notmatch 'LocalContext\.current') {
    $main = $main -replace '(var showConnectionLostOverlay by remember \{ mutableStateOf\(false\) \})', "`$1`r`n            val context = LocalContext.current"
}

if ($main -notmatch 'DeviceCommandHandler\.checkPendingCommands') {
    $remoteBlock = @'
            LaunchedEffect(loggedInUser?.id) {
                if (loggedInUser == null) return@LaunchedEffect

                while (loggedInUser != null) {
                    val wiped = DeviceCommandHandler.checkPendingCommands(context)
                    if (wiped) {
                        loggedInUser = null
                        currentScreen = Screen.Login
                        showConnectionLostOverlay = false
                        Toast.makeText(
                            context,
                            "This device was remotely wiped. Sign in again to continue.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@LaunchedEffect
                    }
                    delay(60_000)
                }
            }

'@
    $marker = '            val logoutAction = {'
    $idx = $main.IndexOf($marker)
    if ($idx -lt 0) { throw 'Could not find logoutAction marker in MainActivity.kt' }
    $main = $main.Insert($idx, $remoteBlock)
}

Write-Text $mainPath $main

# ---------------- SessionManager.kt ----------------
$session = Read-Text $sessionPath
if ($session -notmatch 'private val appContext = context\.applicationContext') {
    $exact = 'private val prefs: SharedPreferences = context.getSharedPreferences("creditops_prefs", Context.MODE_PRIVATE)'
    if ($session.Contains($exact)) {
        $replacement = "private val appContext = context.applicationContext`r`n    private val prefs: SharedPreferences = appContext.getSharedPreferences(\"creditops_prefs\", Context.MODE_PRIVATE)"
        $session = $session.Replace($exact, $replacement)
    } else {
        throw 'Could not find SessionManager prefs declaration to add appContext.'
    }
}

if ($session -notmatch 'fun clearForRemoteWipe\(') {
    $method = @'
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
'@
    $lastBrace = $session.LastIndexOf('}')
    if ($lastBrace -lt 0) { throw 'Could not find class closing brace in SessionManager.kt' }
    $session = $session.Substring(0, $lastBrace).TrimEnd() + "`r`n`r`n" + $method + "`r`n" + $session.Substring($lastBrace)
}

Write-Text $sessionPath $session

# ---------------- DeviceCommandHandler.kt ----------------
if (-not (Test-Path $handlerPath)) {
$handler = @'
package com.marcolminc.creditopsv2

import android.content.Context
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object DeviceCommandHandler {
    suspend fun checkPendingCommands(context: Context): Boolean = withContext(Dispatchers.IO) {
        val session = SessionManager(context)
        val auth = session.getAuthHeader() ?: return@withContext false
        val deviceId = session.getOrCreateDeviceId(context)

        val response = runCatching {
            NetworkClient.api.pendingDeviceCommands(auth, deviceId)
        }.getOrElse { return@withContext false }

        if (!response.isSuccessful) return@withContext false

        val commands = extractCommands(response.body())
        val remoteWipe = commands.firstOrNull { command ->
            command.commandType.equals("remote_wipe", ignoreCase = true) &&
                command.status.equals("pending", ignoreCase = true)
        } ?: return@withContext false

        runCatching {
            NetworkClient.api.acknowledgeDeviceCommand(
                auth,
                remoteWipe.id,
                DeviceCommandAckRequest(deviceId)
            )
        }

        session.clearForRemoteWipe()
        true
    }

    private fun extractCommands(body: JsonElement?): List<PendingDeviceCommand> {
        val root = body?.asJsonObjectOrNull() ?: return emptyList()
        val data = root.get("data") ?: return emptyList()
        val array = when {
            data.isJsonArray -> data.asJsonArray
            data.isJsonObject -> data.asJsonObject.get("data")?.asJsonArrayOrNull()
            else -> null
        } ?: return emptyList()

        return array.mapNotNull { item ->
            val obj = item.asJsonObjectOrNull() ?: return@mapNotNull null
            val id = obj.get("id")?.asIntOrNull() ?: return@mapNotNull null
            PendingDeviceCommand(
                id = id,
                commandType = obj.getStringOrEmpty("command_type"),
                status = obj.getStringOrEmpty("status")
            )
        }
    }
}

private data class PendingDeviceCommand(
    val id: Int,
    val commandType: String,
    val status: String
)

private fun JsonElement.asJsonObjectOrNull(): JsonObject? = runCatching { asJsonObject }.getOrNull()
private fun JsonElement.asJsonArrayOrNull(): JsonArray? = runCatching { asJsonArray }.getOrNull()
private fun JsonElement.asIntOrNull(): Int? = runCatching { asInt }.getOrNull()
private fun JsonObject.getStringOrEmpty(name: String): String = get(name)?.takeIf { !it.isJsonNull }?.asString.orEmpty()
'@
    Write-Text $handlerPath $handler
}

Write-Host 'Applied remote wipe polling and acknowledgement changes.'
