package com.smartcleaner.app.data

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.util.Locale

/** Deletes files safely and tells the gallery about it. */
class FileDeleter(private val context: Context) {

    data class Outcome(val deletedPaths: Set<String>, val bytes: Long, val failed: Int)

    fun delete(items: List<FileItem>): Outcome {
        val deleted = HashSet<String>()
        var bytes = 0L
        var failed = 0
        for (item in items) {
            val f = item.file
            if (!f.exists()) {
                deleted += item.path
                continue
            }
            val ok = if (f.isDirectory) {
                // only ever remove folders that are still empty
                f.listFiles()?.isEmpty() == true && f.delete()
            } else f.delete()
            if (ok) {
                deleted += item.path
                bytes += item.size
            } else failed++
        }
        if (deleted.isNotEmpty()) {
            runCatching { MediaScannerConnection.scanFile(context, deleted.toTypedArray(), null, null) }
        }
        return Outcome(deleted, bytes, failed)
    }
}

class SystemInfo(private val context: Context) {

    fun storage(): StorageStats {
        val st = StatFs(Environment.getDataDirectory().path)
        return StorageStats(st.totalBytes, st.availableBytes)
    }

    fun ram(): RamStats {
        val am = context.getSystemService(ActivityManager::class.java)
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return RamStats(info.totalMem, info.availMem)
    }

    /**
     * Asks Android to close cached background apps. Android only allows this for
     * apps that are not in the foreground, so it is gentle and safe.
     */
    fun closeBackgroundApps(): Int {
        val am = context.getSystemService(ActivityManager::class.java)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packages = context.packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
        packages.forEach { runCatching { am.killBackgroundProcesses(it) } }
        return packages.size
    }
}

object PermissionUtil {
    fun hasStorageAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun manageStorageIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )

    fun manageStorageFallbackIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)

    fun hasNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
}

data class AppSettings(
    val autoCleanEnabled: Boolean = true,
    val autoCleanDays: Int = 1,
    val autoDelete: Boolean = false,
    val largeThresholdMb: Int = 50,
    val lastCleanTime: Long = 0L,
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("cleaner_prefs", Context.MODE_PRIVATE)

    val totalFreed: Long get() = sp.getLong(KEY_FREED, 0L)

    fun addFreed(bytes: Long) {
        if (bytes <= 0) return
        sp.edit {
            putLong(KEY_FREED, totalFreed + bytes)
            putLong(KEY_LAST_CLEAN, System.currentTimeMillis())
        }
    }

    var autoCleanEnabled: Boolean
        get() = sp.getBoolean("auto_clean", true)
        set(v) = sp.edit { putBoolean("auto_clean", v) }

    var autoCleanDays: Int
        get() = sp.getInt("auto_days", 1)
        set(v) = sp.edit { putInt("auto_days", v) }

    var autoDelete: Boolean
        get() = sp.getBoolean("auto_delete", false)
        set(v) = sp.edit { putBoolean("auto_delete", v) }

    var largeThresholdMb: Int
        get() = sp.getInt("large_mb", 50)
        set(v) = sp.edit { putInt("large_mb", v) }

    fun snapshot() = AppSettings(
        autoCleanEnabled = autoCleanEnabled,
        autoCleanDays = autoCleanDays,
        autoDelete = autoDelete,
        largeThresholdMb = largeThresholdMb,
        lastCleanTime = sp.getLong(KEY_LAST_CLEAN, 0L),
    )

    private companion object {
        const val KEY_FREED = "total_freed"
        const val KEY_LAST_CLEAN = "last_clean"
    }
}

fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var i = 0
    while (value >= 1024 && i < units.lastIndex) {
        value /= 1024
        i++
    }
    return if (value >= 100) String.format(Locale.US, "%.0f %s", value, units[i])
    else String.format(Locale.US, "%.1f %s", value, units[i])
}

fun formatCount(n: Int): String = String.format(Locale.US, "%,d", n)

fun FileItem.displayPath(): String =
    path.removePrefix(Environment.getExternalStorageDirectory().absolutePath).ifEmpty { "/" }
