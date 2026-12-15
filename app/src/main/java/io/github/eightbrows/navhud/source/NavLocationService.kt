package io.github.eightbrows.navhud.source

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.eightbrows.navhud.MainActivity
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.model.Fix
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** サービスが受け取った GPS の Fix を、画面側（ViewModel）へ渡す。 */
object LiveLocationBus {
    private val _fixes = MutableSharedFlow<Fix>(extraBufferCapacity = 16)
    val fixes: SharedFlow<Fix> = _fixes.asSharedFlow()

    private val _gpsEnabled = MutableStateFlow(true)

    /** 端末の位置情報（GPS）がオンか。 */
    val gpsEnabled: StateFlow<Boolean> = _gpsEnabled.asStateFlow()

    internal fun emit(fix: Fix) {
        _fixes.tryEmit(fix)
    }

    internal fun setGpsEnabled(enabled: Boolean) {
        _gpsEnabled.value = enabled
    }
}

/**
 * 位置の取得をするフォアグラウンドサービス（§6.8）。通知は固定の「NavHUD 動作中」のみ。
 * 画面が前面にあるときに始める（MainActivity の onStart。裏からは始めない）。画面が裏に回ったら、設定の「裏に回ったあとも位置を取る時間」
 * だけ続けてから止める（20261216-D03。NavViewModel と core の BackgroundGps）。最近のアプリの一覧から消したときは、すぐ止める（onTaskRemoved）。
 * 裏で続けるのは、前にあるときに始めたフォアグラウンドサービス（位置の種類）なので、バックグラウンドの位置の権限は要らない
 */
class NavLocationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var gpsJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
        } catch (e: Exception) {
            // 権限がないなどでフォアグラウンドにできない
            stopSelf()
            return START_NOT_STICKY
        }
        if (gpsJob == null) {
            gpsJob = scope.launch {
                LiveGpsSource(this@NavLocationService, LiveLocationBus::setGpsEnabled).fixes
                    // 海抜高度（AltitudeConverter。API 34 以上。ファイルを読むので IO のスレッドで。20261025-D07）
                    .map { MslAltitude.withMsl(this@NavLocationService, it) }
                    .flowOn(Dispatchers.IO)
                    .catch { stopSelf() }
                    .collect(LiveLocationBus::emit)
            }
        }
        // 画面が裏に回ったら（設定の時間のあと）止めるので、勝手に再起動しない
        return START_NOT_STICKY
    }

    /** 最近のアプリの一覧からアプリを消した: 裏で位置を取る時間を待たずに止める */
    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(): Notification {
        // 文字は選んだ言語で（§6.11）。言語を変えたあとは、画面が onStart でもう一度 start() を呼ぶので、ここで作り直される
        val text = AppLanguage.localized(this)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, text.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            },
        )
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_navhud)
            .setContentTitle(text.getString(R.string.notif_running))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "running"
        private const val NOTIFICATION_ID = 1

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, NavLocationService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NavLocationService::class.java))
        }
    }
}
