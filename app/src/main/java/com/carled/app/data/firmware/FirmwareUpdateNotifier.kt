package com.carled.app.data.firmware

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.carled.app.presentation.screens.control.FirmwareUpdateNotice

object FirmwareUpdateNotifier {

    const val CHANNEL_ID = "firmware_updates"

    /** Read by the launcher Activity (onCreate / onNewIntent) to navigate straight to DeviceInfoScreen. */
    const val EXTRA_OPEN_DEVICE_ID = "com.carled.app.EXTRA_OPEN_DEVICE_ID"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Cập nhật firmware",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Thông báo khi có firmware mới cho thiết bị LED của bạn."
        }
        manager.createNotificationChannel(channel)
    }

    fun notify(context: Context, notice: FirmwareUpdateNotice) {
        // No-op (not a crash) pre-33 if the user has disabled notifications for the app;
        // on 33+ this also reflects a denied POST_NOTIFICATIONS permission.
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        ensureChannel(context)

        val title = if (notice.isRollback) {
            "Cần cập nhật bản ổn định cho ${notice.deviceName}"
        } else {
            "Có firmware mới cho ${notice.deviceName}"
        }
        val text = notice.currentVersion
            ?.takeIf { it.isNotBlank() }
            ?.let { "v$it → v${notice.targetVersion}" }
            ?: "Phiên bản v${notice.targetVersion} đã sẵn sàng để cài đặt."

        // Uses the app's own launcher Activity rather than naming it directly, since
        // this module doesn't know your Activity's class name — see EXTRA_OPEN_DEVICE_ID.
        val openIntent = (context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent())
            .apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_DEVICE_ID, notice.deviceId)
            }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notice.deviceIdLong.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            // TODO: swap for a proper monochrome status-bar icon asset before shipping;
            // this built-in glyph only avoids a missing-resource crash in the meantime.
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(notice.changelog?.takeIf { it.isNotBlank() } ?: text)
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        // Stable per-device notification id: a later check replaces this device's
        // notification instead of stacking a duplicate one.
        NotificationManagerCompat.from(context).notify(notice.deviceIdLong.toInt(), notification)
    }
}