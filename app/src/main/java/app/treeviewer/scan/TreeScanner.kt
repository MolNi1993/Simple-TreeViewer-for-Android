package app.treeviewer.scan

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import app.treeviewer.DebugLog
import app.treeviewer.Lang
import app.treeviewer.Locations
import app.treeviewer.R
import app.treeviewer.model.TreeNode
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException

/**
 * @param fraction geschätzter Anteil 0..1 (−1 = noch unbekannt). Jeder Ordner erbt einen Anteil
 *                 seines Elternordners, der gleichmäßig auf seine Unterordner verteilt wird;
 *                 fertig ist ein Anteil, sobald ein Ordner ohne weitere Unterordner gelesen ist.
 */
class ScanProgress(val items: Int, val fraction: Double, val current: String)

class TreeScanner(
    context: Context,
    private val includeHidden: Boolean,
    private val isCancelled: () -> Boolean,
    private val onProgress: (ScanProgress) -> Unit,
) {
    private val context: Context = Lang.localized(context)
    private var items = 0
    private var done = 0.0
    private var started = false
    var errors = 0
        private set

    fun scan(loc: String): TreeNode {
        val asFile = if (Locations.isSaf(loc)) Locations.safToFile(context, loc) else Locations.fileOf(loc)
        val root = if (asFile != null) {
            DebugLog.i("Scan mode: file system")
            scanFile(asFile)
        } else {
            DebugLog.i("Scan mode: Storage Access Framework")
            scanSaf(Uri.parse(loc))
        }
        TreeNode.computeAggregates(root)
        return root
    }

    private fun checkCancel() {
        if (isCancelled()) throw CancellationException("Scan cancelled")
    }

    private fun report(current: String) {
        onProgress(ScanProgress(items, if (started) done.coerceIn(0.0, 1.0) else -1.0, current))
    }

    /** Anteil [weight] eines gelesenen Ordners auf seine [subdirs] Unterordner verteilen. */
    private fun share(weight: Double, subdirs: Int): Double {
        started = true
        return if (subdirs <= 0) { done += weight; 0.0 } else weight / subdirs
    }

    // ---------------------------------------------------------------- Dateisystem
    private class FileJob(val node: TreeNode, val file: File, val weight: Double)

    private fun scanFile(dir: File): TreeNode {
        val displayName = if (dir.name.isEmpty()) dir.absolutePath else dir.name
        val root = TreeNode(displayName, true, 0, dir.lastModified(), null)
        val stack = ArrayDeque<FileJob>()
        stack.addLast(FileJob(root, dir, 1.0))
        while (stack.isNotEmpty()) {
            checkCancel()
            val job = stack.removeLast()
            val node = job.node
            val list = try { job.file.listFiles() } catch (e: SecurityException) { null }
            if (list == null) {
                node.error = context.getString(R.string.err_no_access)
                errors++
                DebugLog.w("No access to: ${job.file.absolutePath}")
                share(job.weight, 0)
                continue
            }
            val subdirs = ArrayList<Pair<TreeNode, File>>()
            for (c in list) {
                if (!includeHidden && c.name.startsWith(".")) continue
                val isLink = try { Files.isSymbolicLink(c.toPath()) } catch (e: Exception) { false }
                val isDir = c.isDirectory
                val child = TreeNode(c.name, isDir, if (isDir) 0 else c.length(), c.lastModified(), node)
                node.children.add(child)
                items++
                if (isDir) {
                    if (isLink) child.error = context.getString(R.string.err_link_not_followed)
                    else subdirs.add(child to c)
                }
            }
            node.sortChildren()
            val w = share(job.weight, subdirs.size)
            for ((n, f) in subdirs) stack.addLast(FileJob(n, f, w))
            report(job.file.absolutePath)
        }
        return root
    }

    // ---------------------------------------------------------------- SAF
    private val projection = arrayOf(
        Document.COLUMN_DOCUMENT_ID,
        Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE,
        Document.COLUMN_LAST_MODIFIED,
    )

    private class SafJob(val node: TreeNode, val docId: String, val weight: Double)

    private fun scanSaf(tree: Uri): TreeNode {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
        var rootName = Locations.displayPath(tree.toString()).substringAfterLast('/')
        var rootMod = 0L
        try {
            context.contentResolver.query(rootDocUri, projection, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(1)?.let { rootName = it }
                    rootMod = if (c.isNull(4)) 0 else c.getLong(4)
                }
            }
        } catch (e: Exception) {
            DebugLog.w("Root metadata not readable", e)
        }
        val root = TreeNode(rootName, true, 0, rootMod, null)
        val stack = ArrayDeque<SafJob>()
        stack.addLast(SafJob(root, rootId, 1.0))
        while (stack.isNotEmpty()) {
            checkCancel()
            val job = stack.removeLast()
            val node = job.node
            val subdirs = ArrayList<Pair<TreeNode, String>>()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, job.docId)
            try {
                val cursor = context.contentResolver.query(childrenUri, projection, null, null, null)
                if (cursor == null) {
                    node.error = context.getString(R.string.err_not_readable); errors++
                    share(job.weight, 0)
                    continue
                }
                cursor.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: id.substringAfterLast('/')
                        if (!includeHidden && name.startsWith(".")) continue
                        val mime = c.getString(2)
                        val isDir = mime == Document.MIME_TYPE_DIR
                        val size = if (isDir || c.isNull(3)) 0L else c.getLong(3)
                        val mod = if (c.isNull(4)) 0L else c.getLong(4)
                        val child = TreeNode(name, isDir, size, mod, node)
                        node.children.add(child)
                        items++
                        if (isDir) subdirs.add(child to id)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                node.error = context.getString(R.string.err_generic, e.message ?: e.javaClass.simpleName)
                errors++
                DebugLog.w("Folder not readable: ${node.path}", e)
                subdirs.clear()
            }
            node.sortChildren()
            val w = share(job.weight, subdirs.size)
            for ((n, id) in subdirs) stack.addLast(SafJob(n, id, w))
            report(node.path)
        }
        return root
    }
}
