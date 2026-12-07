package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.NotificationItem
import com.example.data.model.Student

object AppNotificationHelper {
    const val CHANNEL_ID = "schoolconnect_updates"
    const val BUS_TRACKING_CHANNEL_ID = "schoolconnect_bus_tracking"
    private const val CHANNEL_NAME = "School Updates & Alerts"
    private const val CHANNEL_DESC = "Homework, online classes, notices, timetables, fees, exams and events"
    private const val PREF_PREFIX = "schoolconnect_shown_notifs_"
    private const val KEY_SHOWN_IDS = "shown_ids"
    private const val RECENT_WINDOW_MS = 24L * 60L * 60L * 1000L

    fun filterNotificationsForParent(
        notifications: List<NotificationItem>,
        parentUid: String,
        parentEmail: String,
        students: List<Student>
    ): List<NotificationItem> {
        val cleanEmail = parentEmail.trim().lowercase()
        val classIds = students.map { it.classId.trim() }.filter { it.isNotBlank() }.toSet()
        return notifications.filter { notif ->
            val roleOk = notif.targetRole.isBlank() ||
                notif.targetRole.equals("all", ignoreCase = true) ||
                notif.targetRole.equals("parent", ignoreCase = true)
            if (!roleOk) return@filter false

            val matchesUid = parentUid.isNotBlank() && notif.targetUid == parentUid
            val matchesEmail = cleanEmail.isNotBlank() &&
                notif.targetEmail.trim().lowercase() == cleanEmail
            val matchesBroadcast = notif.targetUid == "ALL" && (
                notif.targetClassId.isBlank() ||
                    notif.targetClassId.equals("ALL", ignoreCase = true) ||
                    notif.targetClassId in classIds
                )
            matchesUid || matchesEmail || matchesBroadcast
        }
    }

    fun canPostSystemNotifications(context: Context): Boolean {
        val managerEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!managerEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun dispatchUnreadDeviceNotifications(
        context: Context,
        uid: String,
        notifications: List<NotificationItem>,
        readIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        if (uid.isBlank() || notifications.isEmpty()) return 0
        ensureChannel(context)

        val prefs = context.getSharedPreferences("$PREF_PREFIX$uid", Context.MODE_PRIVATE)
        val shownSet = (prefs.getStringSet(KEY_SHOWN_IDS, emptySet()) ?: emptySet()).toMutableSet()
        val canPost = canPostSystemNotifications(context)
        var postedCount = 0

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toNotify = notifications.filter { notif ->
            if (notif.id.isBlank()) return@filter false
            if (notif.id in readIds || notif.id in shownSet) return@filter false
            val createdMs = notif.createdAt?.let { it.seconds * 1000L } ?: nowMillis
            (nowMillis - createdMs) <= RECENT_WINDOW_MS
        }.take(5)

        for (notif in toNotify) {
            if (canPost) {
                val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_school_notification)
                    .setContentTitle(notif.title.ifBlank { "ST. John's School Update" })
                    .setContentText(notif.body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(notif.body))
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setAutoCancel(true)
                    .setContentIntent(contentIntent)
                try {
                    NotificationManagerCompat.from(context).notify(notif.id.hashCode(), builder.build())
                    postedCount++
                    shownSet.add(notif.id)
                } catch (_: SecurityException) {
                    // Permission revoked concurrently
                }
            }
        }

        if (postedCount > 0) {
            prefs.edit().putStringSet(KEY_SHOWN_IDS, shownSet.take(200).toSet()).apply()
        }
        return postedCount
    }

    fun ensureBusTrackingChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(BUS_TRACKING_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    BUS_TRACKING_CHANNEL_ID,
                    context.getString(R.string.driver_tracking_notif_channel),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.driver_tracking_notif_body)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun buildDriverTrackingNotification(
        context: Context,
        busNumber: String,
        routeName: String,
        statusLine: String
    ): android.app.Notification {
        ensureBusTrackingChannel(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            2002,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (busNumber.isNotBlank()) {
            "Bus $busNumber Live GPS Active"
        } else {
            context.getString(R.string.driver_tracking_notif_title)
        }
        val body = buildString {
            if (routeName.isNotBlank()) append("$routeName • ")
            append(statusLine)
        }
        return NotificationCompat.Builder(context, BUS_TRACKING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_school_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(contentIntent)
            .build()
    }
}
