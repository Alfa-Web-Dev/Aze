package dev.aze.memory

import dev.aze.types.Origin
import dev.aze.types.Sensitivity
import dev.aze.types.Statement
import dev.aze.types.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryTest {
    private fun fact(id: String, origin: Origin) =
        Statement(id, "rain", "needs", "condensation", origin, Sensitivity.PUBLIC, 0.5, 1L, 1L)

    @Test fun callerCannotChooseStatus() {
        val stored = InMemoryStore().add(fact("1", Origin.WEB).copy(status = Status.ACTIVE))
        assertEquals(Status.CANDIDATE, stored.status)
    }

    @Test fun confirmedCandidateIsRecalled() {
        val store = InMemoryStore()
        store.add(fact("1", Origin.WEB))
        store.confirm("1")
        assertEquals(1, store.recall("rain", "needs").size)
    }

    @Test fun frequentAndRecentUseRaisesActivation() {
        val now = 1_000_000L
        assertTrue(activation(listOf(900_000L, 950_000L), now) > activation(listOf(900_000L), now))
        assertTrue(activation(listOf(990_000L), now) > activation(listOf(10_000L), now))
    }
}
