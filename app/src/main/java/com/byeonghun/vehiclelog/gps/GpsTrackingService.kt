package com.byeonghun.vehiclelog.gps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.byeonghun.vehiclelog.MainActivity
import com.byeonghun.vehiclelog.R
import com.byeonghun.vehiclelog.util.Formats
import com.byeonghun.vehiclelog.widget.TripWidgetProvider

/**
 * GPS 주행 기록 Foreground Service.
 * - 내비게이션을 켜거나 화면이 꺼져도 GPS 위치를 계속 받아 주행거리를 누적합니다.
 * - 상단 진행 중 알림을 1초마다 "12.4 km (00:18)" 형태로 갱신합니다.
 * - 시작·거리 갱신(0.1km 단위)·종료·취소 시마다 홈 화면 위젯도 함께 갱신합니다.
 */
class GpsTrackingService : Service(), LocationListener {

    private lateinit var locationManager: LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var trackingActive = false
    private var lastWidgetTenths = -1

    private val ticker = object : Runnable {
        override fun run() {
            if (!trackingActive) return
            updateNotification()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startTracking()
            ACTION_STOP -> stopTracking()
            ACTION_CANCEL -> cancelTracking()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startTracking() {
        // 이미 기록 중이면 세션을 새로 만들지 않고 알림만 갱신합니다.
        if (trackingActive || GpsTracker.state.value.tracking) {
            trackingActive = true
            updateNotification()
            return
        }

        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted) {
            GpsTracker.setError("위치 권한이 없어 GPS 주행 기록을 시작할 수 없어요.")
            TripWidgetProvider.updateAllWidgets(this)
            stopSelf()
            return
        }

        GpsTracker.startSession()
        trackingActive = true
        lastWidgetTenths = -1

        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(0.0, 0L),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: Exception) {
            trackingActive = false
            GpsTracker.setError("주행 기록 알림을 시작하지 못했어요. (${e.message ?: "알 수 없는 오류"})")
            TripWidgetProvider.updateAllWidgets(this)
            stopSelf()
            return
        }

        try {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                1000L,
                0f,
                this,
                Looper.getMainLooper(),
            )
        } catch (e: SecurityException) {
            failStart("위치 권한이 없어 GPS 주행 기록을 시작할 수 없어요.")
            return
        } catch (e: Exception) {
            failStart("GPS를 시작하지 못했어요. (${e.message ?: "알 수 없는 오류"})")
            return
        }

        handler.removeCallbacks(ticker)
        handler.post(ticker)
        TripWidgetProvider.updateAllWidgets(this)
    }

    private fun failStart(message: String) {
        trackingActive = false
        handler.removeCallbacks(ticker)
        removeLocationUpdates()
        GpsTracker.setError(message)
        stopForegroundCompat()
        TripWidgetProvider.updateAllWidgets(this)
        stopSelf()
    }

    private fun stopTracking() {
        val wasTracking = trackingActive || GpsTracker.state.value.tracking
        trackingActive = false
        handler.removeCallbacks(ticker)
        if (wasTracking) {
            removeLocationUpdates()
            // 종료 결과(finishedTrip)가 GpsTracker.state 에 들어가고, 화면이 이를 받아 바텀시트를 엽니다.
            GpsTracker.finishSession(System.currentTimeMillis())
        }
        stopForegroundCompat()
        TripWidgetProvider.updateAllWidgets(this)
        stopSelf()
    }

    private fun cancelTracking() {
        trackingActive = false
        handler.removeCallbacks(ticker)
        removeLocationUpdates()
        GpsTracker.cancelSession()
        stopForegroundCompat()
        TripWidgetProvider.updateAllWidgets(this)
        stopSelf()
    }

    private fun removeLocationUpdates() {
        try {
            locationManager.removeUpdates(this)
        } catch (e: Exception) {
            // 권한이 이미 회수된 경우 등은 무시합니다.
        }
    }

    private fun stopForegroundCompat() {
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
            // 무시
        }
    }

    override fun onLocationChanged(location: Location) {
        if (!trackingActive) return
        val accepted = GpsTracker.onLocationFix(location)
        val state = GpsTracker.state.value

        // 위젯은 0.1km 단위로 거리가 바뀌거나 상태가 바뀔 때만 갱신해 부하를 줄입니다.
        val tenths = (state.distanceMeters / 100.0).toInt()
        if (accepted || tenths != lastWidgetTenths) {
            lastWidgetTenths = tenths
            updateNotification()
            TripWidgetProvider.updateAllWidgets(this)
        }
    }

    override fun onDestroy() {
        trackingActive = false
        handler.removeCallbacks(ticker)
        removeLocationUpdates()
        super.onDestroy()
    }

    private fun updateNotification() {
        val state = GpsTracker.state.value
        if (!state.tracking) return
        val elapsed = System.currentTimeMillis() - state.startTimeMillis
        val manager = NotificationManagerCompat.from(this)
        if (manager.areNotificationsEnabled()) {
            manager.notify(NOTIFICATION_ID, buildNotification(state.distanceMeters, elapsed))
        }
    }

    private fun buildNotification(distanceMeters: Double, elapsedMillis: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, GpsTrackingService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val distanceText = Formats.gpsKm(distanceMeters)
        val clockText = Formats.elapsedClock(elapsedMillis)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_gps)
            .setContentTitle("차량일지 주행 기록 중")
            .setContentText("$distanceText ($clockText)")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "주행 종료", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "GPS 주행 기록",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "주행 중 GPS 주행거리 기록 상태를 표시합니다."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.byeonghun.vehiclelog.action.GPS_START"
        const val ACTION_STOP = "com.byeonghun.vehiclelog.action.GPS_STOP"
        const val ACTION_CANCEL = "com.byeonghun.vehiclelog.action.GPS_CANCEL"
        const val NOTIFICATION_ID = 1101
        const val CHANNEL_ID = "gps_tracking"

        /** Foreground Service 로 GPS 주행 기록을 시작합니다. (앱이 화면에 보이는 상태에서 호출) */
        fun start(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        /** 주행을 종료하고 측정 결과를 기다립니다. (앱이 화면에 보이는 상태에서 호출) */
        fun stop(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }

        /** 측정값을 버리고 주행을 취소합니다. */
        fun cancel(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).setAction(ACTION_CANCEL)
            context.startService(intent)
        }
    }
}
