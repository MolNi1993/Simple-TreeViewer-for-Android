package app.treeviewer.ui

import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.text.InputType
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.preference.CheckBoxPreference
import androidx.preference.EditTextPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import app.treeviewer.App
import app.treeviewer.DebugLog
import app.treeviewer.Fmt
import app.treeviewer.Lang
import app.treeviewer.Locations
import app.treeviewer.LogPolicy
import app.treeviewer.Prefs
import app.treeviewer.R
import com.google.android.material.appbar.AppBarLayout
import com.google.android.material.appbar.MaterialToolbar

fun AppCompatActivity.setupSubScreen(title: String) {
    val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
    toolbar.title = title
    toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
    toolbar.setNavigationContentDescription(R.string.back)
    toolbar.setNavigationOnClickListener { finish() }
    val appbar = findViewById<AppBarLayout>(R.id.appbar)
    ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        appbar.updatePadding(top = bars.top)
        v.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
        insets
    }
}

class SettingsActivity : AppCompatActivity() {
    lateinit var chooser: FolderChooser

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        chooser = FolderChooser(this)
        setupSubScreen(getString(R.string.settings))
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction().replace(R.id.container, SettingsFragment()).commit()
        }
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        private lateinit var prefs: Prefs
        private val languageItems = ArrayList<CheckBoxPreference>()
        private var languagesExpanded = false

        private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            DebugLog.d("Setting changed: $key")
            if (key == Prefs.KEY_LOG_MINUTES || key == Prefs.KEY_LOG_PERMANENT) {
                DebugLog.settingsChanged()
                updateSummaries()
            }
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.preferences, rootKey)
            prefs = Prefs(requireContext())
            languagesExpanded = savedInstanceState?.getBoolean(STATE_LANG_EXPANDED) ?: false
            buildLanguageList()

            findPreference<Preference>(Prefs.KEY_OUTPUT)?.setOnPreferenceClickListener {
                (requireActivity() as SettingsActivity).chooser.chooseOutput { loc ->
                    prefs.outputFolder = loc
                    DebugLog.i("Default output folder set")
                    updateSummaries()
                }
                true
            }
            findPreference<Preference>(Prefs.KEY_ALL_FILES)?.setOnPreferenceClickListener {
                (requireActivity() as SettingsActivity).chooser.openAllFilesSettings()
                true
            }
            findPreference<SwitchPreferenceCompat>(Prefs.KEY_LOG_NOW)?.setOnPreferenceChangeListener { _, v ->
                DebugLog.setManual(v as Boolean)
                view?.post { updateSummaries() }
                true
            }
            findPreference<EditTextPreference>(Prefs.KEY_LOG_MINUTES)?.apply {
                setOnBindEditTextListener { it.inputType = InputType.TYPE_CLASS_NUMBER; it.setSelection(it.text.length) }
                setOnPreferenceChangeListener { _, v ->
                    val ok = (v as String).trim().toIntOrNull()?.let { it in 0..LogPolicy.MAX_MINUTES } ?: false
                    ok
                }
            }
            findPreference<Preference>(Prefs.KEY_LOG_OPEN)?.setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), DebugLogActivity::class.java)); true
            }
        }

        override fun onSaveInstanceState(outState: Bundle) {
            super.onSaveInstanceState(outState)
            outState.putBoolean(STATE_LANG_EXPANDED, languagesExpanded)
        }

        /** Sprachauswahl: Kopfzeile + 11 Einträge, standardmäßig eingeklappt. */
        private fun buildLanguageList() {
            val cat = findPreference<PreferenceCategory>(KEY_CAT_LANGUAGE) ?: return
            val header = findPreference<Preference>(Prefs.KEY_LANGUAGE) ?: return
            val current = Lang.current(requireContext())
            languageItems.clear()
            Lang.ALL.forEachIndexed { i, lang ->
                val item = CheckBoxPreference(requireContext()).apply {
                    key = "lang_${lang.tag}"
                    title = lang.nativeName
                    isPersistent = false
                    isChecked = lang.tag == current.tag
                    isIconSpaceReserved = true
                    order = i + 1
                    isVisible = languagesExpanded
                    setOnPreferenceChangeListener { _, _ ->
                        if (lang.tag != Lang.current(requireContext()).tag) {
                            languagesExpanded = false
                            Lang.apply(lang.tag)          // Oberfläche wird in der neuen Sprache neu aufgebaut
                            App.createChannels(requireContext())
                        }
                        false
                    }
                }
                cat.addPreference(item)
                languageItems.add(item)
            }
            header.order = 0
            header.setOnPreferenceClickListener {
                languagesExpanded = !languagesExpanded
                languageItems.forEach { it.isVisible = languagesExpanded }
                updateLanguageHeader()
                true
            }
            updateLanguageHeader()
        }

        private fun updateLanguageHeader() {
            val header = findPreference<Preference>(Prefs.KEY_LANGUAGE) ?: return
            val arrow = if (languagesExpanded) "▾" else "▸"
            header.summary = "${Lang.current(requireContext()).nativeName}   $arrow " +
                    getString(if (languagesExpanded) R.string.pref_language_collapse else R.string.pref_language_expand)
        }

        override fun onResume() {
            super.onResume()
            prefs.sp.registerOnSharedPreferenceChangeListener(listener)
            findPreference<SwitchPreferenceCompat>(Prefs.KEY_LOG_NOW)?.isChecked = DebugLog.manual
            updateSummaries()
        }

        override fun onPause() {
            prefs.sp.unregisterOnSharedPreferenceChangeListener(listener)
            super.onPause()
        }

        private fun updateSummaries() {
            val ctx = context ?: return
            findPreference<Preference>(Prefs.KEY_OUTPUT)?.summary =
                prefs.outputFolder?.let {
                    Locations.displayPath(it) + if (Locations.isWritable(ctx, it)) "" else "\n" + getString(R.string.output_no_write_access)
                } ?: getString(R.string.not_set_tap)
            findPreference<Preference>(Prefs.KEY_ALL_FILES)?.summary =
                getString(if (Locations.hasAllFilesAccess(ctx)) R.string.all_files_granted else R.string.all_files_not_granted)
            findPreference<Preference>(Prefs.KEY_LOG_STATUS)?.summary = DebugLog.describe(ctx)
            findPreference<EditTextPreference>(Prefs.KEY_LOG_MINUTES)?.let { p ->
                val m = LogPolicy.parseMinutes(p.text)
                p.summary = if (m == 0) getString(R.string.pref_log_minutes_zero)
                            else getString(R.string.pref_log_minutes_sum, Fmt.num(m))
            }
        }

        companion object {
            private const val KEY_CAT_LANGUAGE = "cat_language"
            private const val STATE_LANG_EXPANDED = "lang_expanded"
        }
    }
}
