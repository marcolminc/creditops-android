package com.marcolminc.creditopsv2

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

const val NOTIFICATION_DESTINATION_LOANS = "loans"
const val NOTIFICATION_DESTINATION_APPROVALS = "approvals"
const val NOTIFICATION_DESTINATION_COLLECTIONS = "collections"
const val NOTIFICATION_DESTINATION_HOME = "home"

data class LocalNotification(
    val id: Long,
    val userId: Int,
    val eventKey: String,
    val title: String,
    val message: String,
    val category: String,
    val destination: String?,
    val entityId: Int?,
    val createdAt: Long,
    val isRead: Boolean,
    val source: String
)

private class CreditOpsLocalDatabase(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE notifications (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                event_key TEXT NOT NULL,
                title TEXT NOT NULL,
                message TEXT NOT NULL,
                category TEXT NOT NULL,
                destination TEXT,
                entity_id INTEGER,
                created_at INTEGER NOT NULL,
                is_read INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL DEFAULT 'local',
                UNIQUE(user_id, event_key)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE INDEX index_notifications_user_created
            ON notifications(user_id, created_at DESC)
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE notification_sync_state (
                user_id INTEGER NOT NULL,
                state_key TEXT NOT NULL,
                state_value TEXT,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY(user_id, state_key)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the initial local notification schema.
    }

    companion object {
        const val DATABASE_NAME = "creditops_local.db"
        private const val DATABASE_VERSION = 1
    }
}

class NotificationRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val database = CreditOpsLocalDatabase(appContext)
    private val _notifications = MutableStateFlow<List<LocalNotification>>(emptyList())
    private val _unreadCount = MutableStateFlow(0)

    val notifications: StateFlow<List<LocalNotification>> = _notifications.asStateFlow()
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    suspend fun refresh(userId: Int) = withContext(Dispatchers.IO) {
        val items = mutableListOf<LocalNotification>()
        database.readableDatabase.query(
            "notifications",
            arrayOf(
                "id", "user_id", "event_key", "title", "message", "category",
                "destination", "entity_id", "created_at", "is_read", "source"
            ),
            "user_id = ?",
            arrayOf(userId.toString()),
            null,
            null,
            "created_at DESC, id DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                items += LocalNotification(
                    id = cursor.getLong(0),
                    userId = cursor.getInt(1),
                    eventKey = cursor.getString(2),
                    title = cursor.getString(3),
                    message = cursor.getString(4),
                    category = cursor.getString(5),
                    destination = cursor.getStringOrNull(6),
                    entityId = cursor.getIntOrNull(7),
                    createdAt = cursor.getLong(8),
                    isRead = cursor.getInt(9) == 1,
                    source = cursor.getString(10)
                )
            }
        }
        _notifications.value = items
        _unreadCount.value = items.count { !it.isRead }
    }

    suspend fun insert(
        userId: Int,
        eventKey: String,
        title: String,
        message: String,
        category: String,
        destination: String? = null,
        entityId: Int? = null,
        source: String = "server_snapshot",
        showTray: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("user_id", userId)
            put("event_key", eventKey)
            put("title", title)
            put("message", message)
            put("category", category)
            put("destination", destination)
            if (entityId == null) putNull("entity_id") else put("entity_id", entityId)
            put("created_at", System.currentTimeMillis())
            put("is_read", 0)
            put("source", source)
        }
        val id = database.writableDatabase.insertWithOnConflict(
            "notifications",
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
        if (id > 0) {
            val item = LocalNotification(
                id = id,
                userId = userId,
                eventKey = eventKey,
                title = title,
                message = message,
                category = category,
                destination = destination,
                entityId = entityId,
                createdAt = values.getAsLong("created_at"),
                isRead = false,
                source = source
            )
            if (showTray) NotificationTray.show(appContext, item)
            refresh(userId)
            true
        } else {
            false
        }
    }

    suspend fun markRead(notificationId: Long, userId: Int) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("is_read", 1) }
        database.writableDatabase.update(
            "notifications",
            values,
            "id = ? AND user_id = ?",
            arrayOf(notificationId.toString(), userId.toString())
        )
        refresh(userId)
    }

    suspend fun markAllRead(userId: Int) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply { put("is_read", 1) }
        database.writableDatabase.update(
            "notifications",
            values,
            "user_id = ? AND is_read = 0",
            arrayOf(userId.toString())
        )
        refresh(userId)
    }

    suspend fun clear(userId: Int) = withContext(Dispatchers.IO) {
        database.writableDatabase.delete(
            "notifications",
            "user_id = ?",
            arrayOf(userId.toString())
        )
        refresh(userId)
    }

    suspend fun readSyncState(userId: Int, key: String): String? = withContext(Dispatchers.IO) {
        database.readableDatabase.query(
            "notification_sync_state",
            arrayOf("state_value"),
            "user_id = ? AND state_key = ?",
            arrayOf(userId.toString(), key),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getStringOrNull(0) else null
        }
    }

    suspend fun writeSyncState(userId: Int, key: String, value: String?) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("user_id", userId)
            put("state_key", key)
            put("state_value", value)
            put("updated_at", System.currentTimeMillis())
        }
        database.writableDatabase.insertWithOnConflict(
            "notification_sync_state",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
        Unit
    }

    companion object {
        @Volatile
        private var instance: NotificationRepository? = null

        fun get(context: Context): NotificationRepository = instance ?: synchronized(this) {
            instance ?: NotificationRepository(context).also { instance = it }
        }
    }
}

object NotificationTray {
    private const val ACTIONS_CHANNEL = "creditops_actions"
    private const val REMINDERS_CHANNEL = "creditops_reminders"
    const val EXTRA_NOTIFICATION_ID = "creditops_notification_id"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    ACTIONS_CHANNEL,
                    "Credit decisions and actions",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Loan decisions, approvals and other workflow changes"
                },
                NotificationChannel(
                    REMINDERS_CHANNEL,
                    "Collections and reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Installments, arrears and daily collection reminders"
                }
            )
        )
    }

    fun show(context: Context, item: LocalNotification) {
        createChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ID, item.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            item.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val channel = if (item.category == "reminder") REMINDERS_CHANNEL else ACTIONS_CHANNEL
        val publicVersion = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_creditops)
            .setContentTitle("CreditOps update")
            .setContentText("Open CreditOps to view this notification.")
            .setColor(0xFF00695C.toInt())
            .build()
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_creditops)
            .setContentTitle(item.title)
            .setContentText(item.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.message))
            .setColor(0xFF00695C.toInt())
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()

        NotificationManagerCompat.from(context).notify(item.id.hashCode(), notification)
    }
}

object NotificationOpenRequest {
    private val _notificationId = MutableStateFlow<Long?>(null)
    val notificationId: StateFlow<Long?> = _notificationId.asStateFlow()

    fun accept(intent: Intent?) {
        val id = intent?.getLongExtra(NotificationTray.EXTRA_NOTIFICATION_ID, -1L) ?: -1L
        if (id > 0L) _notificationId.value = id
    }

    fun consume() {
        _notificationId.value = null
    }
}

object NotificationPromptPreferences {
    private const val PREFS = "creditops_notification_preferences"
    private const val KEY_PERMISSION_PROMPTED = "permission_prompted"

    fun wasPrompted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_PERMISSION_PROMPTED, false)

    fun markPrompted(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMISSION_PROMPTED, true)
            .apply()
    }
}

private fun android.database.Cursor.getStringOrNull(index: Int): String? =
    if (isNull(index)) null else getString(index)

private fun android.database.Cursor.getIntOrNull(index: Int): Int? =
    if (isNull(index)) null else getInt(index)
