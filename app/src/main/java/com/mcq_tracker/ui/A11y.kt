package com.mcq_tracker.ui

import android.content.Context
import android.provider.Settings

/**
 * The system motion rule from `a11y.js`: a screen that animates must ask whether
 * the user removed animations. Compose's own animations already follow the frame
 * clock, but a scroll we start ourselves does not, so it checks this first.
 */
object A11y {
    /** False when the system animation scale is 0, which means "remove animations". */
    fun motionEnabled(context: Context): Boolean = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) != 0f
    } catch (e: Exception) {
        true
    }
}
