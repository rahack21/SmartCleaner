package com.smartcleaner.app.data

import android.content.Context
import android.os.Environment
import android.os.SystemClock
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Walks shared storage once and finds:
 *  - junk (temp, logs, thumbnails, cache folders, APKs, empty folders, own app cache)
 *  - large files
 *  - duplicate files (size -> quick hash of head+tail -> full MD5)
 */
class FileScanner(private val context: Context) {

    private val root: File = Environment.getExternalStorageDirectory()
    private val rootPath: String = root.absolutePath
    private val rootLower = rootPath.lowercase()

    // Not readable on Android 11+, and deleting app data there would break apps.
    private val skipPrefixes = listOf("$rootPath/Android/data", "$rootPath/Android/obb")

    private val cacheDirNames = setOf("cache", ".cache", "caches", "_cache", "temp", "tmp", ".tmp")
    private val tempExt = setOf("tmp", "temp", "chck", "dmp", "bak~")
    private val logExt = setOf("log", "trace", "xlog")

    suspend fun scan(
        findDuplicates: Boolean,
        largeFileThreshold: Long,
        onProgress: (ScanProgress) -> Unit,
    ): ScanResult = withContext(Dispatchers.IO) {
        val start = SystemClock.elapsedRealtime()
        val junk = ArrayList<FileItem>()
        val regular = ArrayList<FileItem>()
        val large = ArrayList<FileItem>()
        var scanned = 0
        var lastReport = 0L

        val stack = ArrayDeque<File>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            ensureActive()
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            if (children.isEmpty()) {
                if (isRemovableEmptyDir(dir)) {
                    junk += FileItem(dir, 0L, dir.lastModified(), JunkCategory.EMPTY_FOLDER)
                }
                continue
            }
            for (child in children) {
                if (child.isDirectory) {
                    if (skipPrefixes.none { child.absolutePath.startsWith(it) }) stack.addLast(child)
                    continue
                }
                scanned++
                val item = FileItem(child, child.length(), child.lastModified())
                val category = classify(child)
                if (category != null) {
                    val note = if (category == JunkCategory.APK) apkNote(child) else null
                    junk += item.copy(category = category, note = note)
                } else {
                    if (findDuplicates) regular += item
                    if (item.size >= largeFileThreshold) large += item
                }
                val now = SystemClock.uptimeMillis()
                if (now - lastReport > 120) {
                    lastReport = now
                    onProgress(ScanProgress(ScanPhase.WALKING, scanned, child.absolutePath.removePrefix(rootPath)))
                }
            }
        }

        // This app's own cache (skip Coil's image cache, it is in use while the app runs)
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
            dir.walkTopDown()
                .onEnter { it.name != "image_cache" }
                .filter { it.isFile }
                .forEach { junk += FileItem(it, it.length(), it.lastModified(), JunkCategory.APP_CACHE) }
        }

        val duplicates = if (findDuplicates) {
            findDuplicateGroups(regular, scanned, onProgress)
        } else emptyList()

        ScanResult(
            junk = junk.sortedWith(compareBy<FileItem> { it.category!!.ordinal }.thenByDescending { it.size }),
            duplicates = duplicates,
            largeFiles = large.sortedByDescending { it.size }.take(MAX_LARGE_FILES),
            filesScanned = scanned,
            durationMs = SystemClock.elapsedRealtime() - start,
        )
    }

    private fun classify(file: File): JunkCategory? {
        val ext = file.extension.lowercase()
        val parent = file.parent?.lowercase() ?: return null
        val segments = parent.removePrefix(rootLower).split('/')
        return when {
            ".thumbnails" in segments -> JunkCategory.THUMBNAILS
            ext in tempExt || file.name.startsWith("~$") -> JunkCategory.TEMP
            ext in logExt -> JunkCategory.LOG
            segments.any { it in cacheDirNames } -> JunkCategory.CACHE
            ext == "apk" -> JunkCategory.APK
            else -> null
        }
    }

    /** Only suggest empty folders at least 2 levels deep, and never inside Android/. */
    private fun isRemovableEmptyDir(dir: File): Boolean {
        val rel = dir.absolutePath.removePrefix(rootPath).trim('/')
        if (rel.isEmpty() || rel.startsWith("Android", ignoreCase = true)) return false
        return rel.count { it == '/' } >= 1
    }

    private fun apkNote(file: File): String {
        val pm = context.packageManager
        val archive = runCatching { pm.getPackageArchiveInfo(file.absolutePath, 0) }.getOrNull()
            ?: return APK_BROKEN
        @Suppress("DEPRECATION")
        val installed = runCatching { pm.getPackageInfo(archive.packageName, 0) }.getOrNull()
            ?: return APK_NOT_INSTALLED
        return if (PackageInfoCompat.getLongVersionCode(installed) >= PackageInfoCompat.getLongVersionCode(archive)) {
            APK_INSTALLED
        } else APK_UPDATE
    }

    private fun CoroutineScope.findDuplicateGroups(
        files: List<FileItem>,
        scanned: Int,
        onProgress: (ScanProgress) -> Unit,
    ): List<DuplicateGroup> {
        val sameSizeGroups = files
            .filter { it.size >= MIN_DUPLICATE_SIZE }
            .groupBy { it.size }
            .values
            .filter { it.size > 1 }
        val toHash = sameSizeGroups.sumOf { it.size }
        var hashed = 0
        var lastReport = 0L
        val result = ArrayList<DuplicateGroup>()

        for (sameSize in sameSizeGroups) {
            ensureActive()
            val size = sameSize.first().size
            val byQuick = sameSize.groupBy { item ->
                hashed++
                val now = SystemClock.uptimeMillis()
                if (now - lastReport > 120) {
                    lastReport = now
                    onProgress(ScanProgress(ScanPhase.HASHING, scanned, item.path.removePrefix(rootPath), hashed, toHash))
                }
                quickHash(item.file, size)
            }
            for ((quick, group) in byQuick) {
                if (quick == null || group.size < 2) continue
                if (size <= CHUNK * 2L) {
                    // quick hash already covered the whole file
                    result += DuplicateGroup(quick, group.sortedBy { it.lastModified })
                } else {
                    group.groupBy { fullHash(it.file) }.forEach { (full, same) ->
                        if (full != null && same.size > 1) {
                            result += DuplicateGroup(full, same.sortedBy { it.lastModified })
                        }
                    }
                }
            }
        }
        return result.sortedByDescending { it.wastedBytes }
    }

    private fun quickHash(file: File, size: Long): String? = runCatching {
        val md = MessageDigest.getInstance("MD5")
        RandomAccessFile(file, "r").use { raf ->
            val buf = ByteArray(CHUNK)
            val headLen = minOf(size, CHUNK.toLong()).toInt()
            raf.readFully(buf, 0, headLen)
            md.update(buf, 0, headLen)
            if (size > CHUNK) {
                val tailStart = maxOf(CHUNK.toLong(), size - CHUNK)
                val tailLen = (size - tailStart).toInt()
                raf.seek(tailStart)
                raf.readFully(buf, 0, tailLen)
                md.update(buf, 0, tailLen)
            }
        }
        md.digest().toHex()
    }.getOrNull()

    private fun fullHash(file: File): String? = runCatching {
        val md = MessageDigest.getInstance("MD5")
        FileInputStream(file).use { input ->
            val buf = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().toHex()
    }.getOrNull()

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        const val APK_INSTALLED = "Already installed"
        const val APK_UPDATE = "Newer than installed app"
        const val APK_NOT_INSTALLED = "Not installed"
        const val APK_BROKEN = "Damaged or incomplete"

        private const val CHUNK = 64 * 1024
        private const val MIN_DUPLICATE_SIZE = 1024L
        private const val MAX_LARGE_FILES = 300
    }
}
