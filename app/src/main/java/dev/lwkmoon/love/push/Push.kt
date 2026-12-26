package dev.lwkmoon.love.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dev.lwkmoon.love.*
import dev.lwkmoon.love.R
import dev.lwkmoon.love.core.*
import dev.lwkmoon.love.data.Engine
import kotlinx.coroutines.runBlocking
import java.util.concurrent.TimeUnit

/** Wakes the app when something arrives. Without Firebase it still checks every 15 minutes. */
object Push {
    private val ready get() = BuildConfig.FCM_APP.isNotEmpty()

    fun start(app: LoveApp) {
        if (ready) FirebaseApp.initializeApp(app, FirebaseOptions.Builder()
            .setProjectId(BuildConfig.FCM_PROJECT).setApplicationId(BuildConfig.FCM_APP)
            .setApiKey(BuildConfig.FCM_KEY).setGcmSenderId(BuildConfig.FCM_SENDER).build())
        runCatching {
            WorkManager.getInstance(app).enqueueUniquePeriodicWork("check", ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<CheckWorker>(if (ready) 180 else 15, TimeUnit.MINUTES)
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED)).build())
        }
    }

    fun send(e: Engine) {
        if (ready && !e.isDemo) FirebaseMessaging.getInstance().token.addOnSuccessListener { e.room.token(it) }
    }

    suspend fun check() {
        val app = LoveApp.instance
        val e = app.engine.value ?: return
        if (app.open || e.isDemo) return
        e.syncOnce(15_000)
        if (!app.open) e.stop()
    }
}

class CheckWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result { Push.check(); return Result.success() }
}

class WakeService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) = runBlocking { Push.check() }
    override fun onNewToken(token: String) { (application as LoveApp).engine.value?.room?.token(token) }
}

object Notify {
    private const val LOVE = "love"; private const val HEART = "heartbeat2"; private const val QUIET = "quiet"
    val heartbeat = longArrayOf(0, 250, 130, 320, 500, 250, 130, 320)

    // A channel keeps its first vibration forever, so changing the pattern needs a new channel id
    fun channels(c: Context) = c.getSystemService(NotificationManager::class.java).apply { deleteNotificationChannel("heart"); deleteNotificationChannel("heartbeat") }.createNotificationChannels(listOf(
        NotificationChannel(HEART, "Heartbeats", NotificationManager.IMPORTANCE_HIGH).apply { vibrationPattern = heartbeat; enableVibration(true) },
        NotificationChannel(LOVE, "Drawings, letters and answers", NotificationManager.IMPORTANCE_DEFAULT),
        NotificationChannel(QUIET, "While you sleep", NotificationManager.IMPORTANCE_LOW),
    ))

    fun text(e: Event, who: String): String? = when (e) {
        Tap -> "$who is thinking of you"
        is Kiss -> null
        Drew -> "$who drew you something"
        is Photo -> "$who sent you a photo"
        is Mood -> Content.mood(e.mood).let { if (e.note.isBlank()) "$who feels ${it.lowercase()}" else "$who feels ${it.lowercase()}: ${e.note}" }
        is Night -> if (e.asleep) "$who said goodnight" else "$who is awake"
        is Answer -> "$who answered today's question"
        is FourStart -> "$who started a game"
        is FourDrop -> "Your turn, $who made a move"
        is Watch -> "$who wants to watch something with you"
        is Letter -> "A letter from $who: open when ${e.moment}"
        is Opened -> "$who opened your letter"
        is Meet -> if (e.day != null) "$who set the day you meet" else null
        is Since -> if (e.day != null) "$who set the day you got together" else null
        else -> null
    }

    fun show(c: Context, r: Record, s: LoveState) {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val text = text(r.e, s.partner?.name ?: "Your person") ?: return
        val channel = if (s.meAsleep) QUIET else if (r.e == Tap) HEART else LOVE
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        // One notification per kind, so ten heartbeats don't fill the screen.
        NotificationManagerCompat.from(c).notify(r.e::class.java.simpleName.hashCode(), NotificationCompat.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_moon).setColor(0xFFF2B469.toInt()).setContentTitle(text).setContentIntent(open)
            .setAutoCancel(true).setWhen(r.at).setShowWhen(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
    }

    fun clear(c: Context) = NotificationManagerCompat.from(c).cancelAll()
}
