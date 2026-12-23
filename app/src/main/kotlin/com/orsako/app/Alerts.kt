package com.orsako.app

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
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Checks the kept reasons twice a day on the phone itself. No server learns which reasons someone has. */
class CheckWorker(private val app: Context, params: WorkerParameters) : CoroutineWorker(app, params) {
    override suspend fun doWork(): Result {
        val shelf = Shelf(app)
        val orsako = Orsako(app)
        var failed = false
        for (k in shelf.read()) {
            val source = try {
                orsako.numbers(k.asset, listOf(k.key))[k.key] ?: continue
            } catch (e: Trouble) {
                failed = true
                continue
            }
            val v = judge(k.reason, source.periods, today())
            if (v.status == k.seen || v.status == Status.UNKNOWN) continue
            if (k.seen != null) notify(app, k, v)
            // Read again: the person may have changed the list while the numbers were loading.
            shelf.write(shelf.read().map { if (it.reason.id == k.reason.id) it.copy(seen = v.status) else it })
        }
        return if (failed && runAttemptCount < 3) Result.retry() else Result.success()
    }
}

object Alerts {
    const val CHANNEL = "reasons"
    private const val WORK = "check-reasons"

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun isOn(context: Context) = context.getSharedPreferences("orsako", Context.MODE_PRIVATE).getBoolean("alerts", false) && allowed(context)

    fun turn(context: Context, on: Boolean) {
        context.getSharedPreferences("orsako", Context.MODE_PRIVATE).edit().putBoolean("alerts", on).apply()
        val work = WorkManager.getInstance(context)
        if (!on) {
            work.cancelUniqueWork(WORK)
            return
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Your reasons", NotificationManager.IMPORTANCE_DEFAULT))
        val request = PeriodicWorkRequestBuilder<CheckWorker>(12, TimeUnit.HOURS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        work.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

private fun notify(context: Context, k: Kept, v: Verdict) {
    if (!Alerts.isOn(context)) return
    val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val note = NotificationCompat.Builder(context, Alerts.CHANNEL)
        .setSmallIcon(R.drawable.alert).setColor(0xFF17123F.toInt())
        .setContentTitle("${k.asset.ticker}: your reason is ${v.status.label.lowercase()}")
        .setContentText(v.why).setStyle(NotificationCompat.BigTextStyle().bigText(v.why))
        .setContentIntent(open).setAutoCancel(true).build()
    try {
        NotificationManagerCompat.from(context).notify(k.reason.id.hashCode(), note)
    } catch (e: SecurityException) {
        // The permission was taken back a moment ago.
    }
}
