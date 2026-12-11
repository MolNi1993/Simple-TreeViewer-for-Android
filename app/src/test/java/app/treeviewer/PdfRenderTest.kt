package app.treeviewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import app.treeviewer.export.PdfExporter
import app.treeviewer.export.ReportData
import app.treeviewer.export.ReportOptions
import app.treeviewer.export.ReportTexts
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "de")
class PdfRenderTest {
    @Test fun renderFirstPage() {
        val texts = ReportTexts.from(ApplicationProvider.getApplicationContext())
        val data = ReportData.build(TestData.sample(), "/storage/emulated/0/Projects", ReportOptions(false, true, false, false), texts)
        val layout = PdfExporter.Layout(data)
        assertEquals(1, layout.pageCount)
        assertEquals("Seite 1 von 1", texts.page(1, 1))
        val scale = 2f
        val bmp = Bitmap.createBitmap((595 * scale).toInt(), (842 * scale).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        c.scale(scale, scale)
        layout.drawPage(c, 1)
        val out = File(System.getProperty("user.dir"), "build/test-out").apply { mkdirs() }
        File(out, "pdf_page1.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
