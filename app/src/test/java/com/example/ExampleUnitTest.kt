package com.example

import com.example.data.repository.EyeSafetyRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun eyeSafetyScore_healthyUsage_returns100() {
        val score = EyeSafetyRepository.computeEyeSafetyScore(
            alertCount = 0,
            screenMinutes = 60,
            dailyLimitMinutes = 120,
            avgDistanceCm = 38,
            minSafeDistanceCm = 30
        )
        assertEquals(100, score)
    }

    @Test
    fun eyeSafetyScore_closeAlertsAndOvertime_penalizesAppropriately() {
        val score = EyeSafetyRepository.computeEyeSafetyScore(
            alertCount = 5,
            screenMinutes = 180,
            dailyLimitMinutes = 120,
            avgDistanceCm = 24,
            minSafeDistanceCm = 30
        )
        assertEquals(56, score)
    }

    @Test
    fun eyeSafetyScore_extremePenalty_clampsToMinimum15() {
        val score = EyeSafetyRepository.computeEyeSafetyScore(
            alertCount = 30,
            screenMinutes = 500,
            dailyLimitMinutes = 60,
            avgDistanceCm = 12,
            minSafeDistanceCm = 40
        )
        assertTrue(score == 15)
    }
}
