package hu.kretaplus.app

import android.app.Application
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class KretaPlusApp : Application() {
    val model: AppModel by lazy { AppModel(this) }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        Scheduler.createChannel(this)
        scheduleBackgroundSync(this)
    }

    companion object {
        fun model(ctx: Context): AppModel = (ctx.applicationContext as KretaPlusApp).model

        fun scheduleBackgroundSync(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("kretaplus-sync", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

/** Best-effort background refresh: sync, notify about changes, morning brief. */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val model = KretaPlusApp.model(applicationContext)
        withContext(Dispatchers.Main) { model.backgroundRefresh() }
        return Result.success()
    }
}
