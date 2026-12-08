package dev.ytmnp.tv.ui

/**
 * Debug switches for measuring render cost on weak TV GPUs (set over adb:
 * `am broadcast -a dev.ytmnp.tv.OVERLAY --es do perf --ei off <mask>`, then reopen).
 */
object Perf {
    const val BLUR = 1        // glow, cover shadow, text blur
    const val VISUALIZER = 2
    const val BACKGROUND = 4  // the baked backdrop (tinted blurred cover + shade)
    const val COVER_CLIP = 8  // the animated cookie clip (off: square cover)
    const val MOTION = 16     // drift, burn-in

    /**
     * Live blurs (now only the per-letter blur on song changes) are off by default: one
     * blurred layer per letter stutters on TV GPUs like the Streamer's PowerVR GE9215.
     */
    @Volatile var off = BLUR
    fun on(flag: Int) = off and flag == 0
}
