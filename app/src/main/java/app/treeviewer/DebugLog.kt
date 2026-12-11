package app.treeviewer

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import androidx.preference.PreferenceManager
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Debug-Protokoll als .txt-Datei (logs/debug_JJJJ-MM-TT_HH-mm-ss.txt, eine Datei je App-Sitzung).
 *
 * Wann geschrieben wird, entscheidet [LogPolicy]: die ersten 24 Stunden nach der Erstinstallation,
 * danach nur in den ersten Minuten nach jedem Start (einstellbar, Standard 1 Minute), dauerhaft
 * oder nach manueller Sofort-Aktivierung. Abstürze werden immer festgehalten.
 * Die Datei wird erst beim ersten Eintrag angelegt – ruht das Protokoll, entsteht keine Datei.
 */
object DebugLog {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "DebugLog").apply { isDaemon = true }
    }
    private val lock = Any()
    private var writer: BufferedWriter? = null
    private val tsFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)

    private var appContext: Context? = null
    private var sp: SharedPreferences? = null
    private var firstInstall = 0L
    private var processStart = SystemClock.elapsedRealtime()
    @Volatile private var wasActive = false

    /** Manuelle Sofort-Aktivierung – gilt bis zum Beenden der App. */
    @Volatile
    var manual: Boolean = false
        private set

    @Volatile
    var currentFile: File? = null
        private set

    fun logDir(context: Context): File {
        val ext = context.getExternalFilesDir("logs")
        val dir = ext ?: File(context.filesDir, "logs")
        dir.mkdirs()
        return dir
    }

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        sp = PreferenceManager.getDefaultSharedPreferences(app)
        processStart = SystemClock.elapsedRealtime()
        firstInstall = try {
            app.packageManager.getPackageInfo(app.packageName, 0).firstInstallTime
        } catch (e: Exception) { 0L }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                synchronized(lock) {
                    openIfNeeded("crash")
                    writer?.apply {
                        write("${tsFormat.format(Date())} [FATAL] Crash in thread ${t.name}\n${stack(e)}")
                        newLine(); flush()
                    }
                }
            } catch (_: Throwable) {}
            previous?.uncaughtException(t, e)
        }
        // Startzustand gleich festhalten (legt die Sitzungsdatei an, falls aktiv)
        status().let { if (it.active) markActive(it) }
    }

    fun status(): LogPolicy.Status {
        val p = sp
        return LogPolicy.status(
            nowWall = System.currentTimeMillis(),
            firstInstallWall = firstInstall,
            sinceStartMs = SystemClock.elapsedRealtime() - processStart,
            minutesAfterStart = LogPolicy.parseMinutes(p?.getString(Prefs.KEY_LOG_MINUTES, null)),
            permanent = p?.getBoolean(Prefs.KEY_LOG_PERMANENT, false) ?: false,
            manual = manual,
        )
    }

    val isActive: Boolean get() = status().active

    fun setManual(on: Boolean) {
        if (manual == on) return
        if (on) { manual = true; i("Logging switched on manually") }
        else { i("Manual logging switched off"); manual = false; log("I", "(check)", null, silentIfActive = true) }
    }

    /** Neue Einstellungen (Minuten/dauerhaft) sofort wirksam machen. */
    fun settingsChanged() = log("I", "Logging settings changed", null)

    private fun markActive(st: LogPolicy.Status) {
        synchronized(lock) {
            if (wasActive) return
            wasActive = true
        }
        val why = when (st.reason) {
            LogPolicy.Reason.MANUAL -> "switched on manually"
            LogPolicy.Reason.PERMANENT -> "permanent logging"
            LogPolicy.Reason.FIRST_INSTALL -> "first 24 h after installation"
            LogPolicy.Reason.AFTER_START -> "time window after app start"
            LogPolicy.Reason.OFF -> "off"
        }
        val remaining = st.remainingMs?.let { " (remaining ${Fmt.clock(it)})" } ?: ""
        enqueue("${tsFormat.format(Date())} [I] Logging active: $why$remaining", why)
    }

    private fun markInactive() {
        synchronized(lock) {
            if (!wasActive) return
            wasActive = false
        }
        executor.execute {
            synchronized(lock) {
                try {
                    writer?.apply {
                        write("${tsFormat.format(Date())} [I] Logging paused – time window ended"); newLine()
                        close()
                    }
                } catch (_: Exception) {}
                writer = null
            }
        }
    }

    private fun openIfNeeded(reason: String) {
        if (writer != null) return
        val ctx = appContext ?: return
        var file = currentFile
        val isNew = file == null
        if (file == null) {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date())
            file = File(logDir(ctx), "debug_$stamp.txt")
            currentFile = file
        }
        try {
            writer = BufferedWriter(FileWriter(file, true))
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Log file could not be created", e)
            return
        }
        if (isNew) {
            val pInfo = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0) } catch (e: Exception) { null }
            val w = writer!!
            for (line in listOf(
                "==================================================",
                " TreeViewer – debug log",
                "==================================================",
                " Session started: ${tsFormat.format(Date())}",
                " App version:     ${pInfo?.versionName} (${BuildConfig.VERSION_CODE}, ${BuildConfig.FLAVOR})",
                " Device:          ${Build.MANUFACTURER} ${Build.MODEL}",
                " Android:         ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                " UI language:     ${Lang.appLocale()?.toLanguageTag() ?: "system"}",
                " Log file:        ${file.name}",
                " Opened because:  $reason",
                "==================================================",
            )) { w.write(line); w.newLine() }
            w.flush()
            prune(ctx)
        } else {
            writer?.apply { write("${tsFormat.format(Date())} [I] Logging resumed ($reason)"); newLine() }
        }
    }

    private fun prune(context: Context) {
        val keep = Prefs(context).logKeep
        val files = allLogs(context)
        if (files.size > keep) {
            val del = files.drop(keep).count { it != currentFile && it.delete() }
            writer?.apply { write("${tsFormat.format(Date())} [I] Old logs removed: $del (keeping $keep)"); newLine() }
        }
    }

    /** Alle Protokolle, neuestes zuerst. */
    fun allLogs(context: Context): List<File> =
        (logDir(context).listFiles { f -> f.isFile && f.name.endsWith(".txt") } ?: emptyArray())
            .sortedByDescending { it.name }

    private fun enqueue(line: String, reason: String = "log entry") {
        executor.execute {
            synchronized(lock) {
                try {
                    openIfNeeded(reason)
                    writer?.apply { write(line); newLine(); flush() }
                } catch (_: Exception) {}
            }
        }
    }

    private fun log(level: String, msg: String, t: Throwable?, silentIfActive: Boolean = false) {
        val st = status()
        if (!st.active) { markInactive(); return }
        markActive(st)
        if (silentIfActive) return
        val ts = tsFormat.format(Date())
        val thread = Thread.currentThread().name
        val sb = StringBuilder("$ts [$level] [$thread] $msg")
        if (t != null) sb.append('\n').append(stack(t))
        android.util.Log.println(
            when (level) { "E" -> android.util.Log.ERROR; "W" -> android.util.Log.WARN; else -> android.util.Log.INFO },
            TAG, msg
        )
        enqueue(sb.toString())
    }

    fun i(msg: String) = log("I", msg, null)
    fun d(msg: String) = log("D", msg, null)
    fun w(msg: String, t: Throwable? = null) = log("W", msg, t)
    fun e(msg: String, t: Throwable? = null) = log("E", msg, t)

    /** Wartet, bis alle Einträge geschrieben sind (z. B. vor dem Teilen oder Beenden). */
    fun flushBlocking() {
        val f = executor.submit { synchronized(lock) { try { writer?.flush() } catch (_: Exception) {} } }
        try { f.get() } catch (_: Exception) {}
    }

    /** Text für Einstellungen und Protokollansicht: Ist das Protokoll gerade aktiv und warum? */
    fun describe(context: Context, st: LogPolicy.Status = status()): String {
        val c = Lang.localized(context)
        val rest = st.remainingMs?.let { Fmt.clock(it) } ?: ""
        return when (st.reason) {
            LogPolicy.Reason.MANUAL -> c.getString(R.string.log_status_manual)
            LogPolicy.Reason.PERMANENT -> c.getString(R.string.log_status_permanent)
            LogPolicy.Reason.FIRST_INSTALL -> c.getString(R.string.log_status_first_install, rest)
            LogPolicy.Reason.AFTER_START -> c.getString(R.string.log_status_after_start, rest)
            LogPolicy.Reason.OFF -> {
                val min = LogPolicy.parseMinutes(sp?.getString(Prefs.KEY_LOG_MINUTES, null))
                if (min > 0) c.getString(R.string.log_status_off_minutes, Fmt.num(min))
                else c.getString(R.string.log_status_off)
            }
        }
    }

    private fun stack(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }

    private const val TAG = "TreeViewer"
}
