package com.xteink.vpet

object TimeEngine {
    // Kẹp tối đa 72 giờ để tránh lệch nặng nếu máy để lâu hoặc đổi giờ
    private const val MAX_DELTA_MINUTES = 72 * 60

    fun applyElapsed(state: CareState, nowMs: Long = System.currentTimeMillis()): CareState {
        if (state.dead) return state.copy(lastUpdateMs = nowMs)

        val diffMs = nowMs - state.lastUpdateMs
        if (diffMs <= 0L) {
            // Chặn lùi đồng hồ làm sai lệch mốc thời gian
            return state.copy(lastUpdateMs = nowMs)
        }

        val elapsedMin = (diffMs / 60_000L).toInt().coerceAtMost(MAX_DELTA_MINUTES)
        if (elapsedMin <= 0) return state

        var hunger = state.hunger
        var waste = state.waste
        var careMistakes = state.careMistakes
        var sick = state.sick
        val ageMinutes = state.ageMinutes + elapsedMin

        if (!state.sleeping) {
            val hungerSteps = elapsedMin / 30
            if (hungerSteps > 0) {
                hunger = (hunger + hungerSteps * 10).coerceAtMost(100)
                if (hunger >= 90) {
                    careMistakes += hungerSteps
                }
            }

            val wasteSteps = elapsedMin / 90
            if (wasteSteps > 0) {
                waste = (waste + wasteSteps).coerceAtMost(5)
                if (waste >= 4) {
                    sick = true
                }
            }
        }

        return state.copy(
            hunger = hunger,
            waste = waste,
            ageMinutes = ageMinutes,
            careMistakes = careMistakes,
            sick = sick,
            lastUpdateMs = nowMs
        )
    }
}
