package dev.aze.eval

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SeedCasesTest {
    @Test fun everySeedCasePasses() {
        val report = run(seedCases)
        assertEquals(emptyList<String>(), report.failed)
        assertEquals(10, report.passed.size)
    }

    @Test fun gateFailsOnAFailingOrCrashingCaseAndOnNoCases() {
        assertFalse(run(listOf(EvalCase("no") { false })).ok)
        assertFalse(run(listOf(EvalCase("boom") { error("boom") })).ok)
        assertFalse(run(emptyList()).ok)
    }
}
