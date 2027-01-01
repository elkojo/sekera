package io.github.elkojo.sekera

import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Syncs all groups. Android runs it when there is a network. */
class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SekeraApp
        val synced = app.syncer.sync()
        if (synced) app.settings.lastCheck = System.currentTimeMillis()
        return if (synced || runAttemptCount >= 5) Result.success() else Result.retry()
    }
}

/** Saves all groups to a file. Runs only if the user turned it on. */
class BackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = if ((applicationContext as SekeraApp).autoBackup.run() || runAttemptCount >= 5) Result.success() else Result.retry()
}

/** Looks for a new version of the app. Runs only if the user turned it on. */
class UpdateWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SekeraApp
        val version = try {
            app.updates.check()
        } catch (_: IOException) {
            return if (runAttemptCount >= 5) Result.success() else Result.retry()
        }
        if (version != null && version != app.settings.announcedVersion) {
            Notifications.showUpdate(app, version)
            app.settings.announcedVersion = version
        }
        return Result.success()
    }
}

/** The network that Android uses right now, or null if there is none. */
fun networks(context: Context): Flow<Any?> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            trySend(network)
        }

        override fun onLost(network: Network) {
            trySend(null)
        }
    }
    send(manager.activeNetwork)
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}

object Background {
    private const val CHECK = "check"
    private const val SEND = "send"
    private const val UPDATE = "update"
    private const val BACKUP = "backup"
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Checks for changes every [minutes]. 0 turns it off. Android does not repeat work more often than every 15 minutes. */
    fun schedule(context: Context, minutes: Int) {
        val manager = WorkManager.getInstance(context)
        if (minutes == 0) {
            manager.cancelUniqueWork(CHECK)
            return
        }
        val request = PeriodicWorkRequestBuilder<SyncWorker>(minutes.toLong(), TimeUnit.MINUTES).setConstraints(online).build()
        manager.enqueueUniquePeriodicWork(CHECK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** A backup every week. The first one is made while the user turns it on. */
    fun scheduleBackup(context: Context, on: Boolean) {
        val manager = WorkManager.getInstance(context)
        if (!on) {
            manager.cancelUniqueWork(BACKUP)
            return
        }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(7, TimeUnit.DAYS).setInitialDelay(7, TimeUnit.DAYS).build()
        manager.enqueueUniquePeriodicWork(BACKUP, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** Looks for a new version of the app every [days]. 0 turns it off. */
    fun scheduleUpdates(context: Context, days: Int) {
        val manager = WorkManager.getInstance(context)
        if (days == 0) {
            manager.cancelUniqueWork(UPDATE)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(days.toLong(), TimeUnit.DAYS).setConstraints(online).build()
        manager.enqueueUniquePeriodicWork(UPDATE, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /**
     * Sends local changes as soon as there is a network, even if the app is closed by then. It may replace
     * an unfinished sync, because every sync sends everything that is still missing.
     */
    fun send(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(SEND, ExistingWorkPolicy.REPLACE, request)
    }

    fun setInstant(context: Context, on: Boolean) {
        val service = Intent(context, InstantService::class.java)
        if (!on) {
            context.stopService(service)
            return
        }
        try {
            context.startForegroundService(service)
        } catch (_: IllegalStateException) {
            // Android does not allow it from the background right now. The periodic check still works.
        }
    }

    fun ignoresBatteryLimits(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
}

/** Keeps connections to the relays open. Runs only if the user turned on instant notifications. */
class InstantService : Service() {
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifications.SERVICE_ID, Notifications.ofService(this), type)
        val app = application as SekeraApp
        if (job == null) job = CoroutineScope(Dispatchers.Main).launch { app.syncer.live.collect {} }
        return START_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        super.onDestroy()
    }
}

/** Starting the process is enough: the app then starts the service if the user wants it. */
class BootReceiver : BroadcastReceiver() {
    @SuppressLint("UnsafeProtectedBroadcastReceiver")
    override fun onReceive(context: Context, intent: Intent) = Unit
}
