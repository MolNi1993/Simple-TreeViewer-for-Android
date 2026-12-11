package app.treeviewer.work

/**
 * Schätzt die Restzeit aus bisheriger Laufzeit und Fortschrittsanteil.
 * Geglättet, damit die Anzeige nicht springt; erst ab 1,5 s und 1 % Fortschritt.
 */
class Eta {
    private var smoothed: Double = -1.0

    fun reset() { smoothed = -1.0 }

    /** @return geschätzte Restzeit in ms oder null, solange keine sinnvolle Schätzung möglich ist. */
    fun update(elapsedMs: Long, fraction: Double): Long? {
        if (fraction >= 1.0) return 0L
        if (fraction < 0.01 || elapsedMs < 1500) return null
        val raw = elapsedMs / fraction - elapsedMs
        smoothed = if (smoothed < 0) raw else smoothed * 0.75 + raw * 0.25
        return smoothed.toLong().coerceAtLeast(0)
    }
}
