package com.smartcleaner.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.smartcleaner.app.data.AppSettings
import com.smartcleaner.app.data.FileDeleter
import com.smartcleaner.app.data.FileItem
import com.smartcleaner.app.data.FileScanner
import com.smartcleaner.app.data.JunkCategory
import com.smartcleaner.app.data.PermissionUtil
import com.smartcleaner.app.data.Prefs
import com.smartcleaner.app.data.RamStats
import com.smartcleaner.app.data.ScanProgress
import com.smartcleaner.app.data.ScanResult
import com.smartcleaner.app.data.StorageStats
import com.smartcleaner.app.data.SystemInfo
import com.smartcleaner.app.data.formatSize
import com.smartcleaner.app.worker.AutoCleanScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val hasPermission: Boolean = false,
    val storage: StorageStats = StorageStats(0, 0),
    val ram: RamStats = RamStats(0, 0),
    val isScanning: Boolean = false,
    val progress: ScanProgress = ScanProgress(),
    val result: ScanResult? = null,
    val selected: Set<String> = emptySet(),
    val isDeleting: Boolean = false,
    val isBoosting: Boolean = false,
    val totalFreed: Long = 0L,
    val settings: AppSettings = AppSettings(),
    val message: String? = null,
)

enum class CleanScope { JUNK, DUPLICATES, LARGE }

class CleanerViewModel(app: Application) : AndroidViewModel(app) {

    private val scanner = FileScanner(app)
    private val deleter = FileDeleter(app)
    private val system = SystemInfo(app)
    private val prefs = Prefs(app)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private var scanJob: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        val ctx = getApplication<Application>()
        _state.update {
            it.copy(
                hasPermission = PermissionUtil.hasStorageAccess(ctx),
                storage = system.storage(),
                ram = system.ram(),
                totalFreed = prefs.totalFreed,
                settings = prefs.snapshot(),
            )
        }
    }

    // ---------- Scanning ----------

    fun startScan() {
        if (_state.value.isScanning || !_state.value.hasPermission) return
        scanJob = viewModelScope.launch {
            _state.update { it.copy(isScanning = true, progress = ScanProgress()) }
            try {
                val threshold = prefs.largeThresholdMb * 1024L * 1024L
                val result = scanner.scan(findDuplicates = true, largeFileThreshold = threshold) { p ->
                    _state.update { it.copy(progress = p) }
                }
                _state.update {
                    it.copy(isScanning = false, result = result, selected = defaultSelection(result))
                }
            } catch (e: CancellationException) {
                _state.update { it.copy(isScanning = false) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(isScanning = false, message = "Scan failed: ${e.message}") }
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
    }

    /** Pre-select what is clearly safe: junk (except APKs you still need) + extra copies of duplicates. */
    private fun defaultSelection(result: ScanResult): Set<String> {
        val junk = result.junk.filter {
            it.category != JunkCategory.APK ||
                it.note == FileScanner.APK_INSTALLED || it.note == FileScanner.APK_BROKEN
        }.map { it.path }
        val dups = result.duplicates.flatMap { g -> g.files.drop(1).map { it.path } }
        return (junk + dups).toSet()
    }

    // ---------- Selection ----------

    fun toggle(path: String) = _state.update {
        it.copy(selected = if (path in it.selected) it.selected - path else it.selected + path)
    }

    fun setSelected(paths: Collection<String>, selected: Boolean) = _state.update {
        it.copy(selected = if (selected) it.selected + paths else it.selected - paths.toSet())
    }

    fun smartSelectDuplicates() {
        val result = _state.value.result ?: return
        val all = result.duplicates.flatMap { g -> g.files.map { it.path } }.toSet()
        val keepFirst = result.duplicates.flatMap { g -> g.files.drop(1).map { it.path } }
        _state.update { it.copy(selected = it.selected - all + keepFirst) }
    }

    fun selectedIn(scope: CleanScope): List<FileItem> {
        val s = _state.value
        val result = s.result ?: return emptyList()
        return when (scope) {
            CleanScope.JUNK -> result.junk.filter { it.path in s.selected }
            CleanScope.LARGE -> result.largeFiles.filter { it.path in s.selected }
            CleanScope.DUPLICATES -> result.duplicates.flatMap { g ->
                val chosen = g.files.filter { it.path in s.selected }
                // Never delete every copy: always keep the oldest one.
                if (chosen.size == g.files.size) chosen.drop(1) else chosen
            }
        }
    }

    // ---------- Cleaning ----------

    fun clean(scope: CleanScope) {
        val targets = selectedIn(scope)
        if (targets.isEmpty() || _state.value.isDeleting) return
        viewModelScope.launch {
            _state.update { it.copy(isDeleting = true) }
            val outcome = withContext(Dispatchers.IO) { deleter.delete(targets) }
            prefs.addFreed(outcome.bytes)
            val gone = outcome.deletedPaths
            _state.update { s ->
                val r = s.result
                val updated = r?.let {
                    ScanResult(
                        junk = it.junk.filterNot { f -> f.path in gone },
                        duplicates = it.duplicates
                            .map { g -> g.copy(files = g.files.filterNot { f -> f.path in gone }) }
                            .filter { g -> g.files.size > 1 },
                        largeFiles = it.largeFiles.filterNot { f -> f.path in gone },
                        filesScanned = it.filesScanned,
                        durationMs = it.durationMs,
                    )
                }
                val msg = buildString {
                    append("Freed ${formatSize(outcome.bytes)}")
                    if (outcome.failed > 0) append(" • ${outcome.failed} could not be deleted")
                }
                s.copy(isDeleting = false, result = updated, selected = s.selected - gone, message = msg)
            }
            refresh()
        }
    }

    // ---------- Boost ----------

    fun boost() {
        if (_state.value.isBoosting) return
        viewModelScope.launch {
            _state.update { it.copy(isBoosting = true) }
            val before = system.ram().free
            val closed = withContext(Dispatchers.Default) { system.closeBackgroundApps() }
            delay(1200) // give Android a moment to reclaim memory
            val after = system.ram().free
            val freed = after - before
            val msg = if (freed > 0) "Freed ${formatSize(freed)} RAM" else "Checked $closed apps — memory is already optimised"
            _state.update { it.copy(isBoosting = false, message = msg) }
            refresh()
        }
    }

    // ---------- Settings ----------

    private fun applySettings(change: Prefs.() -> Unit) {
        prefs.change()
        AutoCleanScheduler.apply(getApplication(), prefs)
        refresh()
    }

    fun setAutoClean(enabled: Boolean) = applySettings { autoCleanEnabled = enabled }
    fun setAutoCleanDays(days: Int) = applySettings { autoCleanDays = days }
    fun setAutoDelete(enabled: Boolean) = applySettings { autoDelete = enabled }
    fun setLargeThreshold(mb: Int) = applySettings { largeThresholdMb = mb }

    fun consumeMessage() = _state.update { it.copy(message = null) }
}
