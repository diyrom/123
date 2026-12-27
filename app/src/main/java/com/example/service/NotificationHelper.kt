package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.CallAlertActivity
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_MONITOR = "rail_monitor_service"
    const val CHANNEL_ALERT = "rail_ticket_alert"
    const val CHANNEL_CALL = "rail_incoming_call"
    const val NOTIFICATION_ID_MONITOR = 1001
    const val NOTIFICATION_ID_CALL = 4001

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return

        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR,
            context.getString(R.string.notification_channel_monitor_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notification_channel_monitor_desc)
            setShowBadge(false)
        }

        val alertSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alertChannel = NotificationChannel(
            CHANNEL_ALERT,
            context.getString(R.string.notification_channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_alert_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 150, 300, 150, 400)
            setSound(
                alertSoundUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: alertSoundUri
        val callChannel = NotificationChannel(
            CHANNEL_CALL,
            context.getString(R.string.notification_channel_call_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notification_channel_call_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 900, 600, 900, 600)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(
                ringtoneUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }

        mgr.createNotificationChannel(monitorChannel)
        mgr.createNotificationChannel(alertChannel)
        mgr.createNotificationChannel(callChannel)
    }

    fun buildMonitorNotification(context: Context, title: String, content: String): Notification {
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "monitor")
        }
        val pi = PendingIntent.getActivity(
            context,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    fun notifyTicketAlert(
        context: Context,
        notificationId: Int,
        title: String,
        content: String,
        enableSound: Boolean = true,
        enableVibrate: Boolean = true,
    ) {
        ensureChannels(context)
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "monitor")
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ALERT)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
        if (!enableSound) builder.setSilent(true)
        if (enableVibrate && Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            builder.setVibrate(longArrayOf(0, 300, 150, 300))
        }
        try {
            mgr.notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS denied by user
        }
    }

    /**
     * Triggers a realistic incoming virtual phone call screen (with ringtone, vibration,
     * lock-screen wake, and Chinese TTS voice broadcast upon answering).
     */
    fun triggerIncomingCallAlert(
        context: Context,
        orderId: String,
        trainCode: String,
        routeSummary: String,
        seatLabel: String,
        passengerSummary: String,
        isDrill: Boolean = false,
        launchImmediately: Boolean = true,
    ) {
        ensureChannels(context)
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return

        val callIntent = CallAlertActivity.createIntent(
            context = context,
            orderId = orderId,
            trainCode = trainCode,
            routeSummary = routeSummary,
            seatLabel = seatLabel,
            passengerSummary = passengerSummary,
            isDrill = isDrill,
        )
        val fullScreenPi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_CALL,
            callIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val payIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra("open_tab", "orders")
            putExtra("open_payment_web", !isDrill)
            putExtra("from_drill_call", isDrill)
        }
        val payPi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_CALL + 1,
            payIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (isDrill) "【演练来电】模拟抢票成功 · $trainCode" else "12306 抢票成功！请立即付款"
        val body = "$routeSummary · $seatLabel · 订单号 $orderId（点击接听语音播报或前往支付）"

        val notification = NotificationCompat.Builder(context, CHANNEL_CALL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(fullScreenPi)
            .setFullScreenIntent(fullScreenPi, true)
            .addAction(android.R.drawable.sym_action_call, "接听播报", fullScreenPi)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "去支付", payPi)
            .build()

        try {
            mgr.notify(NOTIFICATION_ID_CALL, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS denied by user
        }

        if (launchImmediately) {
            try {
                context.startActivity(callIntent)
            } catch (_: Throwable) {
                // Background start restriction on newer Android: fullScreenIntent notification handles wake-up
            }
        }
    }

    fun cancelIncomingCallNotification(context: Context) {
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        mgr.cancel(NOTIFICATION_ID_CALL)
    }
}
