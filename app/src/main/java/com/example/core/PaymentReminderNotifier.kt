package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.ReceivePayAlert

object PaymentReminderNotifier {
    private const val CHANNEL_ID = "mywealth_payment_reminders"
    private const val CHANNEL_NAME = "Payment Reminders"

    fun hasNotificationPermission(context: Context): Boolean {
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
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for overdue, due-today, 3-day-prior, and custom receivable/payable reminders."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun notifyAlerts(context: Context, alerts: List<ReceivePayAlert>, hideAmounts: Boolean): Int {
        if (alerts.isEmpty() || !hasNotificationPermission(context)) return 0
        ensureChannel(context)
        val manager = NotificationManagerCompat.from(context)
        var sent = 0
        alerts.take(4).forEachIndexed { idx, alert ->
            val amtText = InrFormatter.formatPaise(alert.entry.remainingPaise, hidden = hideAmounts)
            val directionVerb = if (alert.entry.isReceivable) "Collect" else "Pay"
            val title = "${alert.triggerLabel}: ${alert.entry.personName}"
            val body = "$directionVerb $amtText • ${alert.entry.purpose.ifBlank { "Payment due" }} (${alert.entry.expectedDueDate})"
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            try {
                manager.notify(4000 + idx, notification)
                sent++
            } catch (_: SecurityException) {
                // Permission revoked mid-flight; stop gracefully
                return sent
            }
        }
        return sent
    }

    fun notifyCommitmentAlerts(
        context: Context,
        alerts: List<com.example.data.model.CommitmentAlert>,
        hideAmounts: Boolean
    ): Int {
        if (alerts.isEmpty() || !hasNotificationPermission(context)) return 0
        ensureChannel(context)
        val manager = NotificationManagerCompat.from(context)
        var sent = 0
        alerts.take(4).forEachIndexed { idx, alert ->
            val amtText = InrFormatter.formatPaise(alert.amountPaise, hidden = hideAmounts)
            val title = "${alert.triggerLabel}: ${alert.title}"
            val body = "${alert.kind.label} • $amtText (${alert.dueDate})"
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            try {
                manager.notify(5000 + idx, notification)
                sent++
            } catch (_: SecurityException) {
                return sent
            }
        }
        return sent
    }
}
