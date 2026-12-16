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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.eightbrows.navhud.MainActivity
import io.github.eightbrows.navhud.R
import io.github.eightbrows.navhud.core.model.Fix
import io.github.eightbrows.navhud.core.sensor.GpsNotice
import io.github.eightbrows.navhud.core.sensor.GpsNoticeState
import io.github.eightbrows.navhud.core.sensor.GpsNoticePart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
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

    private val _notice = MutableStateFlow(GpsNoticeState())

    /** 通知に出す状態（20261216-D04。画面（NavViewModel）が決め、サービスが通知の文にする） */
    val notice: StateFlow<GpsNoticeState> = _notice.asStateFlow()

    fun setNotice(state: GpsNoticeState) {
        _notice.value = state
    }

    /**
     * アプリを閉じる知らせを受ける所（20261216-D04。画面（NavViewModel）が付ける）: 最近のアプリの一覧から消した・通知の「終了」。
     * サービスの画面のスレッドから、その場で呼ぶ（記録を止めて保存するのを、プロセスが終わる前に済ませる）
     */
    @Volatile
    var closeListener: ((CloseCause) -> Unit)? = null

    internal fun requestClose(cause: CloseCause) {
        closeListener?.invoke(cause)
    }
}

/** アプリを閉じる知らせの元（20261216-D04） */
enum class CloseCause {
    /** 最近のアプリの一覧から消した */
    TASK_REMOVED,

    /** 通知の「終了」 */
    EXIT,
}

/**
 * 位置の取得をするフォアグラウンドサービス（§6.8）。通知は位置を取っている間ずっと出す（20261216-D04）。20261216-D05 から 2 行:
 * 1 行目はいつも「位置取得中」、2 行目は記録の状態と、裏で時間を決めて取っているときの残りの時間（決まりは core の GpsNotice.line、
 * 状態は LiveLocationBus.notice）。通知の「終了」で、「戻る」2 回と同じようにアプリを閉じる
 * （記録を止めて保存し、位置のサービスと GPS を止め、画面を閉じる。NavViewModel）。通知を押すとアプリに戻る。
 * 画面が前面にあるときに始める（MainActivity の onStart。裏からは始めない）。画面が裏に回ったら、設定の「裏に回ったあとも位置を取る時間」
 * だけ続けてから止める（20261216-D03。NavViewModel と core の BackgroundGps）。最近のアプリの一覧から消したときは、すぐ止める（onTaskRemoved）。
 * 裏で続けるのは、前にあるときに始めたフォアグラウンドサービス（位置の種類）なので、バックグラウンドの位置の権限は要らない
 */
class NavLocationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var gpsJob: Job? = null
    private var noticeJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 通知の「終了」: 画面に知らせて（記録を止めて保存し、サービスを止め、画面を閉じる）、念のためここでも止める
        if (intent?.action == ACTION_EXIT) {
            LiveLocationBus.requestClose(CloseCause.EXIT)
            stopSelf()
            return START_NOT_STICKY
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(LiveLocationBus.notice.value), type)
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
        // 通知の文を状態に合わせて直す（残りの時間は 15 秒の刻みが変わるときだけ）
        if (noticeJob == null) {
            noticeJob = scope.launch {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                LiveLocationBus.notice.collectLatest { st ->
                    while (true) {
                        nm.notify(NOTIFICATION_ID, notification(st))
                        delay(GpsNotice.nextChangeInMs(st, SystemClock.elapsedRealtime()) ?: break)
                    }
                }
            }
        }
        // 画面が裏に回ったら（設定の時間のあと）止めるので、勝手に再起動しない
        return START_NOT_STICKY
    }

    /** 最近のアプリの一覧からアプリを消した: 裏で位置を取る時間を待たずに止める（記録中なら、画面が止めて保存する） */
    override fun onTaskRemoved(rootIntent: Intent?) {
        LiveLocationBus.requestClose(CloseCause.TASK_REMOVED)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(st: GpsNoticeState): Notification {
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
        val exit = PendingIntent.getService(
            this, 1,
            Intent(this, NavLocationService::class.java).setAction(ACTION_EXIT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // 1 行目はいつも「位置取得中」、2 行目は記録の状態と残りの時間（20261216-D05。決まりは core の GpsNotice.line）
        val line = GpsNotice.line(st, SystemClock.elapsedRealtime()).joinToString(text.getString(R.string.notif_separator)) { part ->
            when (part) {
                GpsNoticePart.NoRecord -> text.getString(R.string.notif_no_record)
                GpsNoticePart.Recording -> text.getString(R.string.notif_recording)
                GpsNoticePart.Paused -> text.getString(R.string.notif_record_paused)
                GpsNoticePart.UntilExit -> text.getString(R.string.notif_until_exit)
                is GpsNoticePart.Left -> text.getString(R.string.notif_left, GpsNotice.minSec(part.leftSec))
            }
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_navhud)
            .setContentTitle(text.getString(R.string.notif_running))
            .setContentText(line)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .addAction(0, text.getString(R.string.notif_exit), exit)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "running"
        private const val NOTIFICATION_ID = 1

        /** 通知の「終了」（20261216-D04） */
        private const val ACTION_EXIT = "io.github.eightbrows.navhud.action.EXIT"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, NavLocationService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NavLocationService::class.java))
        }
    }
}
