package app.treeviewer

/**
 * Regeln, wann das Debug-Protokoll schreibt (rein rechnerisch, damit testbar):
 *  1. Manuell „Jetzt aktivieren“ – bis die App beendet wird.
 *  2. „Dauerhaft protokollieren“.
 *  3. Die ersten 24 Stunden nach der Erstinstallation.
 *  4. Danach nur die ersten N Minuten nach jedem App-Start (Standard 1 Minute).
 */
object LogPolicy {
    const val FIRST_INSTALL_WINDOW_MS = 24L * 60 * 60 * 1000
    const val DEFAULT_MINUTES = 1
    const val MAX_MINUTES = 1_000_000

    enum class Reason { MANUAL, PERMANENT, FIRST_INSTALL, AFTER_START, OFF }

    class Status(val reason: Reason, val remainingMs: Long?) {
        val active: Boolean get() = reason != Reason.OFF
    }

    /**
     * @param nowWall          aktuelle Uhrzeit (ms seit 1970)
     * @param firstInstallWall Zeitpunkt der Erstinstallation (ms seit 1970)
     * @param sinceStartMs     Laufzeit seit dem App-Start
     */
    fun status(
        nowWall: Long,
        firstInstallWall: Long,
        sinceStartMs: Long,
        minutesAfterStart: Int,
        permanent: Boolean,
        manual: Boolean,
    ): Status {
        if (manual) return Status(Reason.MANUAL, null)
        if (permanent) return Status(Reason.PERMANENT, null)
        val sinceInstall = nowWall - firstInstallWall
        if (firstInstallWall > 0 && sinceInstall in 0 until FIRST_INSTALL_WINDOW_MS) {
            return Status(Reason.FIRST_INSTALL, FIRST_INSTALL_WINDOW_MS - sinceInstall)
        }
        val window = minutesAfterStart.coerceIn(0, MAX_MINUTES) * 60_000L
        if (sinceStartMs < window) return Status(Reason.AFTER_START, window - sinceStartMs)
        return Status(Reason.OFF, null)
    }

    fun parseMinutes(s: String?): Int = s?.trim()?.toIntOrNull()?.coerceIn(0, MAX_MINUTES) ?: DEFAULT_MINUTES
}
