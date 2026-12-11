package app.treeviewer

import java.text.DateFormat
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

/** Zahlen-, Größen-, Datums- und Zeitformate in der gewählten App-Sprache. */
object Fmt {
    private class Formats(val locale: Locale) {
        val df1 = DecimalFormat("#,##0.0", DecimalFormatSymbols.getInstance(locale))
        val df0: NumberFormat = DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(locale))
        val date: DateFormat = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
        val dateTime: DateFormat = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM, locale)
    }

    private val cache = ThreadLocal<Formats>()

    private fun f(): Formats {
        val loc = Lang.locale()
        val cur = cache.get()
        if (cur != null && cur.locale == loc) return cur
        return Formats(loc).also { cache.set(it) }
    }

    fun size(bytes: Long): String {
        if (bytes < 0) return "?"
        if (bytes < 1024) return "${f().df0.format(bytes)} B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = bytes / 1024.0
        var i = 0
        while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
        return "${f().df1.format(v)} ${units[i]}"
    }

    fun num(n: Int): String = f().df0.format(n)
    fun num(n: Long): String = f().df0.format(n)

    fun date(ms: Long): String = if (ms <= 0) "–" else f().date.format(Date(ms))
    fun dateTime(ms: Long): String = f().dateTime.format(Date(ms))

    /** Dauer einer abgeschlossenen Arbeit, z. B. "850 ms", "4,2 s", "3 min 05 s". */
    fun duration(ms: Long): String = when {
        ms < 1000 -> "${f().df0.format(ms)} ms"
        ms < 60_000 -> "${f().df1.format(ms / 1000.0)} s"
        else -> "${f().df0.format(ms / 60_000)} min ${"%02d".format(Locale.ROOT, (ms / 1000) % 60)} s"
    }

    /** Uhrformat für vergangene Zeit und Restzeit: "0:42", "12:05", "1:02:33". */
    fun clock(ms: Long): String {
        val s = (ms.coerceAtLeast(0) + 500) / 1000
        val h = s / 3600
        val m = (s / 60) % 60
        val sec = s % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
               else String.format(Locale.ROOT, "%d:%02d", m, sec)
    }
}
