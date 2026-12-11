package app.treeviewer.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import app.treeviewer.DebugLog
import app.treeviewer.Locations
import app.treeviewer.Prefs
import app.treeviewer.R
import java.io.File

/**
 * Ordnerauswahl – entweder über die System-Dateiauswahl (SAF) oder über den
 * integrierten Browser (benötigt „Zugriff auf alle Dateien“).
 * Muss in onCreate (bzw. als Feld) der Activity erzeugt werden.
 */
class FolderChooser(private val activity: AppCompatActivity) {
    private val prefs = Prefs(activity)
    private var sourceCb: ((String) -> Unit)? = null
    private var outputCb: ((String) -> Unit)? = null

    private val sourceLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val cb = sourceCb; sourceCb = null
        if (uri == null) { DebugLog.d("Source selection cancelled"); return@registerForActivityResult }
        try {
            activity.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) { DebugLog.w("Persistable read permission not possible", e) }
        DebugLog.i("Source folder chosen (system picker)")
        cb?.invoke(uri.toString())
        prunePermissions(extraKeep = uri.toString())
    }

    private val outputLauncher = activity.registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val cb = outputCb; outputCb = null
        if (uri == null) { DebugLog.d("Output folder selection cancelled"); return@registerForActivityResult }
        try {
            activity.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: Exception) { DebugLog.w("Persistable write permission not possible", e) }
        DebugLog.i("Output folder chosen (system picker)")
        cb?.invoke(uri.toString())
        prunePermissions(extraKeep = uri.toString())
    }

    /** Nicht mehr benötigte, dauerhaft gespeicherte Ordnerfreigaben freigeben (Android begrenzt deren Anzahl). */
    private fun prunePermissions(extraKeep: String) {
        val keep = setOfNotNull(prefs.outputFolder, prefs.lastSource, extraKeep)
        for (p in activity.contentResolver.persistedUriPermissions) {
            if (p.uri.toString() !in keep && activity.contentResolver.persistedUriPermissions.size > 20) {
                try {
                    activity.contentResolver.releasePersistableUriPermission(
                        p.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                (if (p.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
                    )
                } catch (_: Exception) {}
            }
        }
    }

    fun chooseSource(cb: (String) -> Unit) = chooseMethod(activity.getString(R.string.choose_source_title), false, cb)
    fun chooseOutput(cb: (String) -> Unit) = chooseMethod(activity.getString(R.string.choose_output_title), true, cb)

    private fun chooseMethod(title: String, forOutput: Boolean, cb: (String) -> Unit) {
        val hasAll = Locations.hasAllFilesAccess(activity)
        val items = arrayOf(
            activity.getString(R.string.picker_system),
            activity.getString(if (hasAll) R.string.picker_builtin else R.string.picker_builtin_needs_access),
        )
        MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setItems(items) { _, which ->
                if (which == 0) {
                    if (forOutput) { outputCb = cb; outputLauncher.launch(null) }
                    else { sourceCb = cb; sourceLauncher.launch(null) }
                } else {
                    if (!Locations.hasAllFilesAccess(activity)) requestAllFilesAccess()
                    else FolderBrowser(activity, title, forOutput) { dir ->
                        val loc = Locations.fromFile(dir)
                        DebugLog.i("${if (forOutput) "Output" else "Source"} folder chosen (built-in browser)")
                        cb(loc)
                    }.show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun requestAllFilesAccess() {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.all_files_title)
            .setMessage(activity.getString(R.string.all_files_text, activity.getString(R.string.app_name)))
            .setPositiveButton(R.string.open_settings) { _, _ -> openAllFilesSettings() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun openAllFilesSettings() {
        DebugLog.i("Opening all-files-access settings")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                activity.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${activity.packageName}"))
                )
            } catch (e: Exception) {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            activity.requestPermissions(
                arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE), 77
            )
        }
    }
}

/** Einfacher Ordner-Browser auf Dateisystemebene. */
class FolderBrowser(
    private val activity: AppCompatActivity,
    private val title: String,
    private val allowCreate: Boolean,
    private val onPick: (File) -> Unit,
) {
    private var current: File? = null   // null = Übersicht der Speicherorte
    private lateinit var dialog: AlertDialog
    private lateinit var pathView: TextView
    private lateinit var listView: ListView
    private val entries = ArrayList<Pair<String, File?>>() // Anzeigename → Ziel (null = nach oben)

    private fun volumes(): List<Pair<String, File>> {
        val out = ArrayList<Pair<String, File>>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sm = activity.getSystemService(StorageManager::class.java)
            for (v in sm.storageVolumes) {
                val d = v.directory ?: continue
                out.add(v.getDescription(activity) to d)
            }
        } else {
            out.add(activity.getString(R.string.internal_storage) to Environment.getExternalStorageDirectory())
            ContextCompat.getExternalFilesDirs(activity, null).drop(1).filterNotNull().forEach { f ->
                val root = f.absolutePath.substringBefore("/Android/")
                out.add(activity.getString(R.string.sd_card) to File(root))
            }
        }
        return out
    }

    fun show() {
        val v = LayoutInflater.from(activity).inflate(R.layout.dialog_folder_browser, null)
        pathView = v.findViewById(R.id.fbPath)
        listView = v.findViewById(R.id.fbList)
        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setView(v)
            .setPositiveButton(R.string.choose_this_folder, null)
            .setNegativeButton(R.string.cancel, null)
        if (allowCreate) builder.setNeutralButton(R.string.new_folder, null)
        dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                current?.let { onPick(it); dialog.dismiss() }
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener { createFolder() }
            refresh()
        }
        listView.setOnItemClickListener { _, _, pos, _ ->
            val target = entries[pos].second
            current = if (entries[pos].first == UP) current?.parentFile?.takeIf { canGoUpTo(it) } else target
            refresh()
        }
        dialog.show()
    }

    private fun canGoUpTo(f: File): Boolean = f.canRead() && f.listFiles() != null

    private fun refresh() {
        entries.clear()
        val cur = current
        if (cur == null) {
            pathView.text = activity.getString(R.string.storage_locations)
            volumes().forEach { entries.add(it.first to it.second) }
        } else {
            pathView.text = cur.absolutePath
            entries.add(UP to null)
            val dirs = (cur.listFiles { f -> f.isDirectory } ?: emptyArray())
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            dirs.forEach { entries.add(it.name to it) }
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = cur != null
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.isEnabled = cur != null
        listView.adapter = object : ArrayAdapter<Pair<String, File?>>(activity, R.layout.item_folder, entries) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = convertView ?: LayoutInflater.from(activity).inflate(R.layout.item_folder, parent, false)
                val (name, file) = entries[position]
                row.findViewById<TextView>(R.id.fName).text =
                    if (name == UP) activity.getString(R.string.parent_folder) else name
                val icon = row.findViewById<ImageView>(R.id.fIcon)
                when {
                    name == UP -> { icon.setImageResource(R.drawable.ic_arrow_up); icon.imageTintList = null }
                    current == null -> { icon.setImageResource(R.drawable.ic_storage); icon.imageTintList = null }
                    else -> {
                        icon.setImageResource(R.drawable.ic_folder)
                        icon.imageTintList = ContextCompat.getColorStateList(activity, R.color.folder_amber)
                    }
                }
                return row
            }
        }
    }

    private fun createFolder() {
        val cur = current ?: return
        val input = EditText(activity).apply { hint = activity.getString(R.string.folder_name); setSingleLine() }
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val wrap = android.widget.FrameLayout(activity).apply { setPadding(pad, pad / 2, pad, 0); addView(input) }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.new_folder)
            .setView(wrap)
            .setPositiveButton(R.string.create) { _, _ ->
                val name = input.text.toString().trim().replace("/", "_")
                if (name.isNotEmpty()) {
                    val f = File(cur, name)
                    if (f.mkdirs() || f.isDirectory) { current = f; refresh() }
                    else Toast.makeText(activity, R.string.folder_not_created, Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object { private const val UP = "\u0000up" }
}
