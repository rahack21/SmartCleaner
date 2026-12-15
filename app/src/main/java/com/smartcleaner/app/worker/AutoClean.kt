package com.smartcleaner.app.worker

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.smartcleaner.app.MainActivity
import com.smartcleaner.app.R
import com.smartcleaner.app.data.FileDeleter
import com.smartcleaner.app.data.FileScanner
import com.smartcleaner.app.data.PermissionUtil
import com.smartcleaner.app.data.Prefs
import com.smartcleaner.app.data.formatSize
import java.util.concurrent.TimeUnit

/**
 * Runs in the background on a schedule. Finds junk and either
 *  - deletes only the "auto-safe" junk (if the user turned auto delete on), or
 *  - sends a notification so the user can review it.
 */
class AutoCleanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!PermissionUtil.hasStorageAccess(ctx)) return Result.success()
        val prefs = Prefs(ctx)

        val result = FileScanner(ctx).scan(
            findDuplicates = false,
            largeFileThreshold = Long.MAX_VALUE,
        ) { }

        val safe = result.junk.filter { it.category?.autoSafe == true }
        val safeSize = safe.sumOf { it.size }

        if (prefs.autoDelete) {
            val outcome = FileDeleter(ctx).delete(safe)
            prefs.addFreed(outcome.bytes)
            if (outcome.bytes > 0) {
                Notifier.show(ctx, "Auto clean done", "Freed ${formatSize(outcome.bytes)} of junk automatically")
            }
        } else if (result.junkSize >= MIN_NOTIFY_BYTES) {
            Notifier.show(
                ctx,
                "${formatSize(result.junkSize)} junk found",
                "Tap to review and clean (${formatSize(safeSize)} is safe to remove)"
            )
        }
        return Result.success()
    }

    private companion object {
        const val MIN_NOTIFY_BYTES = 20L * 1024 * 1024
    }
}

object AutoCleanScheduler {
    private const val WORK_NAME = "auto_clean"

    fun apply(context: Context, prefs: Prefs) {
        val wm = WorkManager.getInstance(context)
        if (!prefs.autoCleanEnabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<AutoCleanWorker>(
            prefs.autoCleanDays.toLong(), TimeUnit.DAYS
        )
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
            )
            .setInitialDelay(2, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

object Notifier {
    private const val CHANNEL_ID = "auto_clean"
    private const val NOTIFICATION_ID = 1001

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID, "Auto clean", NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Junk found or cleaned in the background" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, title: String, text: String) {
        if (!PermissionUtil.hasNotificationPermission(context)) return
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }
}
