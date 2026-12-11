package app.treeviewer.export

import android.content.Context
import app.treeviewer.Fmt
import app.treeviewer.Lang
import app.treeviewer.R
import app.treeviewer.model.TreeNode

class ReportOptions(
    val selectionOnly: Boolean,
    val showSizes: Boolean,
    val showDates: Boolean,
    val foldersOnly: Boolean,
)

/** Alle Texte eines Berichts in der gewählten App-Sprache. */
class ReportTexts(
    val appName: String,
    val title: String,
    val keySource: String,
    val keyCreated: String,
    val keyScope: String,
    val keyContent: String,
    val scopeAll: String,
    val scopeSelection: String,
    val foldersOnlySuffix: String,
    val rootFallback: String,
    val languageTag: String,
    private val foldersFmt: (Int) -> String,
    private val filesFmt: (Int) -> String,
    private val endFmt: (Int) -> String,
    private val pageFmt: (Int, Int) -> String,
) {
    fun folders(n: Int) = foldersFmt(n)
    fun files(n: Int) = filesFmt(n)
    fun end(lines: Int) = endFmt(lines)
    fun page(no: Int, of: Int) = pageFmt(no, of)

    companion object {
        fun from(context: Context): ReportTexts {
            val c = Lang.localized(context)
            val r = c.resources
            return ReportTexts(
                appName = "TreeViewer",
                title = c.getString(R.string.report_title),
                keySource = c.getString(R.string.report_source),
                keyCreated = c.getString(R.string.report_created),
                keyScope = c.getString(R.string.report_scope),
                keyContent = c.getString(R.string.report_content),
                scopeAll = c.getString(R.string.report_scope_all),
                scopeSelection = c.getString(R.string.report_scope_selection),
                foldersOnlySuffix = c.getString(R.string.report_folders_only_suffix),
                rootFallback = c.getString(R.string.report_root_fallback),
                languageTag = Lang.current(c).tag,
                foldersFmt = { n -> r.getQuantityString(R.plurals.n_folders, n, Fmt.num(n)) },
                filesFmt = { n -> r.getQuantityString(R.plurals.n_files, n, Fmt.num(n)) },
                endFmt = { n -> c.getString(R.string.report_end, Fmt.num(n)) },
                pageFmt = { a, b -> c.getString(R.string.report_page, Fmt.num(a), Fmt.num(b)) },
            )
        }
    }
}

/**
 * Eine Zeile des Berichts.
 * [guides][k] = true → auf Ebene k+1 muss eine senkrechte Linie („│“) gezeichnet werden.
 */
class ReportLine(
    val node: TreeNode,
    val depth: Int,
    val guides: BooleanArray,
    val isLast: Boolean,
) {
    /** Klassisches Text-Präfix: "│   ├── " usw. */
    fun textPrefix(): String {
        if (depth == 0) return ""
        val sb = StringBuilder()
        for (g in guides) sb.append(if (g) "│   " else "    ")
        sb.append(if (isLast) "└── " else "├── ")
        return sb.toString()
    }
}

class ReportData(
    val texts: ReportTexts,
    val sourcePath: String,
    val createdAt: Long,
    val options: ReportOptions,
    val lines: List<ReportLine>,
    val dirCount: Int,
    val fileCount: Int,
    val totalBytes: Long,
    val maxDepth: Int,
) {
    val title: String get() = texts.title
    val rootName: String get() = lines.firstOrNull()?.node?.name ?: texts.rootFallback

    fun scopeLabel(): String = if (options.selectionOnly) texts.scopeSelection else texts.scopeAll

    fun summary(): String = buildString {
        append(texts.folders(dirCount))
        if (!options.foldersOnly) append(", ").append(texts.files(fileCount))
        append(", ${Fmt.size(totalBytes)}")
    }

    fun headerPairs(): List<Pair<String, String>> = listOf(
        texts.keySource to sourcePath,
        texts.keyCreated to Fmt.dateTime(createdAt),
        texts.keyScope to scopeLabel() + if (options.foldersOnly) " " + texts.foldersOnlySuffix else "",
        texts.keyContent to summary(),
    )

    fun displayName(line: ReportLine): String =
        if (line.node.isDir) line.node.name + "/" else line.node.name

    /** Zusatzangaben (Größe, Anzahl, Datum) – leer, wenn nichts aktiviert ist. */
    fun meta(line: ReportLine): String {
        val n = line.node
        val parts = ArrayList<String>(3)
        if (options.showSizes) {
            if (n.isDir) {
                parts.add(Fmt.size(n.size))
                parts.add(texts.files(n.fileCount))
            } else parts.add(Fmt.size(n.size))
        }
        if (options.showDates) parts.add(Fmt.date(n.modified))
        n.error?.let { parts.add("⚠ $it") }
        return parts.joinToString(" · ")
    }

    companion object {
        fun build(root: TreeNode, sourcePath: String, options: ReportOptions, texts: ReportTexts): ReportData {
            val lines = ArrayList<ReportLine>()
            var dirs = 0; var files = 0; var bytes = 0L; var maxDepth = 0

            fun accept(n: TreeNode): Boolean =
                (!options.selectionOnly || n.included) && (!options.foldersOnly || n.isDir)

            fun walk(n: TreeNode, guides: BooleanArray, isLast: Boolean) {
                lines.add(ReportLine(n, n.depth, guides, isLast))
                if (n.depth > maxDepth) maxDepth = n.depth
                if (n !== root) {
                    if (n.isDir) dirs++ else { files++; bytes += n.size.coerceAtLeast(0) }
                }
                val kids = n.children.filter(::accept)
                val childGuides = if (n.depth == 0) BooleanArray(0) else guides + !isLast
                kids.forEachIndexed { i, c -> walk(c, childGuides, i == kids.lastIndex) }
            }
            walk(root, BooleanArray(0), true)
            if (options.foldersOnly) {
                bytes = 0
                TreeNode.forEach(root) { n ->
                    if (!n.isDir && (!options.selectionOnly || n.included)) bytes += n.size.coerceAtLeast(0)
                }
            }
            return ReportData(
                texts = texts,
                sourcePath = sourcePath,
                createdAt = System.currentTimeMillis(),
                options = options,
                lines = lines,
                dirCount = dirs,
                fileCount = files,
                totalBytes = bytes,
                maxDepth = maxDepth,
            )
        }
    }
}

/** Fortschritt: Anzahl verarbeiteter Zeilen. */
typealias LineProgress = (Int) -> Unit
