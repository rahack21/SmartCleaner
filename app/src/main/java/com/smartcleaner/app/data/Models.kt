package com.smartcleaner.app.data

import java.io.File

/** Types of junk the scanner can detect. [autoSafe] = allowed to be removed by background auto-clean. */
enum class JunkCategory(val title: String, val description: String, val autoSafe: Boolean) {
    APP_CACHE("App cache", "Temporary data saved by this app", true),
    TEMP("Temporary files", "Leftover .tmp and temp files", true),
    LOG("Log files", "Debug and crash logs left by apps", true),
    THUMBNAILS("Thumbnails", "Old preview images, rebuilt automatically", true),
    EMPTY_FOLDER("Empty folders", "Folders with nothing inside", true),
    CACHE("Cache folders", "Cache files apps left in shared storage", false),
    APK("APK files", "Installer files you may not need any more", false);
}

enum class FileType {
    IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, APK, OTHER;

    companion object {
        private val image = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "dng")
        private val video = setOf("mp4", "mkv", "mov", "avi", "3gp", "webm", "m4v", "flv", "wmv")
        private val audio = setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "amr", "wma")
        private val doc = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "odt")
        private val archive = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "obb")

        fun of(file: File): FileType = when (file.extension.lowercase()) {
            in image -> IMAGE
            in video -> VIDEO
            in audio -> AUDIO
            in doc -> DOCUMENT
            in archive -> ARCHIVE
            "apk", "apks", "xapk" -> APK
            else -> OTHER
        }
    }
}

data class FileItem(
    val file: File,
    val size: Long,
    val lastModified: Long,
    val category: JunkCategory? = null,
    val note: String? = null,
) {
    val path: String = file.absolutePath
    val name: String get() = file.name
    val type: FileType get() = FileType.of(file)
}

/** Files with identical content. [files] is sorted oldest first, so files[0] is the "original". */
data class DuplicateGroup(val hash: String, val files: List<FileItem>) {
    val fileSize: Long get() = files.firstOrNull()?.size ?: 0L
    val wastedBytes: Long get() = fileSize * (files.size - 1).coerceAtLeast(0)
}

data class ScanResult(
    val junk: List<FileItem>,
    val duplicates: List<DuplicateGroup>,
    val largeFiles: List<FileItem>,
    val filesScanned: Int,
    val durationMs: Long,
) {
    val junkSize: Long = junk.sumOf { it.size }
    val duplicateWaste: Long = duplicates.sumOf { it.wastedBytes }
    val largeSize: Long = largeFiles.sumOf { it.size }
}

enum class ScanPhase { WALKING, HASHING }

data class ScanProgress(
    val phase: ScanPhase = ScanPhase.WALKING,
    val filesScanned: Int = 0,
    val currentPath: String = "",
    val hashed: Int = 0,
    val toHash: Int = 0,
)

data class StorageStats(val total: Long, val free: Long) {
    val used: Long get() = (total - free).coerceAtLeast(0)
    val usedFraction: Float get() = if (total > 0) used.toFloat() / total else 0f
}

data class RamStats(val total: Long, val free: Long) {
    val used: Long get() = (total - free).coerceAtLeast(0)
    val usedFraction: Float get() = if (total > 0) used.toFloat() / total else 0f
}
