package com.myweld.app.data.model

import kotlin.math.abs

/**
 * Weld parameters that can be read/written via BLE.
 * Maps to PARAMS_WRITE payload (0x04).
 */
data class WeldParams(
    val p1Ms: Float = 5.0f,
    val tMs: Float = 0.0f,
    val p2Ms: Float = 0.0f,
    val p3Ms: Float = 0.0f,
    val p4Ms: Float = 0.0f,
    val sSeconds: Float = 0.5f,
    val autoMode: Boolean = false,
    val soundOn: Boolean = true,
    val brightness: Int = 80,
    val volume: Int = 80,
    val theme: Int = 0,
    val bleName: String = "MyWeld",
) {
    companion object {
        const val PULSE_MIN = 5.0f
        const val PULSE_MAX = 50.0f
        const val PULSE_STEP = 1.0f

        const val PAUSE_MIN = 5.0f
        const val PAUSE_MAX = 150.0f
        const val PAUSE_STEP = 1.0f

        const val S_MIN = 0.3f
        const val S_MAX = 2.0f
        const val S_STEP = 0.1f
        const val BLE_NAME_MAX_LEN = 15

        fun pulseValues(allowOff: Boolean = false): List<Float> {
            val range = intRange(PULSE_MIN, PULSE_MAX, PULSE_STEP)
            return if (allowOff) listOf(0f) + range else range
        }

        fun pauseValues(): List<Float> =
            listOf(0f) + intRange(PAUSE_MIN, PAUSE_MAX, PAUSE_STEP)

        fun delayValues(): List<Float> {
            val count = ((S_MAX - S_MIN) / S_STEP).toInt() + 1
            return List(count) { index ->
                ((S_MIN * 10).toInt() + index) / 10f
            }
        }

        fun formatMs(value: Float): String =
            if (value == 0f) "OFF" else value.toInt().toString()

        fun formatSeconds(value: Float): String = "%.1f".format(value)

        fun clampPulse(value: Float, allowOff: Boolean = false): Float {
            if (allowOff && value <= 0f) return 0f
            return value.coerceIn(PULSE_MIN, PULSE_MAX)
        }

        fun clampPause(value: Float): Float {
            if (value <= 0f) return 0f
            return if (value < PAUSE_MIN) PAUSE_MIN else value.coerceIn(PAUSE_MIN, PAUSE_MAX)
        }

        fun clampDelay(value: Float): Float = value.coerceIn(S_MIN, S_MAX)

        fun nudge(
            current: Float,
            delta: Float,
            minActive: Float,
            max: Float,
            allowOff: Boolean,
        ): Float {
            if (allowOff && current <= 0f) {
                return when {
                    delta > 0f -> minActive
                    delta < 0f -> max
                    else -> 0f
                }
            }
            val raw = current + delta
            if (raw > max) return if (allowOff) 0f else minActive
            if (raw < minActive) return if (allowOff) 0f else max
            return raw
        }

        fun indexOfValue(values: List<Float>, value: Float): Int {
            val exact = values.indexOfFirst { abs(it - value) < 0.05f }
            if (exact >= 0) return exact
            return values.indices.minBy { abs(values[it] - value) }
        }

        private fun intRange(min: Float, max: Float, step: Float): List<Float> {
            val start = min.toInt()
            val end = max.toInt()
            val st = step.toInt().coerceAtLeast(1)
            return (start..end step st).map { it.toFloat() }
        }
    }

    /** P1 in firmware's 0.1ms integer units */
    val p1X10: Int get() = (p1Ms * 10).toInt()
    /** T in firmware's 0.1ms integer units */
    val tX10: Int get() = (tMs * 10).toInt()
    /** P2 in firmware's 0.1ms integer units */
    val p2X10: Int get() = (p2Ms * 10).toInt()
    /** P3 in firmware's 0.1ms integer units (0 = disabled) */
    val p3X10: Int get() = (p3Ms * 10).toInt()
    /** P4 in firmware's 0.1ms integer units (0 = disabled) */
    val p4X10: Int get() = (p4Ms * 10).toInt()
    /** S in firmware's 0.1s integer units */
    val sX10: Int get() = (sSeconds * 10).toInt()
}
