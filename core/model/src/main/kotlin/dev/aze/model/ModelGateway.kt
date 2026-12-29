package dev.aze.model

import dev.aze.types.Sensitivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class Prompt(val system: String, val user: String, val sensitivity: Sensitivity)

/** Every model, on-device or remote, is used through this interface. */
interface ModelGateway {
    val id: String
    val onDevice: Boolean
    suspend fun generate(prompt: Prompt): String

    /** The reply in pieces as it is produced. Engines that can stream override this. */
    fun stream(prompt: Prompt): Flow<String> = flow { emit(generate(prompt)) }
}

/** Returns scripted replies so the cognitive core can be tested without a real model. */
class FakeModel(
    override val id: String = "fake",
    override val onDevice: Boolean = true,
    private val reply: (Prompt) -> String = { it.user },
) : ModelGateway {
    override suspend fun generate(prompt: Prompt): String = reply(prompt)
}

/** Picks a model while keeping private data where the user allows it. Cloud is off by default. */
class ModelRouter(
    private val local: ModelGateway,
    private val cloud: ModelGateway? = null,
    var cloudEnabled: Boolean = false,
) {
    init {
        require(local.onDevice) { "local model must run on the device" }
    }

    fun select(sensitivity: Sensitivity, needsStrongModel: Boolean): ModelGateway {
        val remote = cloud ?: return local
        val permitted = cloudEnabled && sensitivity != Sensitivity.SECRET
        return if (permitted && needsStrongModel) remote else local
    }
}
