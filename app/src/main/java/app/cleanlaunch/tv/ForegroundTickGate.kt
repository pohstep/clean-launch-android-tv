package app.cleanlaunch.tv

class ForegroundTickGate(initialForeground: Boolean = true) {
    var foreground: Boolean = initialForeground
        private set
    var skippedTicks: Int = 0
        private set

    fun shouldTick(): Boolean {
        if (foreground) return true
        skippedTicks += 1
        return false
    }

    fun onForegroundChanged(on: Boolean): Boolean {
        if (foreground == on) return false
        foreground = on
        if (on) {
            skippedTicks = 0
            return true
        }
        return false
    }
}
