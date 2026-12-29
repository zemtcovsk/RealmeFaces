package ru.realme.watchport

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder

internal object TransferSession {
    private var instance: VeryFitBleClient? = null
    fun client(context: Context): VeryFitBleClient = instance ?: VeryFitBleClient(context.applicationContext).also { instance = it }
}

class TransferService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.transfer_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val progress = intent?.getIntExtra("progress", 0) ?: 0
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(getString(R.string.transfer_channel))
            .setContentText(getString(R.string.transfer_progress, progress))
            .setProgress(100, progress, false).setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(pending).build()
        startForeground(51, notification)
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
    companion object {
        private const val CHANNEL = "watch_transfer"
        private var active = false
        fun update(context: Context, progress: Int) {
            if (active) {
                val manager = context.getSystemService(NotificationManager::class.java)
                val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val pending = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val notification = Notification.Builder(context, CHANNEL).setSmallIcon(android.R.drawable.stat_sys_upload)
                    .setContentTitle(context.getString(R.string.transfer_channel))
                    .setContentText(context.getString(R.string.transfer_progress, progress))
                    .setProgress(100, progress, false).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(pending).build()
                manager.notify(51, notification)
                return
            }
            val intent = Intent(context, TransferService::class.java).putExtra("progress", progress)
            try {
                context.startForegroundService(intent)
                active = true
            } catch (error: IllegalStateException) {
                AppDiagnostics.error(context, "TransferService", "Could not start foreground service", error)
            }
        }
        fun stop(context: Context) {
            active = false
            context.stopService(Intent(context, TransferService::class.java))
        }
    }
}
