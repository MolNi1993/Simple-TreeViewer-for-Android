package app.treeviewer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import app.treeviewer.DebugLog
import app.treeviewer.Fmt
import app.treeviewer.Locations
import app.treeviewer.Prefs
import app.treeviewer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

/** Anzeige, Ausgabe (Teilen/Speichern) und Verwaltung der Debug-Protokolle. */
class DebugLogActivity : AppCompatActivity() {
    private lateinit var chooser: FolderChooser
    private lateinit var picker: MaterialAutoCompleteTextView
    private lateinit var logText: TextView
    private lateinit var logInfo: TextView
    private var files: List<File> = emptyList()
    private var selected: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_debug_log)
        chooser = FolderChooser(this)
        setupSubScreen(getString(R.string.debug_log))
        picker = findViewById(R.id.logPicker)
        logText = findViewById(R.id.logText)
        logInfo = findViewById(R.id.logInfo)
        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.inflateMenu(R.menu.menu_log)
        toolbar.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.log_share -> share()
                R.id.log_save -> saveToOutput()
                R.id.log_copy -> copy()
                R.id.log_refresh -> reload()
                R.id.log_delete_old -> deleteOld()
                R.id.log_activate -> {
                    DebugLog.setManual(!DebugLog.manual)
                    toast(getString(if (DebugLog.manual) R.string.log_activated else R.string.log_deactivated))
                    updateMenu()
                    reload()
                }
            }
            true
        }
        updateMenu()
        picker.setOnItemClickListener { _, _, pos, _ -> select(files[pos]) }
        DebugLog.i("Debug log screen opened")
        reload()
    }

    private fun label(f: File): String {
        val cur = f == DebugLog.currentFile
        return (if (cur) getString(R.string.log_current_session) + " – " else "") + f.name
    }

    private fun reload() {
        DebugLog.flushBlocking()
        files = DebugLog.allLogs(this)
        picker.setSimpleItems(files.map(::label).toTypedArray())
        val target = selected?.takeIf { it.exists() } ?: DebugLog.currentFile ?: files.firstOrNull()
        target?.let { select(it) } ?: run {
            logText.text = getString(R.string.log_none)
            logInfo.text = DebugLog.describe(this)
        }
    }

    private fun select(f: File) {
        selected = f
        picker.setText(label(f), false)
        logInfo.text = DebugLog.describe(this) + "\n" + f.name + " · " + Fmt.size(f.length()) + " · " +
            getString(R.string.log_modified, Fmt.dateTime(f.lastModified()))
        lifecycleScope.launch {
            val text = withContext(Dispatchers.IO) { readTail(f, 400 * 1024) }
            logText.text = text
            findViewById<ScrollView>(R.id.logScroll).post {
                findViewById<ScrollView>(R.id.logScroll).fullScroll(ScrollView.FOCUS_DOWN)
            }
        }
    }

    private fun readTail(f: File, max: Int): String {
        if (f == DebugLog.currentFile) DebugLog.flushBlocking()
        val len = f.length()
        if (len <= max) return f.readText()
        RandomAccessFile(f, "r").use { raf ->
            raf.seek(len - max)
            val buf = ByteArray(max)
            raf.readFully(buf)
            return "… (" + getString(R.string.log_truncated) + ") …\n" +
                    String(buf, Charsets.UTF_8).substringAfter('\n')
        }
    }

    private fun share() {
        val f = selected ?: return
        DebugLog.flushBlocking()
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "TreeViewer debug log ${f.name}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(i, getString(R.string.log_share)))
            DebugLog.i("Log shared: ${f.name}")
        } catch (e: Exception) {
            DebugLog.e("Sharing the log failed", e)
            toast(getString(R.string.share_failed, e.message ?: ""))
        }
    }

    private fun saveToOutput() {
        val f = selected ?: return
        val out = Prefs(this).outputFolder
        if (out == null || !Locations.isWritable(this, out)) {
            chooser.chooseOutput { loc -> Prefs(this).outputFolder = loc; writeCopy(f, loc) }
        } else writeCopy(f, out)
    }

    private fun writeCopy(f: File, folder: String) {
        DebugLog.flushBlocking()
        lifecycleScope.launch {
            val msg = withContext(Dispatchers.IO) {
                try {
                    val o = Locations.createOutput(this@DebugLogActivity, folder, f.name, "text/plain")
                    o.stream.use { os -> f.inputStream().use { it.copyTo(os) } }
                    DebugLog.i("Log saved: ${o.displayName}")
                    getString(R.string.saved_in, Locations.displayPath(folder))
                } catch (e: Exception) {
                    DebugLog.e("Saving the log failed", e)
                    getString(R.string.save_failed, e.message ?: "")
                }
            }
            toast(msg)
        }
    }

    private fun copy() {
        val text = logText.text?.toString() ?: return
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("debug log", text.takeLast(200_000)))
        toast(getString(R.string.copied))
    }

    private fun deleteOld() {
        val old = files.filter { it != DebugLog.currentFile }
        if (old.isEmpty()) { toast(getString(R.string.log_no_old)); return }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.log_delete_old_title)
            .setMessage(resources.getQuantityString(R.plurals.log_delete_old_msg, old.size, Fmt.num(old.size)))
            .setPositiveButton(R.string.delete) { _, _ ->
                val n = old.count { it.delete() }
                DebugLog.i("$n older logs deleted")
                selected = null
                reload()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun updateMenu() {
        findViewById<MaterialToolbar>(R.id.toolbar).menu.findItem(R.id.log_activate)?.setTitle(
            if (DebugLog.manual) R.string.log_deactivate_now else R.string.log_activate_now
        )
    }

    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()
}
