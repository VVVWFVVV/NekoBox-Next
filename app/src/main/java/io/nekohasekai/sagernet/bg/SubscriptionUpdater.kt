package io.nekohasekai.sagernet.bg

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy.UPDATE
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkerParameters
import androidx.work.multiprocess.RemoteWorkManager
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.group.GroupUpdater
import io.nekohasekai.sagernet.database.UpdateOutcome
import io.nekohasekai.sagernet.group.SubscriptionHistory
import io.nekohasekai.sagernet.ktx.app
import java.util.concurrent.TimeUnit

object SubscriptionUpdater {

    private const val WORK_NAME = "SubscriptionUpdater"

    suspend fun reconfigureUpdater() {
        val subscriptions = SagerDatabase.groupDao.subscriptions()
            .mapNotNull { it.subscription }.filter { it.autoUpdate }
        if (subscriptions.isEmpty()) {
            RemoteWorkManager.getInstance(app).cancelUniqueWork(WORK_NAME)
            return
        }

        val now = System.currentTimeMillis() / 1000L
        val minDelay = subscriptions.minOf { updateIntervalMinutes(it.autoUpdateDelay) }
        val minInitDelay = subscriptions.minOf {
            secondsUntilUpdate(now, it.lastUpdated, it.autoUpdateDelay)
        }

        // main process
        RemoteWorkManager.getInstance(app).enqueueUniquePeriodicWork(
            WORK_NAME,
            UPDATE,
            PeriodicWorkRequest.Builder(UpdateTask::class.java, minDelay, TimeUnit.MINUTES)
                .apply {
                    if (minInitDelay > 0) setInitialDelay(minInitDelay, TimeUnit.SECONDS)
                }
                .build()
        )
    }

    class UpdateTask(
        appContext: Context, params: WorkerParameters
    ) : CoroutineWorker(appContext, params) {

        val nm = NotificationManagerCompat.from(applicationContext)

        val notification = NotificationCompat.Builder(applicationContext, "service-subscription")
            .setWhen(0)
            .setTicker(applicationContext.getString(R.string.forward_success))
            .setContentTitle(applicationContext.getString(R.string.subscription_update))
            .setSmallIcon(R.drawable.ic_service_active)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)

        override suspend fun doWork(): Result {
            val subscriptions =
                SagerDatabase.groupDao.subscriptions().filter { it.subscription?.autoUpdate == true }

            try {
                for (profile in subscriptions) {
                    val subscription = profile.subscription!!

                    if (secondsUntilUpdate(
                            System.currentTimeMillis() / 1000L, subscription.lastUpdated, subscription.autoUpdateDelay
                        ) > 0
                    ) {
                        continue
                    }

                    if (subscription.updateWhenConnectedOnly && !DataStore.serviceState.connected) {
                        SubscriptionHistory.recordSkipOrFailure(profile, UpdateOutcome.OFFLINE)
                        continue
                    }
                    // A group name may itself be a URL. Keep notifications generic.
                    if (nm.areNotificationsEnabled()) {
                        try {
                            nm.notify(2, notification.build())
                        } catch (_: SecurityException) {
                            // Notification access may have been revoked between the two calls.
                        }
                    }

                    GroupUpdater.executeUpdate(profile, false)
                }
            } finally {
                nm.cancel(2)
            }

            return Result.success()
        }
    }

}
