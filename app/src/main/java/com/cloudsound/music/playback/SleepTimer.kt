package com.cloudsound.music.playback

enum class SleepMode { OFF, MINUTES, AFTER_TRACK }

/** 睡眠定时状态：倒计时分钟数，或「播完当前这首」。 */
data class SleepTimerState(
    val mode: SleepMode = SleepMode.OFF,
    val remainingMs: Long = 0L,
    val totalMinutes: Int = 0
) {
    val isActive: Boolean get() = mode != SleepMode.OFF
}
