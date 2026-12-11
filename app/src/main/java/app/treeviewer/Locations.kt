package app.treeviewer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

/**
 * Ordner werden als String gespeichert:
 *  - "content://…"  → per Systemauswahl (Storage Access Framework) freigegebener Ordner
 *  - "file:///…"    → echter Pfad (integrierter Browser, benötigt Vollzugriff)
 */
object Locations {

    fun isSaf(loc: String) = loc.startsWith("content://")

    fun hasAllFilesAccess(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
    } catch (e: Exception) { false }

    fun fileOf(loc: String): File = File(Uri.parse(loc).path!!)

    fun fromFile(f: File): String = Uri.fromFile(f).toString()

    /** Lesbarer Pfad, z. B. /storage/emulated/0/Documents/Projekt */
    fun displayPath(loc: String): String {
        if (!isSaf(loc)) return fileOf(loc).absolutePath
        return try {
            val uri = Uri.parse(loc)
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val idx = docId.indexOf(':')
            if (idx < 0) return docId
            val vol = docId.substring(0, idx)
            val rel = docId.substring(idx + 1)
            val base = if (vol.equals("primary", true)) "/storage/emulated/0" else "/storage/$vol"
            if (rel.isEmpty()) base else "$base/$rel"
        } catch (e: Exception) {
            loc
        }
    }

    /** Falls Vollzugriff besteht und der SAF-Ordner auf einen echten Pfad abbildbar ist → schnellerer Scan. */
    fun safToFile(context: Context, loc: String): File? {
        if (!isSaf(loc) || !hasAllFilesAccess(context)) return null
        return try {
            val uri = Uri.parse(loc)
            if (uri.authority != "com.android.externalstorage.documents") return null
            val f = File(displayPath(loc))
            if (f.isDirectory && f.canRead()) f else null
        } catch (e: Exception) { null }
    }

    class Output(val uri: Uri, val stream: OutputStream, val displayName: String, val file: File? = null)

    @Throws(IOException::class)
    fun createOutput(context: Context, folder: String, fileName: String, mime: String): Output {
        val c = Lang.localized(context)
        return if (isSaf(folder)) {
            val tree = Uri.parse(folder)
            val parentDoc = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree)
            )
            val docUri = DocumentsContract.createDocument(context.contentResolver, parentDoc, mime, fileName)
                ?: throw IOException(c.getString(R.string.err_create_file))
            val os = context.contentResolver.openOutputStream(docUri, "w")
                ?: throw IOException(c.getString(R.string.err_open_stream))
            Output(docUri, os, fileName)
        } else {
            val dir = fileOf(folder)
            if (!dir.exists() && !dir.mkdirs()) throw IOException(c.getString(R.string.err_create_folder, dir.absolutePath))
            var f = File(dir, fileName)
            var i = 1
            val base = fileName.substringBeforeLast('.')
            val ext = fileName.substringAfterLast('.', "")
            while (f.exists()) { f = File(dir, "$base ($i).$ext"); i++ }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
            Output(uri, FileOutputStream(f), f.name, f)
        }
    }

    /** Entfernt eine unvollständige Ausgabedatei (Abbruch/Fehler). */
    fun deleteOutput(context: Context, out: Output) {
        try {
            if (out.file != null) out.file.delete()
            else DocumentsContract.deleteDocument(context.contentResolver, out.uri)
        } catch (_: Exception) {}
    }

    /** Prüft, ob in den Ordner geschrieben werden kann. */
    fun isWritable(context: Context, folder: String?): Boolean {
        if (folder == null) return false
        return if (isSaf(folder)) {
            context.contentResolver.persistedUriPermissions.any {
                it.uri.toString() == folder && it.isWritePermission
            }
        } else {
            val d = fileOf(folder)
            hasAllFilesAccess(context) && (d.isDirectory || d.mkdirs()) && d.canWrite()
        }
    }

    /** Zurücksetzen: alle dauerhaft gespeicherten Ordnerfreigaben zurückgeben. */
    fun releaseAllPermissions(context: Context): Int {
        var n = 0
        for (p in context.contentResolver.persistedUriPermissions) {
            try {
                context.contentResolver.releasePersistableUriPermission(
                    p.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            (if (p.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
                )
                n++
            } catch (_: Exception) {}
        }
        return n
    }
}
