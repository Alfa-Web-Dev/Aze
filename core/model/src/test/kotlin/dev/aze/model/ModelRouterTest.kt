package dev.aze.model

import dev.aze.types.Sensitivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelRouterTest {
    private val local = FakeModel("local")
    private val cloud = FakeModel("cloud", onDevice = false)

    private fun pick(router: ModelRouter, s: Sensitivity) = router.select(s, needsStrongModel = true).id

    @Test fun cloudIsOffByDefault() {
        assertEquals("local", pick(ModelRouter(local, cloud), Sensitivity.PUBLIC))
    }

    @Test fun enabledCloudNeverReceivesSecrets() {
        val router = ModelRouter(local, cloud, cloudEnabled = true)
        assertEquals("cloud", pick(router, Sensitivity.PERSONAL))
        assertEquals("local", pick(router, Sensitivity.SECRET))
    }

    @Test fun fakeModelReplies() = runBlocking {
        assertEquals("hi", local.generate(Prompt("", "hi", Sensitivity.PUBLIC)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun remoteModelCannotPoseAsLocal() {
        ModelRouter(cloud)
    }
}
