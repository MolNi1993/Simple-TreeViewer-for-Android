package app.treeviewer

import app.treeviewer.model.TreeNode

/** Neutrale Beispielbäume für die Tests (keine echten Dateien oder Namen). */
object TestData {
    const val T = 1_700_000_000_000

    fun dir(n: String, p: TreeNode) = TreeNode(n, true, 0, T, p).also { p.children.add(it) }
    fun file(n: String, p: TreeNode, s: Long) = TreeNode(n, false, s, T, p).also { p.children.add(it) }

    /** 4 Ordner, 6 Dateien. */
    fun small(): TreeNode {
        val root = TreeNode("Projects", true, 0, T, null)
        val a = dir("Alpha & Co <new>", root)
        file("Größenübersicht.pdf", a, 2_345_678)
        val a2 = dir("Subfolder", a)
        file("deep.txt", a2, 12)
        dir("empty", a)
        val b = dir("Images", root)
        for (i in 1..3) file("IMG_000$i.jpg", b, 3_000_000L * i)
        file("readme.md", root, 900)
        finish(root)
        return root
    }

    /** Größerer Baum mit tiefen Ebenen und langen Namen für die PDF-Darstellung. */
    fun sample(): TreeNode {
        val root = TreeNode("Projects", true, 0, T, null)
        val a = dir("Code", root)
        val v = dir("Demo app", a)
        val src = dir("app", v)
        file("build.gradle.kts", src, 2100)
        val k = dir("src", src)
        file("MainActivity.kt", k, 12000); file("Converter.kt", k, 8000)
        file("README.md", v, 1300)
        dir("empty", a)
        val b = dir("Images", root)
        for (i in 1..6) file("IMG_0${i}01_1200.jpg", b, 3_000_000L * i)
        val m = dir("Audio", root)
        file("Track with a very very long file name that has to be shortened – Remix.mp3", m, 7_654_321)
        file("archive.zip", root, 55_000_000); file("notes.txt", root, 44_000)
        finish(root)
        return root
    }

    private fun finish(root: TreeNode) {
        TreeNode.forEach(root) { it.sortChildren() }
        TreeNode.computeAggregates(root)
    }
}
