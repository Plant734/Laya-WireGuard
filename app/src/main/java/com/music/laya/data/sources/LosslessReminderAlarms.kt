package com.music.laya.data.sources

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.music.laya.MainActivity
import com.music.laya.R
import com.music.laya.data.sources.lossless.LosslessProvider
import com.music.laya.data.sources.lossless.LosslessReminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.work.*
import com.music.laya.proxy.AppWireGuard
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

object LosslessReminderAlarms {
    private const val CHANNEL_ID = "lossless_sessions"
    internal const val EXTRA_PROVIDER = "lossless_provider"
    internal const val EXTRA_MINUTES = "lossless_minutes"

    /** Call once at startup, after the sources are loaded. */
    fun install(context: Context, scope: CoroutineScope) {
        val app = context.applicationContext
        val manager = WorkManager.getInstance(app)
        val providers = LosslessProvider.all
        scope.launch {
            combine(providers.map { it.session.verified }) { it.any { held -> held } }
                .distinctUntilChanged().collect { held ->
                    if (held) {
                        val task = PeriodicWorkRequestBuilder<LosslessRenewWorker>(15, TimeUnit.MINUTES)
                            .setConstraints(network()).build()
                        manager.enqueueUniquePeriodicWork("lossless-periodic", ExistingPeriodicWorkPolicy.KEEP, task)
                    } else manager.cancelUniqueWork("lossless-periodic")
                }
        }
        scope.launch {
            combine(providers.map { it.session.expired }) { flags ->
                providers.filterIndexed { i, _ -> flags[i] }
            }.collect { pending -> notifyPending(app, pending) }
        }
        providers.forEach { provider ->
            NotificationManagerCompat.from(app).cancel(provider.id.hashCode())
            scope.launch {
                while (true) {
                    if (!AppWireGuard.isBlocked) provider.session.renewOrCheck()
                    delay(LosslessSource.CHECK_EVERY_MS)
                }
            }
        }
        LosslessReminders.watch(
            scope,
            cancel = { provider -> LosslessReminders.LEADS_MINUTES.forEach { alarms(app).cancel(alarm(app, provider, it)) } },
            // Inexact: a reminder minutes late still lands inside the session's last hour, and needs no exact-alarm permission.
            schedule = { provider, minutes, at -> alarms(app).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm(app, provider, minutes)) },
        )
    }

    private fun alarms(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun alarm(context: Context, provider: LosslessProvider, minutes: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode(provider, minutes),
        Intent(context, LosslessReminderReceiver::class.java)
            .putExtra(EXTRA_PROVIDER, provider.id)
            .putExtra(EXTRA_MINUTES, minutes),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun requestCode(provider: LosslessProvider, minutes: Int) = provider.id.hashCode() * 100 + minutes

    private const val NOTICE = 27629

    internal fun network() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private fun notifyPending(context: Context, pending: List<LosslessProvider>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (pending.isEmpty()) {
            manager.cancel(NOTICE)
            return
        }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.lossless_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, NOTICE, Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_PROVIDER, "pending"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(context.getString(R.string.session_action_needed))
            .setContentText(pending.joinToString { it.label })
            .setOnlyAlertOnce(true)
            .addAction(R.drawable.ic_notification_logo, context.getString(R.string.session_verify), open)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(NOTICE, notification) }
    }
}

class LosslessReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(LosslessReminderAlarms.EXTRA_PROVIDER) ?: return
        if (LosslessReminders.provider(id) == null) return
        val request = OneTimeWorkRequestBuilder<LosslessRenewWorker>()
            .setConstraints(LosslessReminderAlarms.network())
            .setInputData(workDataOf("provider" to id))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("lossless-$id", ExistingWorkPolicy.KEEP, request)
    }
}

class LosslessRenewWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("provider")
        var retry = AppWireGuard.isBlocked
        if (!retry) for (provider in LosslessProvider.all) {
            if (id != null && id != provider.id) continue
            val session = provider.session
            if (!session.verified.value) continue
            session.renewOrCheck()
            val end = session.expiresAtMs.value
            if (session.verified.value && end != null && end <= System.currentTimeMillis() + 3600000L) retry = true
        }
        return if (retry && id != null && runAttemptCount < 2) Result.retry() else Result.success()
    }
}

object LosslessRenewLink {
    val requested = MutableStateFlow(false)

    fun consume(intent: Intent?) {
        val key = LosslessReminderAlarms.EXTRA_PROVIDER
        if (intent?.getStringExtra(key) != "pending") return
        intent.removeExtra(key)
        requested.value = true
    }
}
