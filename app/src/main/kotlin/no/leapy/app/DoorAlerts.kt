package no.leapy.app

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
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.leapy.core.CarStatus
import no.leapy.core.DoorWatch
import no.leapy.core.LeapmotorClient
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Warns with a phone notification when a door (or the tailgate) has been open for 15 minutes.
 *
 * There is no Leapy server, so the phone checks the car's status in the Leapmotor cloud itself:
 * every 15 minutes in the background (Android's shortest interval), plus an extra check timed for
 * exactly 15 minutes after a door was first seen open. Android may delay background work a little
 * when the phone is idle.
 */
object DoorAlerts {
    private const val PREFS = "leapy_doors"
    private const val CHANNEL = "doors"
    private const val PERIODIC = "door-watch"
    private const val FOLLOW_UP = "door-watch-followup"
    private const val NOTIFICATION_ID = 15

    private var scheduled = false

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(ctx: Context): Boolean = prefs(ctx).getBoolean("enabled", true)

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("enabled", on).apply()
        if (on) schedule(ctx, force = true) else stop(ctx)
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** True the first time it is called, so the app asks for notification permission only once by itself. */
    fun firstPermissionAsk(ctx: Context): Boolean {
        val p = prefs(ctx)
        if (p.getBoolean("asked", false)) return false
        p.edit().putBoolean("asked", true).apply()
        return true
    }

    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedule(ctx: Context, force: Boolean = false) {
        if (!enabled(ctx) || (scheduled && !force)) return
        scheduled = true
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DoorWatchWorker>(15, TimeUnit.MINUTES).setConstraints(network).build(),
        )
    }

    /** Stops all checks and forgets open doors (when turned off or logged out). */
    fun stop(ctx: Context) {
        scheduled = false
        WorkManager.getInstance(ctx).apply { cancelUniqueWork(PERIODIC); cancelUniqueWork(FOLLOW_UP) }
        prefs(ctx).edit().remove("since").remove("warned").remove("followUpAt").apply()
        NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID)
    }

    /** Feeds a fresh status, from the app or the background check. */
    @Synchronized
    fun observe(ctx: Context, status: CarStatus, now: Long = System.currentTimeMillis()) {
        if (!enabled(ctx)) return
        schedule(ctx)
        val p = prefs(ctx)
        val watch = DoorWatch(
            openSince = p.getString("since", "")!!.split(';').mapNotNull { e ->
                val i = e.lastIndexOf('='); if (i <= 0) null else e.substring(0, i) to (e.substring(i + 1).toLongOrNull() ?: return@mapNotNull null)
            }.toMap().toMutableMap(),
            warned = p.getString("warned", "")!!.split(';').filter { it.isNotBlank() }.toMutableSet(),
        )
        val r = watch.update(now, status.doorsOpen, status.driving)
        p.edit()
            .putString("since", watch.openSince.entries.joinToString(";") { "${it.key}=${it.value}" })
            .putString("warned", watch.warned.joinToString(";"))
            .apply()

        if (r.warnNow.isNotEmpty()) notify(ctx, r.warnNow)
        else if (status.doorsOpen.isEmpty()) NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID)

        r.recheckInMillis?.let { delay ->
            val at = now + delay
            val planned = p.getLong("followUpAt", 0)
            if (planned < now || abs(planned - at) > 60_000) {
                p.edit().putLong("followUpAt", at).apply()
                WorkManager.getInstance(ctx).enqueueUniqueWork(
                    FOLLOW_UP, ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<DoorWatchWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).setConstraints(network).build(),
                )
            }
        }
    }

    private fun notify(ctx: Context, doors: List<String>) {
        if (!canNotify(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Åpne dører", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Varsel når en dør har stått åpen i 15 minutter" })
        }
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val what = DoorWatch.describe(doors)
        val title = if (doors.size == 1) "$what står åpen" else "$what står åpne"
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify_door)
            .setContentTitle(title)
            .setContentText("Har stått åpen i over 15 minutter.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n)
        } catch (_: SecurityException) {
            // Permission was taken away between the check and now.
        }
    }
}

/** Background check: fetches the car's status from the Leapmotor cloud and feeds [DoorAlerts]. */
class DoorWatchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val store = SecureStore(ctx)
        val c = store.credentials
        if (c == null || !DoorAlerts.enabled(ctx)) {
            DoorAlerts.stop(ctx)
            return@withContext Result.success()
        }
        try {
            val client = LeapmotorClient(c.email, c.password, c.pin, store.session, onSessionChanged = { store.session = it })
            val vehicles = client.vehicles(forceRefresh = true)
            val v = vehicles.firstOrNull { it.vin == store.selectedVin } ?: vehicles.firstOrNull() ?: return@withContext Result.success()
            val raw = client.rawStatus(v)
            store.lastStatusJson = raw.toString()
            DoorAlerts.observe(ctx, CarStatus.parse(raw))
        } catch (_: Exception) {
            // No network or Leapmotor is down: try again at the next check rather than draining the battery.
        }
        Result.success()
    }
}
