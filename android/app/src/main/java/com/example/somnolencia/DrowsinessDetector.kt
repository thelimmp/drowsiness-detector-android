package com.example.somnolencia

/**
 * Regla de somnolencia: ventana deslizante de [windowMs] milisegundos.
 * Se activa la alarma cuando la ventana esta "llena" y al menos [triggerRatio]
 * de los frames tienen los ojos cerrados. Se desactiva cuando baja de [releaseRatio].
 * Asi un parpadeo normal (100-400 ms) no dispara nada.
 */
class DrowsinessDetector(
    private val windowMs: Long = 3000L,
    private val triggerRatio: Float = 0.80f,
    private val releaseRatio: Float = 0.50f,
    private val minFrames: Int = 8
) {
    private val samples = ArrayDeque<Pair<Long, Boolean>>()
    var alarmActive = false
        private set

    /** Proporcion de frames cerrados en la ventana actual (0..1). */
    var closedRatio = 0f
        private set

    fun update(timeMs: Long, closed: Boolean): Boolean {
        samples.addLast(timeMs to closed)
        while (samples.isNotEmpty() && timeMs - samples.first().first > windowMs) {
            samples.removeFirst()
        }
        val n = samples.size
        closedRatio = if (n == 0) 0f else samples.count { it.second }.toFloat() / n
        val windowFull = n >= minFrames && (timeMs - samples.first().first) >= windowMs * 0.9

        if (!alarmActive && windowFull && closedRatio >= triggerRatio) alarmActive = true
        else if (alarmActive && closedRatio < releaseRatio) alarmActive = false
        return alarmActive
    }

    fun reset() {
        samples.clear()
        closedRatio = 0f
        alarmActive = false
    }
}
