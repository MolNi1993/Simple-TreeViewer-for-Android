package app.treeviewer.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import app.treeviewer.App
import app.treeviewer.BuildConfig
import app.treeviewer.DebugLog
import app.treeviewer.Fmt
import app.treeviewer.Lang
import app.treeviewer.Locations
import app.treeviewer.Prefs
import app.treeviewer.R
import app.treeviewer.export.ExportFormat
import app.treeviewer.export.ReportOptions
import app.treeviewer.model.Check
import app.treeviewer.model.TreeNode
import app.treeviewer.work.ExportRequest
import app.treeviewer.work.JobKind
import app.treeviewer.work.ScanResult
import app.treeviewer.work.TreeWorkService
import app.treeviewer.work.WorkRepository
import app.treeviewer.work.WorkState
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.radiobutton.MaterialRadioButton
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var chooser: FolderChooser
    private lateinit var adapter: TreeAdapter

    private lateinit var toolbar: MaterialToolbar
    private lateinit var progressCard: MaterialCardView
    private lateinit var progressTitle: TextView
    private lateinit var progressPercent: TextView
    private lateinit var progressDetail: TextView
    private lateinit var progressTime: TextView
    private lateinit var progressBar: LinearProgressIndicator
    private lateinit var infoCard: MaterialCardView
    private lateinit var infoPath: TextView
    private lateinit var infoStats: TextView
    private lateinit var infoSelection: TextView
    private lateinit var tree: RecyclerView
    private lateinit var emptyView: View
    private lateinit var emptyRescan: MaterialButton
    private lateinit var fab: ExtendedFloatingActionButton

    private var shownRoot: TreeNode? = null
    private var ticker: Job? = null
    private var quitting = false

    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        DebugLog.i("Notification permission: ${if (ok) "granted" else "denied"}")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        // Erster Start nach der Installation: Start-Sprache der Ausgabe setzen (privat: Deutsch, GitHub: Englisch)
        if (!prefs.languageInitialized) {
            prefs.languageInitialized = true
            if (Lang.appLocale() == null) Lang.apply(BuildConfig.DEFAULT_LANGUAGE)
        }
        // GitHub-Ausgabe: beim ersten Start zuerst den Sprachwahl-Bildschirm zeigen
        if (BuildConfig.LANGUAGE_PICKER_ON_FIRST_START && !prefs.languageChosen) {
            startActivity(Intent(this, LanguageActivity::class.java))
            finish()
            return
        }

        setContentView(R.layout.activity_main)
        chooser = FolderChooser(this)
        App.createChannels(this)

        toolbar = findViewById(R.id.toolbar)
        progressCard = findViewById(R.id.progressCard)
        progressTitle = findViewById(R.id.progressTitle)
        progressPercent = findViewById(R.id.progressPercent)
        progressDetail = findViewById(R.id.progressDetail)
        progressTime = findViewById(R.id.progressTime)
        progressBar = findViewById(R.id.progressBar)
        infoCard = findViewById(R.id.infoCard)
        infoPath = findViewById(R.id.infoPath)
        infoStats = findViewById(R.id.infoStats)
        infoSelection = findViewById(R.id.infoSelection)
        tree = findViewById(R.id.tree)
        emptyView = findViewById(R.id.emptyView)
        emptyRescan = findViewById(R.id.emptyRescan)
        fab = findViewById(R.id.fab)

        applyInsets()

        toolbar.inflateMenu(R.menu.menu_main)
        toolbar.setOnMenuItemClickListener { onMenu(it.itemId); true }

        adapter = TreeAdapter(onSelectionChanged = ::updateSelectionInfo, onLongPress = ::showNodeMenu)
        tree.layoutManager = LinearLayoutManager(this)
        tree.adapter = adapter
        tree.itemAnimator?.changeDuration = 0
        tree.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dy > 12 && fab.isExtended) fab.shrink() else if (dy < -12 && !fab.isExtended) fab.extend()
            }
        })

        findViewById<MaterialButton>(R.id.emptyChoose).setOnClickListener { chooseSource() }
        emptyRescan.setOnClickListener { prefs.lastSource?.let { startScan(it) } }
        findViewById<MaterialButton>(R.id.progressCancel).setOnClickListener {
            TreeWorkService.cancel(this)
        }
        findViewById<MaterialButton>(R.id.btnReset).setOnClickListener { confirmReset() }
        findViewById<MaterialButton>(R.id.btnQuit).setOnClickListener { confirmQuit() }
        fab.setOnClickListener { showExportDialog() }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { WorkRepository.result.collect { showResult(it) } }
                launch { WorkRepository.state.collect { renderState(it) } }
            }
        }

        askNotificationPermission()
        DebugLog.d("MainActivity created")
    }

    override fun onResume() {
        super.onResume()
        if (!::emptyRescan.isInitialized) return
        emptyRescan.visibility = if (prefs.lastSource != null && WorkRepository.result.value == null) View.VISIBLE else View.GONE
    }

    private fun applyInsets() {
        val appbar = findViewById<AppBarLayout>(R.id.appbar)
        val bottomBar = findViewById<View>(R.id.bottomBar)
        val barPad = bottomBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            appbar.updatePadding(top = bars.top, left = bars.left, right = bars.right)
            tree.updatePadding(left = bars.left, right = bars.right)
            bottomBar.updatePadding(bottom = barPad + bars.bottom, left = bars.left + 12.dp, right = bars.right + 12.dp)
            insets
        }
    }

    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && !prefs.askedNotifications &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.askedNotifications = true
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // --------------------------------------------------------------------- Menü
    private fun onMenu(id: Int) {
        val hasTree = adapter.root != null
        when (id) {
            R.id.action_choose -> chooseSource()
            R.id.action_rescan -> {
                val src = WorkRepository.result.value?.source ?: prefs.lastSource
                if (src != null) startScan(src) else chooseSource()
            }
            R.id.action_export -> showExportDialog()
            R.id.action_expand_all -> if (hasTree) confirmExpandAll()
            R.id.action_collapse_all -> if (hasTree) adapter.setExpandedAll(false)
            R.id.action_select_all -> if (hasTree) adapter.selectAll(Check.ALL)
            R.id.action_select_none -> if (hasTree) adapter.selectAll(Check.NONE)
            R.id.action_debug_log -> startActivity(Intent(this, DebugLogActivity::class.java))
            R.id.action_settings -> startActivity(Intent(this, SettingsActivity::class.java))
            R.id.action_about -> showAbout()
        }
    }

    private fun confirmExpandAll() {
        val total = adapter.root?.let { it.dirCount + it.fileCount } ?: 0
        if (total > 50_000) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.expand_all)
                .setMessage(getString(R.string.expand_all_warning, Fmt.num(total)))
                .setPositiveButton(R.string.expand) { _, _ -> adapter.setExpandedAll(true) }
                .setNegativeButton(R.string.cancel, null)
                .show()
        } else adapter.setExpandedAll(true)
    }

    private fun showAbout() {
        MaterialAlertDialogBuilder(this)
            .setIcon(R.mipmap.ic_launcher)
            .setTitle("${getString(R.string.app_name)} ${BuildConfig.VERSION_NAME}")
            .setMessage(getString(R.string.about_text))
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    // --------------------------------------------------------------------- Zurücksetzen / Beenden
    private fun confirmReset() {
        val v = LayoutInflater.from(this).inflate(R.layout.dialog_reset, null)
        val cbSettings = v.findViewById<MaterialCheckBox>(R.id.cbResetSettings)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reset_title)
            .setView(v)
            .setPositiveButton(R.string.reset) { _, _ -> doReset(cbSettings.isChecked) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun doReset(settingsToo: Boolean) {
        if (WorkRepository.isBusy) TreeWorkService.cancel(this)
        WorkRepository.clear()
        prefs.lastSource = null
        prefs.outputFolder = null
        if (settingsToo) prefs.resetExportSettings()
        val released = Locations.releaseAllPermissions(this)
        shownRoot = null
        adapter.setRoot(null)
        showResult(null)
        emptyRescan.visibility = View.GONE
        DebugLog.i("Reset: tree, selection, folders cleared; $released folder grants released; settings=$settingsToo")
        toast(getString(R.string.reset_done))
    }

    private fun confirmQuit() {
        if (WorkRepository.isBusy) {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.quit_title)
                .setMessage(R.string.quit_running)
                .setPositiveButton(R.string.quit) { _, _ -> quitApp() }
                .setNegativeButton(R.string.cancel, null)
                .show()
        } else quitApp()
    }

    /** Bricht laufende Arbeit ab und beendet die App vollständig (auch den Hintergrunddienst). */
    private fun quitApp() {
        if (quitting) return
        quitting = true
        DebugLog.i("Quit requested by user")
        lifecycleScope.launch {
            if (WorkRepository.isBusy) {
                TreeWorkService.cancel(this@MainActivity)
                // kurz warten, damit unvollständige Ausgabedateien entfernt werden
                val until = SystemClock.elapsedRealtime() + 3000
                while (WorkRepository.isBusy && SystemClock.elapsedRealtime() < until) delay(100)
            }
            TreeWorkService.stop(this@MainActivity)
            WorkRepository.clear()
            DebugLog.flushBlocking()
            finishAndRemoveTask()
            delay(300)
            Process.killProcess(Process.myPid())
        }
    }

    // --------------------------------------------------------------------- Scan
    private fun chooseSource() {
        if (WorkRepository.isBusy) { toast(getString(R.string.busy)); return }
        chooser.chooseSource { startScan(it) }
    }

    private fun startScan(source: String) {
        if (WorkRepository.isBusy) { toast(getString(R.string.busy)); return }
        DebugLog.i("Starting scan service")
        TreeWorkService.startScan(this, source)
    }

    private fun showResult(r: ScanResult?) {
        if (r == null) {
            infoCard.visibility = View.GONE
            fab.visibility = View.GONE
            emptyView.visibility = View.VISIBLE
            tree.visibility = View.GONE
            toolbar.subtitle = null
            if (shownRoot != null) { shownRoot = null; adapter.setRoot(null) }
            return
        }
        emptyView.visibility = View.GONE
        tree.visibility = View.VISIBLE
        infoCard.visibility = View.VISIBLE
        fab.visibility = View.VISIBLE
        if (shownRoot !== r.root) {
            shownRoot = r.root
            adapter.setRoot(r.root)
        } else adapter.rebuild()
        toolbar.subtitle = r.root.name
        infoPath.text = r.sourcePath
        val parts = arrayListOf(
            resources.getQuantityString(R.plurals.n_folders, r.root.dirCount, Fmt.num(r.root.dirCount)),
            resources.getQuantityString(R.plurals.n_files, r.root.fileCount, Fmt.num(r.root.fileCount)),
            Fmt.size(r.root.size),
            getString(R.string.scan_time, Fmt.duration(r.durationMs)),
        )
        if (r.errors > 0) parts.add(getString(R.string.n_unreadable, Fmt.num(r.errors)))
        infoStats.text = parts.joinToString(" · ")
        updateSelectionInfo()
    }

    private fun updateSelectionInfo() {
        val root = adapter.root ?: return
        val (d, f) = TreeNode.countSelection(root)
        infoSelection.text = if (d + f == 0) getString(R.string.no_selection)
        else getString(R.string.selection_info,
            resources.getQuantityString(R.plurals.n_folders, d, Fmt.num(d)),
            resources.getQuantityString(R.plurals.n_files, f, Fmt.num(f)))
    }

    private fun showNodeMenu(node: TreeNode, anchor: View) {
        val pm = PopupMenu(this, anchor)
        pm.menu.add(0, 1, 0, if (node.isDir) R.string.node_select_branch else R.string.node_select_file)
        pm.menu.add(0, 2, 1, if (node.isDir) R.string.node_export_branch else R.string.node_export_selection)
        if (node.isDir) pm.menu.add(0, 3, 2, R.string.node_expand_below)
        pm.menu.add(0, 4, 3, R.string.node_copy_path)
        pm.setOnMenuItemClickListener {
            when (it.itemId) {
                1 -> adapter.selectOnly(node)
                2 -> { adapter.selectOnly(node); showExportDialog(forceSelection = true) }
                3 -> adapter.expandSubtree(node)
                4 -> {
                    val base = WorkRepository.result.value?.sourcePath?.substringBeforeLast('/') ?: ""
                    val full = if (base.isEmpty()) node.path else "$base/${node.path}"
                    getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(ClipData.newPlainText("path", full))
                    toast(getString(R.string.path_copied))
                }
            }
            true
        }
        pm.show()
    }

    // --------------------------------------------------------------------- Zustand / Fortschritt
    private fun renderState(s: WorkState) {
        when (s) {
            is WorkState.Running -> {
                progressCard.visibility = View.VISIBLE
                progressTitle.text = s.title
                progressDetail.text = s.detail
                if (s.progress < 0) {
                    if (!progressBar.isIndeterminate) {
                        progressBar.visibility = View.INVISIBLE
                        progressBar.isIndeterminate = true
                        progressBar.visibility = View.VISIBLE
                    }
                    progressPercent.text = ""
                } else {
                    if (progressBar.isIndeterminate) {
                        progressBar.visibility = View.INVISIBLE
                        progressBar.isIndeterminate = false
                        progressBar.visibility = View.VISIBLE
                    }
                    progressBar.max = s.max.coerceAtLeast(1)
                    progressBar.setProgressCompat(s.progress.coerceIn(0, progressBar.max), true)
                    progressPercent.text = "${Fmt.num(s.progress.toLong() * 100 / s.max.coerceAtLeast(1))} %"
                }
                renderTimes(s)
                startTicker()
                fab.isEnabled = false
            }
            is WorkState.Done -> {
                stopTicker()
                progressCard.visibility = View.GONE
                fab.isEnabled = true
                val sb = Snackbar.make(findViewById(R.id.root), s.message, Snackbar.LENGTH_LONG)
                if (s.kind == JobKind.EXPORT && s.outputs.isNotEmpty()) {
                    sb.duration = 8000
                    if (s.outputs.size == 1) sb.setAction(R.string.open) { openFile(s.outputs[0].first) }
                    else sb.setAction(R.string.share) { shareFiles(s.outputs.map { it.first }) }
                }
                sb.anchorView = if (fab.visibility == View.VISIBLE) fab else findViewById(R.id.bottomBar)
                sb.show()
                WorkRepository.acknowledge()
            }
            is WorkState.Failed -> {
                stopTicker()
                progressCard.visibility = View.GONE
                fab.isEnabled = true
                Snackbar.make(findViewById(R.id.root), s.message, 6000).apply {
                    if (s.kind == JobKind.SCAN) setAction(R.string.choose_folder) { chooseSource() }
                    anchorView = if (fab.visibility == View.VISIBLE) fab else findViewById(R.id.bottomBar)
                }.show()
                WorkRepository.acknowledge()
            }
            WorkState.Idle -> {
                stopTicker()
                progressCard.visibility = View.GONE
                fab.isEnabled = true
            }
        }
    }

    /** Vergangene Zeit und geschätzte Restzeit. */
    private fun renderTimes(s: WorkState.Running) {
        val now = SystemClock.elapsedRealtime()
        val sb = StringBuilder(getString(R.string.elapsed, Fmt.clock(s.elapsedMs(now))))
        sb.append("  ·  ")
        val rem = s.remainingMs(now)
        sb.append(if (rem != null) getString(R.string.remaining, Fmt.clock(rem)) else getString(R.string.remaining_unknown))
        progressTime.text = sb
    }

    /** Aktualisiert die Zeitangaben jede Sekunde, auch wenn gerade kein neuer Fortschritt gemeldet wird. */
    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    (WorkRepository.state.value as? WorkState.Running)?.let { renderTimes(it) }
                    delay(1000)
                }
            }
        }
    }

    private fun stopTicker() { ticker?.cancel(); ticker = null }

    private fun mimeOf(uri: Uri): String {
        val name = uri.lastPathSegment ?: ""
        return ExportFormat.fromExt(name.substringAfterLast('.', "").lowercase())?.mime
            ?: contentResolver.getType(uri) ?: "*/*"
    }

    private fun openFile(uri: Uri) {
        try {
            val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(uri))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(i, getString(R.string.open_with)))
        } catch (e: Exception) {
            DebugLog.w("File could not be opened", e)
            toast(getString(R.string.no_app_to_open))
        }
    }

    private fun shareFiles(uris: List<Uri>) {
        val i = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(i, getString(R.string.share_reports)))
    }

    // --------------------------------------------------------------------- Export-Dialog
    private fun showExportDialog(forceSelection: Boolean = false) {
        val result = WorkRepository.result.value
        if (result == null) { toast(getString(R.string.scan_first)); return }
        if (WorkRepository.isBusy) { toast(getString(R.string.busy)); return }

        val v = LayoutInflater.from(this).inflate(R.layout.dialog_export, null)
        val cbTxt = v.findViewById<MaterialCheckBox>(R.id.cbTxt)
        val cbDocx = v.findViewById<MaterialCheckBox>(R.id.cbDocx)
        val cbPdf = v.findViewById<MaterialCheckBox>(R.id.cbPdf)
        val rbAll = v.findViewById<MaterialRadioButton>(R.id.rbAll)
        val rbSel = v.findViewById<MaterialRadioButton>(R.id.rbSel)
        val swSizes = v.findViewById<MaterialSwitch>(R.id.swSizes)
        val swDates = v.findViewById<MaterialSwitch>(R.id.swDates)
        val swFolders = v.findViewById<MaterialSwitch>(R.id.swFoldersOnly)
        val etName = v.findViewById<TextInputEditText>(R.id.etName)
        val tvOut = v.findViewById<TextView>(R.id.tvOut)
        val btnOut = v.findViewById<MaterialButton>(R.id.btnOut)
        val cbSaveDefault = v.findViewById<MaterialCheckBox>(R.id.cbSaveDefault)

        val defaults = prefs.defaultFormats
        cbTxt.isChecked = "txt" in defaults
        cbDocx.isChecked = "docx" in defaults
        cbPdf.isChecked = "pdf" in defaults

        val (selD, selF) = TreeNode.countSelection(result.root)
        val hasSelection = selD + selF > 0
        rbSel.text = if (hasSelection) getString(R.string.exp_scope_sel_count,
            resources.getQuantityString(R.plurals.n_folders, selD, Fmt.num(selD)),
            resources.getQuantityString(R.plurals.n_files, selF, Fmt.num(selF)))
        else getString(R.string.exp_scope_sel_none)
        rbSel.isEnabled = hasSelection
        if (hasSelection && (forceSelection || result.root.check == Check.PARTIAL)) rbSel.isChecked = true
        else rbAll.isChecked = true

        swSizes.isChecked = prefs.showSizes
        swDates.isChecked = prefs.showDates
        swFolders.isChecked = prefs.foldersOnly

        val safeRoot = result.root.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(40)
        etName.setText("${prefs.filePrefix}_$safeRoot")

        var outFolder: String? = prefs.outputFolder
        fun renderOut() {
            tvOut.text = outFolder?.let { Locations.displayPath(it) } ?: getString(R.string.not_set_choose)
        }
        renderOut()
        btnOut.setOnClickListener { chooser.chooseOutput { outFolder = it; renderOut() } }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.export_title)
            .setView(v)
            .setPositiveButton(R.string.export, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val formats = buildList {
                    if (cbTxt.isChecked) add(ExportFormat.TXT)
                    if (cbDocx.isChecked) add(ExportFormat.DOCX)
                    if (cbPdf.isChecked) add(ExportFormat.PDF)
                }
                if (formats.isEmpty()) { toast(getString(R.string.choose_format)); return@setOnClickListener }
                val out = outFolder
                if (out == null) {
                    toast(getString(R.string.choose_output))
                    chooser.chooseOutput { outFolder = it; renderOut() }
                    return@setOnClickListener
                }
                if (!Locations.isWritable(this, out)) {
                    toast(getString(R.string.output_not_writable))
                    chooser.chooseOutput { outFolder = it; renderOut() }
                    return@setOnClickListener
                }
                if (cbSaveDefault.isChecked) prefs.outputFolder = out
                val base = etName.text?.toString()?.trim()?.replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    ?.ifEmpty { null } ?: "${prefs.filePrefix}_$safeRoot"
                val req = ExportRequest(
                    formats = formats,
                    options = ReportOptions(
                        selectionOnly = rbSel.isChecked,
                        showSizes = swSizes.isChecked,
                        showDates = swDates.isChecked,
                        foldersOnly = swFolders.isChecked,
                    ),
                    outputFolder = out,
                    baseName = base,
                )
                TreeWorkService.startExport(this, req)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
