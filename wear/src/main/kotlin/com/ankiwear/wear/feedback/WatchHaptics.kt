package com.ankiwear.wear.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Ультракороткие тактильные отклики для Galaxy Watch (10–18 мс),
 * чтобы экономить энергию вибромотора и давать чёткую отдачу вслепую.
 */
class WatchHaptics(context: Context) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun lightTick(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            vibrator?.vibrate(
                VibrationEffect.createOneShot(12L, 70)
            )
        }
    }

    fun confirmTick(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            vibrator?.vibrate(
                VibrationEffect.createOneShot(18L, 120)
            )
        }
    }
}
