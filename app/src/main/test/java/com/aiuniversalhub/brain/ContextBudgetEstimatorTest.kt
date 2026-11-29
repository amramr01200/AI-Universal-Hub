package com.aiuniversalhub.brain

import org.junit.Assert.*
import org.junit.Test

class ContextBudgetEstimatorTest {
    @Test fun blankTextHasZeroEstimatedTokens() { assertEquals(0, ContextBudgetEstimator.estimateTokens("  ")) }
    @Test fun nonBlankTextHasPositiveEstimate() { assertTrue(ContextBudgetEstimator.estimateTokens("مرحبا AI") > 0) }
    @Test fun remainingBudgetIsClampedAtZero() { assertEquals(0, ContextBudgetEstimator.remaining(100, 120)) }
    @Test fun missingOrInvalidBudgetIsUnknown() {
        assertNull(ContextBudgetEstimator.remaining(null, 2))
        assertNull(ContextBudgetEstimator.remaining(100, null))
        assertNull(ContextBudgetEstimator.remaining(0, 2))
    }
}
