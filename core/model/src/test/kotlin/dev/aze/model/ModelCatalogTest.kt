package dev.aze.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {
    @Test
    fun everyDownloadIsPinnedAndCheckable() {
        val models = ModelCatalog.models
        assertEquals(models.size, models.map { it.id }.distinct().size)
        models.forEach {
            assertTrue(it.url, Regex("""https://huggingface\.co/litert-community/.+/resolve/[0-9a-f]{40}/.+\.litertlm""").matches(it.url))
            assertTrue(it.id, Regex("[0-9a-f]{64}").matches(it.sha256))
            assertTrue(it.id, it.bytes > 100_000_000L)
        }
    }
}
