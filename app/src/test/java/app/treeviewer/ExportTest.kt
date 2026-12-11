package app.treeviewer

import androidx.test.core.app.ApplicationProvider
import app.treeviewer.export.DocxExporter
import app.treeviewer.export.ReportData
import app.treeviewer.export.ReportOptions
import app.treeviewer.export.ReportTexts
import app.treeviewer.export.TxtExporter
import app.treeviewer.model.Check
import app.treeviewer.model.TreeNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "de")
class ExportTest {
    private val texts get() = ReportTexts.from(ApplicationProvider.getApplicationContext())
    private val out = File(System.getProperty("user.dir"), "build/test-out").apply { mkdirs() }

    @Test fun exportAll() {
        val root = TestData.small()
        assertEquals(4, root.dirCount)
        assertEquals(6, root.fileCount)
        val data = ReportData.build(root, "/storage/emulated/0/Projects", ReportOptions(false, true, true, false), texts)
        File(out, "all.txt").outputStream().use { TxtExporter.write(data, it, {}, { false }) }
        File(out, "all.docx").outputStream().use { DocxExporter.write(data, it, {}, { false }) }
        val txt = File(out, "all.txt").readText()
        println(txt)
        assertTrue(txt.contains("└── readme.md"))
        assertTrue(txt.contains("│   ├── Subfolder/"))
        assertTrue(txt.contains("Verzeichnisbaum"))
        assertTrue(txt.contains("4 Ordner, 6 Dateien"))
        // DOCX muss gültiges XML mit maskierten Sonderzeichen enthalten und keinen persönlichen Ersteller
        ZipFile(File(out, "all.docx")).use { z ->
            val doc = z.getInputStream(z.getEntry("word/document.xml")).readBytes().toString(Charsets.UTF_8)
            assertTrue(doc.contains("Alpha &amp; Co &lt;new&gt;/"))
            val core = z.getInputStream(z.getEntry("docProps/core.xml")).readBytes().toString(Charsets.UTF_8)
            assertTrue(core.contains("<dc:creator>TreeViewer</dc:creator>"))
        }
    }

    @Test fun exportSelection() {
        val root = TestData.small()
        val sub = root.children.first { it.name.startsWith("Alpha") }.children.first { it.name == "Subfolder" }
        TreeNode.toggle(sub)
        assertEquals(Check.PARTIAL, root.check)
        val img = root.children.first { it.name == "Images" }.children[1]
        TreeNode.toggle(img)
        val data = ReportData.build(root, "/storage/emulated/0/Projects", ReportOptions(true, true, false, false), texts)
        File(out, "sel.txt").outputStream().use { TxtExporter.write(data, it, {}, { false }) }
        val txt = File(out, "sel.txt").readText()
        assertTrue(!txt.contains("readme"))
        assertTrue(txt.contains("deep.txt"))
        assertEquals(3, data.dirCount)
        assertEquals(2, data.fileCount)
        val fo = ReportData.build(root, "x", ReportOptions(false, true, false, true), texts)
        File(out, "folders.txt").outputStream().use { TxtExporter.write(fo, it, {}, { false }) }
        assertTrue(File(out, "folders.txt").readText().contains("(nur Ordner)"))
    }

    @Test fun cancelStopsExport() {
        val data = ReportData.build(TestData.sample(), "x", ReportOptions(false, true, false, false), texts)
        var thrown = false
        try { File(out, "cancel.txt").outputStream().use { TxtExporter.write(data, it, {}, { true }) } }
        catch (e: java.util.concurrent.CancellationException) { thrown = true }
        assertTrue(thrown)
    }
}
