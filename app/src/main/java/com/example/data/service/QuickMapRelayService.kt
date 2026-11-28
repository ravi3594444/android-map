package com.example.data.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.R

/**
 * Lightweight Android 14/15+ compliant Foreground Service declaring
 * `foregroundServiceType="location|connectedDevice"` so Quick Map's
 * offline BLE crowd-relay broadcaster & filtered scanner remain active
 * smoothly with screen-off without throwing SecurityException.
 */
class QuickMapRelayService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel()
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Quick Map Offline Relay Active")
            .setContentText("Broadcasting encrypted BLE beacon & listening for nearby devices")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        try {
            val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to promote QuickMapRelayService to foreground: ${e.message}")
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Quick Map Offline BLE Relay",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps offline Bluetooth beacon relay running when enabled."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val TAG = "QuickMapRelayService"
        private const val CHANNEL_ID = "quickmap_ble_relay"
        private const val NOTIFICATION_ID = 4107
        private const val ACTION_START = "com.example.action.START_RELAY"
        private const val ACTION_STOP = "com.example.action.STOP_RELAY"

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, QuickMapRelayService::class.java).setAction(ACTION_START)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }.onFailure {
                Log.w(TAG, "Failed to start QuickMapRelayService: ${it.message}")
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, QuickMapRelayService::class.java).setAction(ACTION_STOP)
                context.startService(intent)
            }
        }
    }
}
