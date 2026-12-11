package app.treeviewer

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager

class Prefs(context: Context) {
    val sp: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context.applicationContext)

    /** "content://…" (SAF-Baum) oder "file:///…" (Pfad bei Vollzugriff). */
    var outputFolder: String?
        get() = sp.getString(KEY_OUTPUT, null)
        set(v) = sp.edit().putString(KEY_OUTPUT, v).apply()

    var lastSource: String?
        get() = sp.getString(KEY_LAST_SOURCE, null)
        set(v) = sp.edit().putString(KEY_LAST_SOURCE, v).apply()

    val defaultFormats: Set<String>
        get() = sp.getStringSet(KEY_FORMATS, DEFAULT_FORMATS) ?: DEFAULT_FORMATS

    val filePrefix: String
        get() = sp.getString(KEY_PREFIX, DEFAULT_PREFIX)?.trim()?.ifEmpty { DEFAULT_PREFIX } ?: DEFAULT_PREFIX

    val showSizes: Boolean get() = sp.getBoolean(KEY_SIZES, true)
    val showDates: Boolean get() = sp.getBoolean(KEY_DATES, false)
    val foldersOnly: Boolean get() = sp.getBoolean(KEY_FOLDERS_ONLY, false)
    val includeHidden: Boolean get() = sp.getBoolean(KEY_HIDDEN, false)
    val logKeep: Int get() = sp.getString(KEY_LOG_KEEP, "30")?.toIntOrNull() ?: 30

    var askedNotifications: Boolean
        get() = sp.getBoolean(KEY_ASKED_NOTIF, false)
        set(v) = sp.edit().putBoolean(KEY_ASKED_NOTIF, v).apply()

    /** Wurde die Start-Sprache der Ausgabe nach der Installation schon gesetzt? */
    var languageInitialized: Boolean
        get() = sp.getBoolean(KEY_LANG_INIT, false)
        set(v) = sp.edit().putBoolean(KEY_LANG_INIT, v).apply()

    /** GitHub-Ausgabe: Wurde der Sprachwahl-Bildschirm beim ersten Start bestätigt? */
    var languageChosen: Boolean
        get() = sp.getBoolean(KEY_LANG_CHOSEN, false)
        set(v) = sp.edit().putBoolean(KEY_LANG_CHOSEN, v).apply()

    /** Setzt die Berichts- und Exporteinstellungen auf die Standardwerte zurück. */
    fun resetExportSettings() {
        sp.edit()
            .remove(KEY_FORMATS).remove(KEY_PREFIX).remove(KEY_SIZES).remove(KEY_DATES)
            .remove(KEY_FOLDERS_ONLY).remove(KEY_HIDDEN)
            .apply()
    }

    companion object {
        const val KEY_OUTPUT = "output_folder"
        const val KEY_LAST_SOURCE = "last_source"
        const val KEY_FORMATS = "default_formats"
        const val KEY_PREFIX = "file_prefix"
        const val KEY_SIZES = "show_sizes"
        const val KEY_DATES = "show_dates"
        const val KEY_FOLDERS_ONLY = "folders_only"
        const val KEY_HIDDEN = "include_hidden"
        const val KEY_ALL_FILES = "all_files_access"
        const val KEY_LOG_KEEP = "log_keep"
        const val KEY_LOG_MINUTES = "log_minutes_after_start"
        const val KEY_LOG_PERMANENT = "log_permanent"
        const val KEY_LOG_NOW = "log_now"
        const val KEY_LOG_STATUS = "log_status"
        const val KEY_LOG_OPEN = "log_open"
        const val KEY_LANGUAGE = "language"
        const val KEY_ASKED_NOTIF = "asked_notif"
        const val KEY_LANG_INIT = "language_initialized"
        const val KEY_LANG_CHOSEN = "language_chosen"

        const val DEFAULT_PREFIX = "TreeViewer"
        val DEFAULT_FORMATS = setOf("txt", "pdf")
    }
}
