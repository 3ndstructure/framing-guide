package com.gudocoach.app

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
import android.location.LocationRequest
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.io.File

/** 가장 최근에 알게 된 위치. 폰으로 찍는 사진에 넣을 때 쓴다. */
object LastLocation {
    @Volatile var value: Location? = null

    /** 너무 오래된 위치는 쓰지 않는다. */
    fun fresh(maxAgeMs: Long = 3 * 60_000L): Location? = value?.takeIf { System.currentTimeMillis() - it.time <= maxAgeMs }
}

fun hasFineLocation(ctx: Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

fun bestProvider(lm: LocationManager): String? = when {
    lm.hasProvider(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
    lm.hasProvider(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
    else -> null
}

/** 기록 파일 하나에 대한 요약. */
class TrackInfo(val file: File, val start: Long, val end: Long, val count: Int)

object TrackStore {
    private fun dir(ctx: Context) = File(ctx.filesDir, "tracks").apply { mkdirs() }

    fun newFile(ctx: Context) = File(dir(ctx), "${System.currentTimeMillis()}.csv")

    fun list(ctx: Context): List<TrackInfo> = (dir(ctx).listFiles() ?: emptyArray())
        .filter { it.name.endsWith(".csv") }
        .mapNotNull { f ->
            val p = runCatching { parseTrack(f.readText()) }.getOrDefault(emptyList())
            if (p.isEmpty()) null else TrackInfo(f, p.first().time, p.last().time, p.size)
        }
        .sortedByDescending { it.start }

    /** 모든 기록의 점을 시간순으로 합친다. */
    fun allPoints(ctx: Context): List<TrackPoint> = (dir(ctx).listFiles() ?: emptyArray())
        .filter { it.name.endsWith(".csv") }
        .flatMap { runCatching { parseTrack(it.readText()) }.getOrDefault(emptyList()) }
        .sortedBy { it.time }
}

/**
 * 화면이 꺼져 있어도 위치를 기록하는 서비스. 기록 중에는 알림이 떠 있다.
 * 카메라와 연결하지 않고, 폰이 혼자 자기 위치를 일정 간격으로 적어 둔다.
 */
class TrackService : Service() {
    private var file: File? = null
    private var registered = false
    private val listener = LocationListener { loc -> onLocation(loc) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        val dense = intent?.getBooleanExtra(EXTRA_DENSE, false) ?: getSharedPreferences("gudo", MODE_PRIVATE).getBoolean("trackDense", false)
        try {
            startForeground(NOTIF_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: Exception) {
            // 위치 권한이 없으면 시작할 수 없다.
            stopSelf()
            return START_NOT_STICKY
        }
        if (!registered) begin(dense)
        return START_STICKY
    }

    private fun begin(dense: Boolean) {
        val lm = getSystemService(LocationManager::class.java)
        val provider = bestProvider(lm)
        if (provider == null || !hasFineLocation(this)) { stopSelf(); return }
        val request = LocationRequest.Builder(if (dense) 10_000L else 60_000L)
            .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
            .build()
        try {
            lm.requestLocationUpdates(provider, request, mainExecutor, listener)
        } catch (e: SecurityException) {
            stopSelf(); return
        }
        registered = true
        file = TrackStore.newFile(this)
        points = 0
        running = true
    }

    private fun onLocation(loc: Location) {
        LastLocation.value = loc
        // 너무 부정확한 점(실내 등)은 사진 위치를 흐리므로 적지 않는다.
        if (loc.hasAccuracy() && loc.accuracy > 100f) return
        val p = TrackPoint(loc.time, loc.latitude, loc.longitude, if (loc.hasAltitude()) loc.altitude else null, if (loc.hasAccuracy()) loc.accuracy else null)
        runCatching { file?.appendText(p.toCsv() + "\n") }
        points += 1
        lastTime = loc.time
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notification())
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "위치 기록", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, TrackService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("위치를 기록하고 있어요")
            .setContentText("지금까지 ${points}곳")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "기록 끝내기", stop).build())
            .build()
    }

    override fun onDestroy() {
        if (registered) getSystemService(LocationManager::class.java).removeUpdates(listener)
        registered = false
        running = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "track"
        private const val NOTIF_ID = 7
        private const val ACTION_STOP = "com.gudocoach.app.STOP_TRACK"
        private const val EXTRA_DENSE = "dense"

        var running by mutableStateOf(false)
            private set
        var points by mutableIntStateOf(0)
            private set
        var lastTime by mutableStateOf(0L)
            private set

        fun start(ctx: Context, dense: Boolean) {
            ctx.startForegroundService(Intent(ctx, TrackService::class.java).putExtra(EXTRA_DENSE, dense))
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, TrackService::class.java))
        }
    }
}
