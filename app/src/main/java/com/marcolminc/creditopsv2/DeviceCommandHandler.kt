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