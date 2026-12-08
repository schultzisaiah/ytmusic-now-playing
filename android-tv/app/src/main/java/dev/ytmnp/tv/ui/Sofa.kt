package dev.ytmnp.tv.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Sizes for reading from the sofa, where they differ from the web version.
 *
 * At exact parity (1 CSS px = 0.5 dp) the secondary text came out at 6.5–9.5 sp,
 * which is unreadable at TV distance. The hero type (title, cover, artist, clock) was
 * already large and stays as designed; everything secondary gets a floor of ~12 sp,
 * and the queue and controls scale up as units so their proportions hold.
 *
 * Each value notes its web equivalent at parity.
 */
object Sofa {
    // ---- player
    val Clock: TextUnit = 24.sp            // web 44px = 22sp
    val ArtistMax: Dp = 20.dp              // web clamp max 36px = 18dp
    val Album: TextUnit = 14.sp            // web ≤19px = 9.5sp
    val Times: TextUnit = 12.sp            // web 14px = 7sp
    const val ControlsScale = 1.2f         // --b: web 36dp → 43dp; icons and the Play pill follow
    val ControlsRowMax: Dp = 384.dp        // progress and controls share it (web min(100%, 640px) = 320dp)

    // ---- progress (web px values × this)
    const val ProgressScale = 1.4f         // line 2 → 2.8dp, handle 2×11 → 2.8×15.4dp, wave and gaps alike

    // ---- queue
    const val QueueWidthVw = 0.21f         // web 27vw; 18vw at parity before the text grew
    val QueueHeading: TextUnit = 16.sp     // web 22px = 11sp
    val QueueHistory: TextUnit = 12.sp     // web 15px = 7.5sp
    val QueueTitle: TextUnit = 13.sp       // web 16px = 8sp
    val QueueByline: TextUnit = 11.sp      // web 13.5px = 6.75sp
    val QueueEmpty: TextUnit = 12.sp       // web 15px = 7.5sp
    /** Row geometry (thumb, padding, gaps, radii) relative to the web's. */
    const val QueueRowScale = 1.3f         // thumb 26 → 34dp
    /** Durations on queue rows: dropped on TV to keep the panel narrow (the main progress shows the current one). */
    const val QueueDurations = false
}
