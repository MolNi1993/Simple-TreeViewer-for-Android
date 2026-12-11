package app.treeviewer

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.test.core.app.ApplicationProvider
import app.treeviewer.export.ReportTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LanguageTest {
    private fun ctx(tag: String): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val conf = Configuration(base.resources.configuration)
        conf.setLocales(LocaleList(Locale.forLanguageTag(tag)))
        return base.createConfigurationContext(conf)
    }

    @Test fun elevenLanguagesAllTranslated() {
        assertEquals(11, Lang.ALL.size)
        val german = ctx("de").getString(R.string.quit)
        assertEquals("Beenden", german)
        val seen = HashSet<String>()
        for (l in Lang.ALL) {
            val c = ctx(l.tag)
            val quit = c.getString(R.string.quit)
            if (l.tag != "de") assertNotEquals(l.tag, german, quit)
            seen.add(c.getString(R.string.lang_pick_title))
            // Format-Platzhalter funktionieren in jeder Sprache
            assertTrue(l.tag, c.getString(R.string.remaining, "1:00").contains("1:00"))
            assertTrue(l.tag, c.resources.getQuantityString(R.plurals.n_files, 5, "5").contains("5"))
        }
        assertEquals(11, seen.size)
    }

    @Test fun pluralsFollowLanguageRules() {
        val ru = ctx("ru").resources
        assertEquals("1 файл", ru.getQuantityString(R.plurals.n_files, 1, "1"))
        assertEquals("3 файла", ru.getQuantityString(R.plurals.n_files, 3, "3"))
        assertEquals("7 файлов", ru.getQuantityString(R.plurals.n_files, 7, "7"))
        assertEquals("ملفان", ctx("ar").resources.getQuantityString(R.plurals.n_files, 2, "2"))
        assertEquals("1 Datei", ctx("de").resources.getQuantityString(R.plurals.n_files, 1, "1"))
        assertEquals("2 files", ctx("en").resources.getQuantityString(R.plurals.n_files, 2, "2"))
    }

    @Test fun reportTextsLocalized() {
        assertEquals("Page 2 of 5", ReportTexts.from(ctx("en")).page(2, 5).replace(Regex("[^\\x00-\\x7F]"), ""))
        assertEquals("Directory tree", ReportTexts.from(ctx("en")).title)
        assertEquals("Arborescence", ReportTexts.from(ctx("fr")).title)
    }
}
