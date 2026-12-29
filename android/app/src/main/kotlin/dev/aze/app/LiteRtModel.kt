package dev.aze.app

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import dev.aze.model.ModelGateway
import dev.aze.model.Prompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.toList

/**
 * An on-device model run by LiteRT-LM. Each turn gets a fresh conversation, because
 * deciding what the model sees is the brain's job, not the runtime's.
 * The constructor loads the model and must not run on the main thread.
 */
class LiteRtModel(path: String, useGpu: Boolean, cacheDir: String) : ModelGateway, AutoCloseable {
    override val id = "litert-lm"
    override val onDevice = true

    private val engine = Engine(
        EngineConfig(
            modelPath = path,
            backend = if (useGpu) Backend.GPU() else Backend.CPU(),
            cacheDir = cacheDir,
        ),
    ).also { it.initialize() }

    override fun stream(prompt: Prompt): Flow<String> = flow {
        val config = ConversationConfig(
            systemInstruction = Contents.of(prompt.system),
            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7),
        )
        engine.createConversation(config).use { conversation ->
            conversation.sendMessageAsync(prompt.user).collect { emit(it.toString()) }
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun generate(prompt: Prompt): String = stream(prompt).toList().joinToString("")

    override fun close() = engine.close()
}
