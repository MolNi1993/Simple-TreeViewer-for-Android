package app.treeviewer

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import app.treeviewer.scan.TreeScanner
import app.treeviewer.ui.DebugLogActivity
import app.treeviewer.ui.LanguageActivity
import app.treeviewer.ui.MainActivity
import app.treeviewer.ui.SettingsActivity
import app.treeviewer.work.JobKind
import app.treeviewer.work.ScanResult
import app.treeviewer.work.WorkRepository
import app.treeviewer.work.WorkState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de-w411dp-h891dp-xxhdpi")
class UiTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun prepare() {
        WorkRepository.clear()
        // Erststart-Schritte als erledigt markieren (eigener Test weiter unten)
        Prefs(ctx).apply { languageInitialized = true; languageChosen = true }
    }

    @After fun cleanup() = WorkRepository.clear()

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun snap(v: View, name: String, w: Int = 1233, h: Int = 2673) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        val dir = File(System.getProperty("user.dir"), "build/test-out").apply { mkdirs() }
        File(dir, name).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun sampleScan(): ScanResult {
        val base = File(ctx.cacheDir, "Sample").apply { deleteRecursively(); mkdirs() }
        File(base, "Documents/Reports").mkdirs()
        File(base, "Documents/Reports/2026-01.pdf").writeBytes(ByteArray(120_000))
        File(base, "Documents/Notes.docx").writeBytes(ByteArray(40_000))
        File(base, "Photos/Trip").mkdirs()
        for (i in 1..4) File(base, "Photos/Trip/IMG_$i.jpg").writeBytes(ByteArray(250_000 * i))
        File(base, ".hidden").writeText("x")
        File(base, "todo.txt").writeText("x")
        val fractions = ArrayList<Double>()
        val scanner = TreeScanner(ctx, false, { false }) { fractions.add(it.fraction) }
        val root = scanner.scan(Locations.fromFile(base))
        assertEquals(4, root.dirCount)
        assertEquals(7, root.fileCount)
        // Fortschritt steigt monoton und endet bei 100 %
        val known = fractions.filter { it >= 0 }
        assertTrue(known.zipWithNext().all { (a, b) -> b >= a - 1e-9 })
        assertEquals(1.0, known.last(), 1e-9)
        return ScanResult(root, Locations.fromFile(base), base.absolutePath, 42, 0)
    }

    @Test fun mainScreenProgressResetAndExportDialog() {
        val result = sampleScan()
        val sc = ActivityScenario.launch(MainActivity::class.java)
        WorkRepository.setResult(result)
        val started = android.os.SystemClock.elapsedRealtime() - 75_000
        WorkRepository.set(WorkState.Running(JobKind.EXPORT, 420, 1000, "Exportiere PDF (2/3)…",
            "TreeViewer_Sample.pdf", started, 103_000, android.os.SystemClock.elapsedRealtime()))
        idle()
        sc.onActivity { a ->
            val time = a.findViewById<TextView>(R.id.progressTime).text.toString()
            assertTrue(time, Regex("Vergangen: 1:1[3-7] +· +Restzeit: ca\\. 1:4[1-5]").containsMatchIn(time))
            assertEquals("42 %", a.findViewById<TextView>(R.id.progressPercent).text.toString())
            val rv = a.findViewById<RecyclerView>(R.id.tree)
            rv.measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
            rv.layout(0, 0, 1233, 2000)
            rv.findViewHolderForAdapterPosition(1)?.itemView?.performClick()
            idle()
            rv.measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
            rv.layout(0, 0, 1233, 2000)
            val photosPos = (0 until rv.adapter!!.itemCount).first { p ->
                rv.findViewHolderForAdapterPosition(p)?.itemView?.findViewById<TextView>(R.id.name)?.text == "Photos"
            }
            rv.findViewHolderForAdapterPosition(photosPos)!!.itemView.findViewById<View>(R.id.check).performClick()
            rv.findViewHolderForAdapterPosition(photosPos)!!.itemView.performClick()
            idle()
            assertEquals(7, rv.adapter!!.itemCount)
            snap(a.window.decorView, "ui_main_de.png")
            assertEquals("Zurücksetzen", a.findViewById<TextView>(R.id.btnReset).text.toString())
            assertEquals("Beenden", a.findViewById<TextView>(R.id.btnQuit).text.toString())

            WorkRepository.set(WorkState.Idle)
            idle()
            a.findViewById<View>(R.id.fab).performClick()
            idle()
        }
        val dlg = ShadowDialog.getLatestDialog()
        assertTrue(dlg != null && dlg.isShowing)
        snap(dlg.window!!.decorView, "ui_export_dialog_de.png", 1100, 2400)
        dlg.dismiss()

        // Zurücksetzen: Baum, Auswahl und Ordner sind danach leer
        Prefs(ctx).apply { lastSource = "file:///x"; outputFolder = "file:///y" }
        sc.onActivity { a -> a.findViewById<View>(R.id.btnReset).performClick() }
        idle()
        val reset = ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        reset.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        idle()
        assertNull(WorkRepository.result.value)
        assertNull(Prefs(ctx).lastSource)
        assertNull(Prefs(ctx).outputFolder)
        sc.onActivity { a ->
            assertEquals(View.VISIBLE, a.findViewById<View>(R.id.emptyView).visibility)
            assertEquals(View.GONE, a.findViewById<View>(R.id.fab).visibility)
            snap(a.window.decorView, "ui_after_reset_de.png")
        }
        sc.close()
    }

    @Test @Config(qualifiers = "ar-w411dp-h891dp-xxhdpi")
    fun arabicIsRightToLeft() {
        val result = sampleScan()
        val sc = ActivityScenario.launch(MainActivity::class.java)
        WorkRepository.setResult(result)
        idle()
        sc.onActivity { a ->
            val rv = a.findViewById<RecyclerView>(R.id.tree)
            rv.measure(View.MeasureSpec.makeMeasureSpec(1233, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
            rv.layout(0, 0, 1233, 2000)
            assertEquals(-90f, rv.findViewHolderForAdapterPosition(0)!!.itemView.findViewById<View>(R.id.arrow).rotation)
            assertEquals(View.LAYOUT_DIRECTION_RTL, a.window.decorView.layoutDirection)
            assertEquals("إنهاء", a.findViewById<TextView>(R.id.btnQuit).text.toString())
            snap(a.window.decorView, "ui_main_ar.png")
        }
        sc.close()
    }

    @Test @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
    fun englishEmptyScreen() {
        val sc = ActivityScenario.launch(MainActivity::class.java)
        idle()
        sc.onActivity { a ->
            assertEquals("Reset", a.findViewById<TextView>(R.id.btnReset).text.toString())
            snap(a.window.decorView, "ui_empty_en.png")
        }
        sc.close()
    }

    @Test fun settingsLanguageListCollapsedByDefault() {
        val sc = ActivityScenario.launch(SettingsActivity::class.java)
        idle()
        sc.onActivity { a ->
            val f = a.supportFragmentManager.fragments.first() as androidx.preference.PreferenceFragmentCompat
            val items = Lang.ALL.map { f.findPreference<androidx.preference.Preference>("lang_${it.tag}")!! }
            assertEquals(11, items.size)
            assertTrue(items.none { it.isVisible })                 // eingeklappt
            snap(a.window.decorView, "ui_settings_de.png")
            f.findPreference<androidx.preference.Preference>(Prefs.KEY_LANGUAGE)!!.performClick()
            idle()
            assertTrue(items.all { it.isVisible })                  // aufgeklappt
            assertTrue(f.findPreference<androidx.preference.CheckBoxPreference>("lang_de")!!.isChecked)
            snap(a.window.decorView, "ui_settings_languages_de.png")
            // Debug-Bereich: Status, Sofort-Aktivierung, Minuten, dauerhaft
            for (k in listOf(Prefs.KEY_LOG_STATUS, Prefs.KEY_LOG_NOW, Prefs.KEY_LOG_MINUTES, Prefs.KEY_LOG_PERMANENT))
                assertTrue(k, f.findPreference<androidx.preference.Preference>(k) != null)
            assertTrue(f.findPreference<androidx.preference.Preference>(Prefs.KEY_LOG_STATUS)!!.summary.toString().startsWith("Aktiv"))
            assertEquals("Die ersten 1 min nach jedem Start", f.findPreference<androidx.preference.Preference>(Prefs.KEY_LOG_MINUTES)!!.summary.toString())
            f.findPreference<androidx.preference.Preference>(Prefs.KEY_LANGUAGE)!!.performClick()
            idle()
            f.listView.scrollToPosition(f.listView.adapter!!.itemCount - 1)
            idle()
            snap(a.window.decorView, "ui_settings_debug_de.png")
        }
        sc.close()
    }

    @Test fun debugLogScreenAndManualActivation() {
        DebugLog.setManual(true)
        DebugLog.i("Test entry")
        DebugLog.flushBlocking()
        ActivityScenario.launch(DebugLogActivity::class.java).use {
            idle()
            it.onActivity { a ->
                assertTrue(DebugLog.currentFile!!.exists())
                assertTrue(DebugLog.currentFile!!.readText().contains("Test entry"))
                val info = a.findViewById<TextView>(R.id.logInfo).text.toString()
                assertTrue(info, info.startsWith("Aktiv – manuell"))
            }
        }
        DebugLog.setManual(false)
    }

    @Test @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
    fun languagePickerScreen() {
        Prefs(ctx).languageChosen = false
        val sc = ActivityScenario.launch(LanguageActivity::class.java)
        idle()
        sc.onActivity { a ->
            val group = a.findViewById<android.widget.RadioGroup>(R.id.langGroup)
            assertEquals(11, group.childCount)
            assertEquals("English", (group.getChildAt(group.indexOfChild(group.findViewById(group.checkedRadioButtonId))) as TextView).text)
            snap(a.window.decorView, "ui_language_picker_en.png")
        }
        sc.close()
    }

    /** Erster Start nach der Installation – je nach Ausgabe unterschiedlich. */
    @Test @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
    fun firstStartBehaviourOfEdition() {
        PreferenceManager.getDefaultSharedPreferences(ctx).edit().clear().commit()
        val sc = ActivityScenario.launch(MainActivity::class.java)
        idle()
        val next: Intent? = shadowOf(ctx as android.app.Application).nextStartedActivity
        if (BuildConfig.LANGUAGE_PICKER_ON_FIRST_START) {
            assertEquals("en", BuildConfig.DEFAULT_LANGUAGE)
            assertEquals(LanguageActivity::class.java.name, next?.component?.className)
        } else {
            assertEquals("de", BuildConfig.DEFAULT_LANGUAGE)
            assertFalse(next?.component?.className == LanguageActivity::class.java.name)
        }
        assertTrue(Prefs(ctx).languageInitialized)
        assertEquals(BuildConfig.DEFAULT_LANGUAGE, Lang.appLocale()?.language)
        sc.close()
    }
}
