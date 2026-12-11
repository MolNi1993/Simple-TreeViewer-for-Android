package app.treeviewer.model

enum class Check { NONE, PARTIAL, ALL }

class TreeNode(
    val name: String,
    val isDir: Boolean,
    var size: Long,
    val modified: Long,
    val parent: TreeNode?,
) {
    val depth: Int = if (parent == null) 0 else parent.depth + 1
    val children: ArrayList<TreeNode> = ArrayList(0)

    /** Anzahl Dateien / Ordner im gesamten Teilbaum (ohne sich selbst). */
    var fileCount: Int = 0
    var dirCount: Int = 0
    var expanded: Boolean = false
    var check: Check = Check.NONE
    /** Fehler beim Lesen dieses Ordners (z. B. keine Berechtigung). */
    var error: String? = null

    val path: String
        get() {
            val parts = ArrayList<String>()
            var n: TreeNode? = this
            while (n != null) { parts.add(n.name); n = n.parent }
            return parts.asReversed().joinToString("/")
        }

    fun sortChildren() {
        children.sortWith(compareBy<TreeNode> { !it.isDir }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    /** Wird der Knoten in einen Auswahl-Export aufgenommen? */
    val included: Boolean get() = check != Check.NONE

    companion object {
        /** Berechnet Größe und Zähler aller Ordner (Post-Order, iterativ). */
        fun computeAggregates(root: TreeNode) {
            val order = ArrayList<TreeNode>()
            val stack = ArrayDeque<TreeNode>()
            stack.addLast(root)
            while (stack.isNotEmpty()) {
                val n = stack.removeLast()
                order.add(n)
                if (n.isDir) {
                    n.size = 0; n.fileCount = 0; n.dirCount = 0
                    for (c in n.children) stack.addLast(c)
                }
            }
            for (i in order.indices.reversed()) {
                val n = order[i]
                val p = n.parent ?: continue
                p.size += n.size.coerceAtLeast(0)
                if (n.isDir) {
                    p.dirCount += 1 + n.dirCount
                    p.fileCount += n.fileCount
                } else {
                    p.fileCount += 1
                }
            }
        }

        fun setSubtree(node: TreeNode, state: Check) {
            val stack = ArrayDeque<TreeNode>()
            stack.addLast(node)
            while (stack.isNotEmpty()) {
                val n = stack.removeLast()
                n.check = state
                for (c in n.children) stack.addLast(c)
            }
        }

        /** Nach Änderung eines Knotens die Zustände aller Vorfahren neu bestimmen. */
        fun refreshAncestors(node: TreeNode) {
            var p = node.parent
            while (p != null) {
                var all = true
                var any = false
                for (c in p.children) {
                    if (c.check != Check.ALL) all = false
                    if (c.check != Check.NONE) any = true
                    if (!all && any) break
                }
                p.check = when {
                    p.children.isEmpty() -> p.check
                    all -> Check.ALL
                    any -> Check.PARTIAL
                    else -> Check.NONE
                }
                p = p.parent
            }
        }

        fun toggle(node: TreeNode) {
            val newState = if (node.check == Check.ALL) Check.NONE else Check.ALL
            setSubtree(node, newState)
            refreshAncestors(node)
        }

        fun forEach(root: TreeNode, block: (TreeNode) -> Unit) {
            val stack = ArrayDeque<TreeNode>()
            stack.addLast(root)
            while (stack.isNotEmpty()) {
                val n = stack.removeLast()
                block(n)
                for (i in n.children.indices.reversed()) stack.addLast(n.children[i])
            }
        }

        /** Zählt (Ordner, Dateien) der aktuellen Auswahl (ohne Wurzel). */
        fun countSelection(root: TreeNode): Pair<Int, Int> {
            var d = 0; var f = 0
            forEach(root) { n ->
                if (n !== root && n.included) { if (n.isDir) d++ else f++ }
            }
            return d to f
        }
    }
}
