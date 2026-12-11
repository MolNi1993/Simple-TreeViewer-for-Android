package app.treeviewer.work

import android.net.Uri
import android.os.SystemClock
import app.treeviewer.model.TreeNode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class JobKind { SCAN, EXPORT }

sealed class WorkState {
    data object Idle : WorkState()
    data class Running(
        val kind: JobKind,
        val progress: Int,      // 0..max, oder -1 = unbestimmt
        val max: Int,
        val title: String,
        val detail: String,
        /** Start des Auftrags (SystemClock.elapsedRealtime). */
        val startedAt: Long = SystemClock.elapsedRealtime(),
        /** Geschätzte Restzeit in ms zum Zeitpunkt [etaStamp], oder null. */
        val etaMs: Long? = null,
        val etaStamp: Long = SystemClock.elapsedRealtime(),
    ) : WorkState() {
        fun elapsedMs(now: Long = SystemClock.elapsedRealtime()) = (now - startedAt).coerceAtLeast(0)
        fun remainingMs(now: Long = SystemClock.elapsedRealtime()) =
            etaMs?.let { (it - (now - etaStamp)).coerceAtLeast(0) }
    }
    data class Done(
        val kind: JobKind,
        val message: String,
        val outputs: List<Pair<Uri, String>> = emptyList(),
        val stamp: Long = System.currentTimeMillis(),
    ) : WorkState()
    data class Failed(val kind: JobKind, val message: String, val stamp: Long = System.currentTimeMillis()) : WorkState()
}

class ScanResult(
    val root: TreeNode,
    val source: String,
    val sourcePath: String,
    val durationMs: Long,
    val errors: Int,
)

/** Prozessweiter Zustand – Activity und Hintergrunddienst teilen sich diese Daten. */
object WorkRepository {
    private val _state = MutableStateFlow<WorkState>(WorkState.Idle)
    val state: StateFlow<WorkState> = _state

    private val _result = MutableStateFlow<ScanResult?>(null)
    val result: StateFlow<ScanResult?> = _result

    /** Export-Parameter, die an den Dienst übergeben werden. */
    @Volatile var pendingExport: ExportRequest? = null

    fun set(s: WorkState) { _state.value = s }
    fun setResult(r: ScanResult?) { _result.value = r }
    fun acknowledge() {
        if (_state.value is WorkState.Done || _state.value is WorkState.Failed) _state.value = WorkState.Idle
    }
    val isBusy: Boolean get() = _state.value is WorkState.Running

    /** Zurücksetzen: Ergebnis und Zustand leeren. */
    fun clear() {
        pendingExport = null
        _result.value = null
        _state.value = WorkState.Idle
    }
}

class ExportRequest(
    val formats: List<app.treeviewer.export.ExportFormat>,
    val options: app.treeviewer.export.ReportOptions,
    val outputFolder: String,
    val baseName: String,
)
