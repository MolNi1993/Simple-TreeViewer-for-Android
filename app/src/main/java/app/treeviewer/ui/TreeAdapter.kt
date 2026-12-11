package app.treeviewer.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.color.MaterialColors
import app.treeviewer.Fmt
import app.treeviewer.R
import app.treeviewer.model.Check
import app.treeviewer.model.TreeNode

/** Zeichnet dezente senkrechte Führungslinien für die Einrückungsebenen. */
class GuideView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var levels: Int = 0
        set(v) { field = v; invalidate() }
    private val step = resources.displayMetrics.density * STEP_DP
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = resources.displayMetrics.density
        color = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorOutlineVariant, 0x33888888)
    }

    override fun onDraw(canvas: Canvas) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        for (i in 0 until levels) {
            val off = i * step + step / 2f + step * 0.25f
            val x = if (rtl) width - off else off
            canvas.drawLine(x, 0f, x, height.toFloat(), paint)
        }
    }

    companion object { const val STEP_DP = 18f }
}

class TreeAdapter(
    private val onSelectionChanged: () -> Unit,
    private val onLongPress: (TreeNode, View) -> Unit,
) : RecyclerView.Adapter<TreeAdapter.VH>() {

    private val items = ArrayList<TreeNode>()
    var root: TreeNode? = null
        private set

    init { setHasStableIds(false) }

    fun setRoot(r: TreeNode?) {
        root = r
        r?.expanded = true
        rebuild()
    }

    fun rebuild() {
        items.clear()
        root?.let { items.add(it); if (it.expanded) collectVisible(it, items) }
        notifyDataSetChanged()
    }

    private fun collectVisible(node: TreeNode, out: MutableList<TreeNode>) {
        val stack = ArrayDeque<TreeNode>()
        for (i in node.children.indices.reversed()) stack.addLast(node.children[i])
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            out.add(n)
            if (n.isDir && n.expanded) for (i in n.children.indices.reversed()) stack.addLast(n.children[i])
        }
    }

    fun toggleExpand(pos: Int) {
        val node = items.getOrNull(pos) ?: return
        if (!node.isDir || node.children.isEmpty()) return
        if (node.expanded) {
            node.expanded = false
            var end = pos + 1
            while (end < items.size && items[end].depth > node.depth) end++
            val count = end - pos - 1
            items.subList(pos + 1, end).clear()
            notifyItemChanged(pos, PAYLOAD_EXPAND)
            notifyItemRangeRemoved(pos + 1, count)
        } else {
            node.expanded = true
            val add = ArrayList<TreeNode>()
            collectVisible(node, add)
            items.addAll(pos + 1, add)
            notifyItemChanged(pos, PAYLOAD_EXPAND)
            notifyItemRangeInserted(pos + 1, add.size)
        }
    }

    fun setExpandedAll(expanded: Boolean) {
        val r = root ?: return
        TreeNode.forEach(r) { if (it.isDir) it.expanded = expanded }
        r.expanded = true
        rebuild()
    }

    fun expandSubtree(node: TreeNode) {
        TreeNode.forEach(node) { if (it.isDir) it.expanded = true }
        var p = node.parent
        while (p != null) { p.expanded = true; p = p.parent }
        rebuild()
    }

    fun selectAll(state: Check) {
        root?.let { TreeNode.setSubtree(it, state) }
        notifyItemRangeChanged(0, items.size, PAYLOAD_CHECK)
        onSelectionChanged()
    }

    fun selectOnly(node: TreeNode) {
        root?.let { TreeNode.setSubtree(it, Check.NONE) }
        TreeNode.setSubtree(node, Check.ALL)
        TreeNode.refreshAncestors(node)
        notifyItemRangeChanged(0, items.size, PAYLOAD_CHECK)
        onSelectionChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_node, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) = holder.bind(items[position])

    override fun onBindViewHolder(holder: VH, position: Int, payloads: MutableList<Any>) {
        if (payloads.isEmpty()) { onBindViewHolder(holder, position); return }
        val n = items[position]
        if (payloads.contains(PAYLOAD_CHECK)) holder.bindCheck(n)
        if (payloads.contains(PAYLOAD_EXPAND)) holder.bindExpand(n, animate = true)
    }

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        private val guides: GuideView = v.findViewById(R.id.guides)
        private val arrow: ImageView = v.findViewById(R.id.arrow)
        private val icon: ImageView = v.findViewById(R.id.icon)
        private val name: TextView = v.findViewById(R.id.name)
        private val meta: TextView = v.findViewById(R.id.meta)
        private val check: MaterialCheckBox = v.findViewById(R.id.check)
        private val step = v.resources.displayMetrics.density * GuideView.STEP_DP

        init {
            v.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnClickListener
                val n = items[pos]
                if (n.isDir) toggleExpand(pos) else toggleCheck(pos)
            }
            v.setOnLongClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) onLongPress(items[pos], v)
                true
            }
            check.setOnClickListener {
                val pos = bindingAdapterPosition
                if (pos != RecyclerView.NO_POSITION) toggleCheck(pos)
            }
        }

        private fun toggleCheck(pos: Int) {
            TreeNode.toggle(items[pos])
            notifyItemRangeChanged(0, items.size, PAYLOAD_CHECK)
            onSelectionChanged()
        }

        fun bind(n: TreeNode) {
            val ctx = itemView.context
            val lp = guides.layoutParams
            lp.width = (n.depth * step).toInt()
            guides.layoutParams = lp
            guides.levels = n.depth

            name.text = n.name
            if (n.isDir) {
                icon.setImageResource(if (n.expanded && n.children.isNotEmpty()) R.drawable.ic_folder_open else R.drawable.ic_folder)
                icon.imageTintList = ContextCompat.getColorStateList(ctx, R.color.folder_amber)
                val res = ctx.resources
                val parts = ArrayList<String>()
                if (n.dirCount > 0) parts.add(res.getQuantityString(R.plurals.n_folders, n.dirCount, Fmt.num(n.dirCount)))
                parts.add(res.getQuantityString(R.plurals.n_files, n.fileCount, Fmt.num(n.fileCount)))
                parts.add(Fmt.size(n.size))
                meta.text = parts.joinToString(" · ")
            } else {
                icon.setImageResource(R.drawable.ic_file)
                icon.imageTintList = android.content.res.ColorStateList.valueOf(fileColor(ctx, n.name))
                meta.text = "${Fmt.size(n.size)} · ${Fmt.date(n.modified)}"
            }
            n.error?.let {
                meta.text = "⚠ $it"
                meta.setTextColor(MaterialColors.getColor(meta, com.google.android.material.R.attr.colorError))
            } ?: meta.setTextColor(MaterialColors.getColor(meta, com.google.android.material.R.attr.colorOnSurfaceVariant))
            bindExpand(n, animate = false)
            bindCheck(n)
        }

        fun bindExpand(n: TreeNode, animate: Boolean) {
            arrow.visibility = if (n.isDir && n.children.isNotEmpty()) View.VISIBLE else View.INVISIBLE
            val rtl = itemView.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            val rot = if (n.expanded) (if (rtl) -90f else 90f) else 0f
            if (animate) arrow.animate().rotation(rot).setDuration(150).start() else arrow.rotation = rot
            if (n.isDir) icon.setImageResource(
                if (n.expanded && n.children.isNotEmpty()) R.drawable.ic_folder_open else R.drawable.ic_folder
            )
        }

        fun bindCheck(n: TreeNode) {
            check.checkedState = when (n.check) {
                Check.ALL -> MaterialCheckBox.STATE_CHECKED
                Check.PARTIAL -> MaterialCheckBox.STATE_INDETERMINATE
                Check.NONE -> MaterialCheckBox.STATE_UNCHECKED
            }
        }
    }

    companion object {
        private const val PAYLOAD_CHECK = "check"
        private const val PAYLOAD_EXPAND = "expand"

        fun fileColor(ctx: Context, name: String): Int {
            val res = when (name.substringAfterLast('.', "").lowercase()) {
                "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "svg", "dng", "raw" -> R.color.type_image
                "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v" -> R.color.type_video
                "mp3", "wav", "flac", "ogg", "m4a", "aac", "opus", "wma" -> R.color.type_audio
                "pdf", "doc", "docx", "txt", "odt", "rtf", "md", "xls", "xlsx", "ppt", "pptx", "csv" -> R.color.type_doc
                "zip", "rar", "7z", "tar", "gz", "bz2", "xz" -> R.color.type_archive
                "kt", "java", "py", "js", "ts", "html", "css", "json", "xml", "c", "cpp", "h", "sh", "gradle", "kts" -> R.color.type_code
                "apk", "aab", "xapk" -> R.color.type_apk
                else -> R.color.file_grey
            }
            return ContextCompat.getColor(ctx, res)
        }
    }
}
