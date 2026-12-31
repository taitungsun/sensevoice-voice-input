package app.dsh.asr

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

/**
 * Keeps the offline model loaded between sentences, and frees it after [IDLE_MS] without use.
 *
 * Loading SenseVoice takes ~9 s on the F21 (MT6761), and TT9 unbinds the
 * RecognitionService after every utterance, so without this every sentence
 * paid the full load. This foreground service keeps the process alive and the
 * recognizer in EngineHolder warm. The model takes about 300 MB, so it is not loaded
 * at boot and does not stay: the next use loads it again while the user speaks.
 */
class KeeperService : Service() {

    private val main = Handler(Looper.getMainLooper())
    private val idle = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, notification())
        warm(applicationContext)
        main.removeCallbacks(idle)
        main.postDelayed(idle, IDLE_MS)
        return START_NOT_STICKY   // not again on its own after the system ended it
    }

    override fun onDestroy() {
        main.removeCallbacks(idle)
        Thread({
            EngineHolder.clear()
            Memory.giveBack()
            Log.i(TAG, "model freed")
        }, "asr-free").start()
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "語音模型已載入", NotificationManager.IMPORTANCE_MIN).apply {
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                },
            )
        }
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("離線語音輸入已就緒")
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "KeeperService"
        private const val CHANNEL = "dsh_asr_keeper"
        private const val NOTIF_ID = 1003
        private const val IDLE_MS = 10 * 60_000L

        @Volatile private var warming = false

        fun start(ctx: Context) {
            runCatching { ctx.startForegroundService(Intent(ctx, KeeperService::class.java)) }
                .onFailure { Log.w(TAG, "start failed: ${it.message}") }
        }

        /** Loads the recognizer the RecognitionService will ask for (same model + "zh" key). */
        fun warm(ctx: Context) {
            if (warming) return
            warming = true
            Thread({
                try {
                    val model = ModelPicker.pick(Prefs(ctx), ModelStore(ctx))
                    if (model != null) {
                        EngineHolder.offline(ctx, model, "zh")
                        TwConverter.convert(ctx, "預熱")
                        Log.i(TAG, "model warm: ${model.id}")
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "warm failed", t)
                } finally {
                    warming = false
                }
            }, "asr-warm").start()
        }
    }
}
