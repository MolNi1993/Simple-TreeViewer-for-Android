package app.treeviewer

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/** Die 11 Sprachen der Oberfläche und das Umschalten der App-Sprache. */
object Lang {
    class Language(val tag: String, val nativeName: String) {
        val language: String get() = tag.substringBefore('-')
    }

    /** Reihenfolge wie im Standardfeature-Katalog: Deutsch zuerst, danach die übrigen 10. */
    val ALL = listOf(
        Language("de", "Deutsch"),
        Language("en", "English"),
        Language("zh-CN", "中文（普通话）"),
        Language("hi", "हिन्दी"),
        Language("es", "Español"),
        Language("fr", "Français"),
        Language("ar", "العربية"),
        Language("bn", "বাংলা"),
        Language("pt", "Português"),
        Language("ru", "Русский"),
        Language("ur", "اردو"),
    )

    fun byTag(tag: String): Language? =
        ALL.firstOrNull { it.tag.equals(tag, true) } ?: ALL.firstOrNull { it.language == tag.substringBefore('-') }

    private var appContext: Context? = null

    fun init(context: Context) { appContext = context.applicationContext }

    /**
     * Aktuell gesetzte App-Sprache (oder null, wenn die Systemsprache gilt).
     * Unter Android 13+ liefert AppCompat sie nur, solange ein Fenster offen ist – für den
     * Hintergrunddienst wird sie dann direkt beim System nachgelesen.
     */
    fun appLocale(): Locale? = try {
        val l = AppCompatDelegate.getApplicationLocales()
        if (!l.isEmpty) l[0]
        else if (Build.VERSION.SDK_INT >= 33) {
            appContext?.getSystemService(LocaleManager::class.java)?.applicationLocales
                ?.takeIf { !it.isEmpty }?.get(0)
        } else null
    } catch (e: Throwable) { null }

    /** Sprache, in der die Oberfläche gerade erscheint (eine der 11). */
    fun current(context: Context): Language {
        val loc = appLocale() ?: context.resources.configuration.locales[0]
        return byTag(loc.toLanguageTag()) ?: ALL[0]
    }

    /** Sprache für Zahlen- und Datumsformate. */
    fun locale(): Locale = appLocale() ?: Locale.getDefault()

    fun apply(tag: String) {
        DebugLog.i("UI language set: $tag")
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    /**
     * Kontext in der gewählten App-Sprache – für Dienst, Benachrichtigungen und Berichte,
     * die unter Android 8–12 sonst die Systemsprache verwenden würden.
     */
    fun localized(context: Context): Context {
        val loc = appLocale() ?: return context
        val conf = Configuration(context.resources.configuration)
        conf.setLocales(LocaleList(loc))
        return context.createConfigurationContext(conf)
    }
}
