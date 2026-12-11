package app.treeviewer.work

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.treeviewer.App
import app.treeviewer.DebugLog
import app.treeviewer.Fmt
import app.treeviewer.Lang
import app.treeviewer.Locations
import app.treeviewer.Prefs
import app.treeviewer.R
import app.treeviewer.export.DocxExporter
import app.treeviewer.export.ExportFormat
import app.treeviewer.export.PdfExporter
import app.treeviewer.export.ReportData
import app.treeviewer.export.ReportTexts
import app.treeviewer.export.TxtExporter
import app.treeviewer.scan.TreeScanner
import app.treeviewer.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CancellationException

/**
 * Vordergrund-Dienst: Scan und Export laufen hier, damit sie auch weiterarbeiten,
 * wenn die App im Hintergrund ist oder der Bildschirm ausgeschaltet wird.
 * Android 15+ begrenzt solche Dienste auf 6 Stunden je 24 Stunden – dann endet der Auftrag
 * sauber über [onTimeout].
 */
class TreeWorkService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var cancelled = false
    @Volatile private var timedOut = false
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastUiUpdate = 0L
    private var lastNotifUpdate = 0L
    private var startedAt = 0L
    private var startedWall = 0L
    private val eta = Eta()
    private lateinit var lc: Context

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lc = Lang.localized(this)
        val action = intent?.action
        if (action == ACTION_CANCEL) {
            DebugLog.i("Cancel requested by user")
            cancelled = true
            if (job?.isActive != true) stopSelfSafely()
            return START_NOT_STICKY
        }
        // Sofort in den Vordergrund (Pflicht innerhalb weniger Sekunden)
        startedAt = SystemClock.elapsedRealtime()
        startedWall = System.currentTimeMillis()
        startInForeground(buildProgressNotification(lc.getString(R.string.preparing), "", -1, 0))

        if (job?.isActive == true) {
            DebugLog.w("New job ignored – a job is already running")
            return START_NOT_STICKY
        }
        cancelled = false
        timedOut = false
        eta.reset()
        when (action) {
            ACTION_SCAN -> {
                val source = intent.getStringExtra(EXTRA_SOURCE)
                if (source == null) { stopSelfSafely(); return START_NOT_STICKY }
                job = scope.launch { runGuarded(JobKind.SCAN) { doScan(source) } }
            }
            ACTION_EXPORT -> {
                val req = WorkRepository.pendingExport
                if (req == null) { stopSelfSafely(); return START_NOT_STICKY }
                job = scope.launch { runGuarded(JobKind.EXPORT) { doExport(req) } }
            }
            else -> stopSelfSafely()
        }
        return START_NOT_STICKY
    }

    /** Android 15+: Die 6-Stunden-Grenze für Datensynchronisations-Dienste ist erreicht. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        DebugLog.w("Android background time limit reached (6 h) – stopping job")
        timedOut = true
        cancelled = true
        job?.cancel()
        stopSelfSafely()
    }

    private fun startInForeground(n: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, NOTIF_PROGRESS, n, type)
    }

    private fun kindLabel(k: JobKind) = lc.getString(if (k == JobKind.SCAN) R.string.kind_scan else R.string.kind_export)

    private suspend fun runGuarded(kind: JobKind, block: suspend () -> Unit) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TreeViewer:work").apply {
            setReferenceCounted(false); acquire(MAX_RUNTIME_MS)
        }
        try {
            block()
        } catch (e: CancellationException) {
            if (timedOut) {
                val msg = lc.getString(R.string.failed_time_limit, kindLabel(kind))
                WorkRepository.set(WorkState.Failed(kind, msg))
                notifyDone(lc.getString(R.string.failed_title, kindLabel(kind)), msg)
            } else {
                DebugLog.i("$kind cancelled")
                WorkRepository.set(WorkState.Failed(kind, lc.getString(R.string.cancelled_msg, kindLabel(kind))))
            }
        } catch (e: SecurityException) {
            DebugLog.e("Permission error during $kind", e)
            WorkRepository.set(WorkState.Failed(kind, lc.getString(R.string.failed_permission, e.message ?: "")))
            notifyDone(lc.getString(R.string.failed_title, kindLabel(kind)), lc.getString(R.string.failed_permission_short))
        } catch (e: OutOfMemoryError) {
            DebugLog.e("Out of memory during $kind", e)
            WorkRepository.set(WorkState.Failed(kind, lc.getString(R.string.failed_memory)))
            notifyDone(lc.getString(R.string.failed_title, kindLabel(kind)), lc.getString(R.string.failed_memory))
        } catch (e: Throwable) {
            DebugLog.e("Error during $kind", e)
            val m = e.message ?: e.javaClass.simpleName
            WorkRepository.set(WorkState.Failed(kind, lc.getString(R.string.failed_generic, m)))
            notifyDone(lc.getString(R.string.failed_title, kindLabel(kind)), m)
        } finally {
            try { wakeLock?.release() } catch (_: Exception) {}
            stopSelfSafely()
        }
    }

    // ------------------------------------------------------------------ Scan
    private fun doScan(source: String) {
        val prefs = Prefs(this)
        val path = Locations.displayPath(source)
        DebugLog.i("Scan started (hidden items: ${prefs.includeHidden})")
        val title = lc.getString(R.string.scanning)
        WorkRepository.set(WorkState.Running(JobKind.SCAN, -1, 1000, title, path, startedAt))
        val scanner = TreeScanner(this, prefs.includeHidden, { cancelled }) { p ->
            val prog = if (p.fraction >= 0) (p.fraction * 1000).toInt() else -1
            publish(JobKind.SCAN, title,
                lc.getString(R.string.items_found, Fmt.num(p.items)) + "\n" + p.current, prog, 1000)
        }
        val root = scanner.scan(source)
        val dt = SystemClock.elapsedRealtime() - startedAt
        WorkRepository.setResult(ScanResult(root, source, path, dt, scanner.errors))
        prefs.lastSource = source
        val r = lc.resources
        var msg = lc.getString(R.string.scan_done_msg,
            r.getQuantityString(R.plurals.n_folders, root.dirCount, Fmt.num(root.dirCount)),
            r.getQuantityString(R.plurals.n_files, root.fileCount, Fmt.num(root.fileCount)),
            Fmt.size(root.size), Fmt.duration(dt))
        if (scanner.errors > 0) msg += " – " + lc.getString(R.string.scan_unreadable, Fmt.num(scanner.errors))
        DebugLog.i("Scan finished: ${root.dirCount} folders, ${root.fileCount} files, ${root.size} bytes, " +
                "${dt} ms, ${scanner.errors} unreadable")
        WorkRepository.set(WorkState.Done(JobKind.SCAN, msg))
        notifyDone(lc.getString(R.string.scan_done_title), msg)
    }

    // ------------------------------------------------------------------ Export
    private fun doExport(req: ExportRequest) {
        val result = WorkRepository.result.value ?: throw IllegalStateException(lc.getString(R.string.no_scan_result))
        DebugLog.i("Export started: formats=${req.formats.joinToString { it.label }}, " +
                "selection=${req.options.selectionOnly}, sizes=${req.options.showSizes}, " +
                "dates=${req.options.showDates}, foldersOnly=${req.options.foldersOnly}")
        WorkRepository.set(WorkState.Running(JobKind.EXPORT, -1, 1, lc.getString(R.string.preparing_report), "", startedAt))
        val data = ReportData.build(result.root, result.sourcePath, req.options, ReportTexts.from(this))
        DebugLog.i("Report prepared: ${data.lines.size} lines")

        val totalWork = data.lines.size * req.formats.size
        val outputs = ArrayList<Pair<android.net.Uri, String>>()
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date())
        req.formats.forEachIndexed { fi, fmt ->
            val offset = fi * data.lines.size
            val fileName = "${req.baseName}_$stamp.${fmt.ext}"
            val title = lc.getString(R.string.exporting_format, fmt.label, Fmt.num(fi + 1), Fmt.num(req.formats.size))
            publish(JobKind.EXPORT, title, fileName, offset, totalWork, force = true)
            val t0 = SystemClock.elapsedRealtime()
            val out = Locations.createOutput(this, req.outputFolder, fileName, fmt.mime)
            try {
                out.stream.use { os ->
                    val exporter = when (fmt) {
                        ExportFormat.TXT -> TxtExporter
                        ExportFormat.DOCX -> DocxExporter
                        ExportFormat.PDF -> PdfExporter
                    }
                    exporter.write(data, os, { done ->
                        publish(JobKind.EXPORT, title, fileName, offset + done, totalWork)
                    }, { cancelled })
                }
            } catch (e: Throwable) {
                Locations.deleteOutput(this, out)
                throw e
            }
            outputs.add(out.uri to out.displayName)
            DebugLog.i("${fmt.label} written (${SystemClock.elapsedRealtime() - t0} ms)")
        }
        val where = Locations.displayPath(req.outputFolder)
        val msg = lc.resources.getQuantityString(R.plurals.n_files_saved, outputs.size, Fmt.num(outputs.size), where)
        DebugLog.i("Export finished: ${outputs.size} file(s)")
        WorkRepository.set(WorkState.Done(JobKind.EXPORT, msg, outputs))
        notifyDone(lc.getString(R.string.export_done_title), outputs.joinToString { it.second })
    }

    // ------------------------------------------------------------------ Fortschritt
    private fun publish(kind: JobKind, title: String, detail: String, progress: Int, max: Int, force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastUiUpdate <= 120 && now - lastNotifUpdate <= 700) return
        val elapsed = now - startedAt
        val etaMs = if (progress >= 0 && max > 0) eta.update(elapsed, progress.toDouble() / max) else null
        if (force || now - lastUiUpdate > 120) {
            lastUiUpdate = now
            WorkRepository.set(WorkState.Running(kind, progress, max, title, detail, startedAt, etaMs, now))
        }
        if (force || now - lastNotifUpdate > 700) {
            lastNotifUpdate = now
            val line = detail.substringBefore('\n')
            val times = buildString {
                append(lc.getString(R.string.elapsed, Fmt.clock(elapsed)))
                if (etaMs != null) append(" · ").append(lc.getString(R.string.remaining, Fmt.clock(etaMs)))
            }
            try {
                NotificationManagerCompat.from(this)
                    .notify(NOTIF_PROGRESS, buildProgressNotification(title, line, progress, max, times))
            } catch (_: SecurityException) {}
        }
    }

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildProgressNotification(title: String, text: String, progress: Int, max: Int, times: String? = null): Notification {
        val cancelPi = PendingIntent.getService(
            this, 1, Intent(this, TreeWorkService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pct = if (progress >= 0 && max > 0) " – ${Fmt.num(progress.toLong() * 100 / max)} %" else ""
        val b = NotificationCompat.Builder(this, App.CH_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title + pct)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(startedWall)
            .setUsesChronometer(true)
            .setProgress(if (max > 0) max else 1, progress.coerceAtLeast(0), progress < 0)
            .setContentIntent(contentIntent())
            .addAction(R.drawable.ic_close, lc.getString(R.string.cancel), cancelPi)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (times != null) {
            b.setSubText(times)
            b.setStyle(NotificationCompat.BigTextStyle().bigText("$text\n$times"))
        }
        return b.build()
    }

    private fun notifyDone(title: String, text: String) {
        try {
            val n = NotificationCompat.Builder(this, App.CH_DONE)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(contentIntent())
                .build()
            NotificationManagerCompat.from(this).notify(NOTIF_DONE, n)
        } catch (_: SecurityException) {
            // Keine Benachrichtigungsberechtigung – kein Problem
        }
    }

    private fun stopSelfSafely() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        try { wakeLock?.release() } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        const val ACTION_SCAN = "app.treeviewer.SCAN"
        const val ACTION_EXPORT = "app.treeviewer.EXPORT"
        const val ACTION_CANCEL = "app.treeviewer.CANCEL"
        const val EXTRA_SOURCE = "source"
        private const val NOTIF_PROGRESS = 1001
        private const val NOTIF_DONE = 1002
        /** Obergrenze wie bei Android 15+ für Datensynchronisations-Dienste. */
        const val MAX_RUNTIME_MS = 6L * 60 * 60 * 1000

        fun startScan(context: Context, source: String) {
            val c = Lang.localized(context)
            WorkRepository.set(WorkState.Running(JobKind.SCAN, -1, 1000, c.getString(R.string.starting_scan), ""))
            ContextCompat.startForegroundService(
                context, Intent(context, TreeWorkService::class.java)
                    .setAction(ACTION_SCAN).putExtra(EXTRA_SOURCE, source)
            )
        }

        fun startExport(context: Context, req: ExportRequest) {
            val c = Lang.localized(context)
            WorkRepository.pendingExport = req
            WorkRepository.set(WorkState.Running(JobKind.EXPORT, -1, 1, c.getString(R.string.starting_export), ""))
            ContextCompat.startForegroundService(
                context, Intent(context, TreeWorkService::class.java).setAction(ACTION_EXPORT)
            )
        }

        fun cancel(context: Context) {
            context.startService(Intent(context, TreeWorkService::class.java).setAction(ACTION_CANCEL))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TreeWorkService::class.java))
        }
    }
}
