# Technology and feasibility

Checked on 29 December 2026. Benchmark on your own phone before fixing any model choice.

## Choices

| Area | Start with | Alternative | Why |
|---|---|---|---|
| Language and UI | Kotlin, coroutines, Jetpack Compose | — | Native access to Android |
| On-device runtime | [LiteRT-LM](https://github.com/google-ai-edge/LiteRT-LM) | llama.cpp | Kotlin API, GPU and NPU, function calling, Apache 2.0 |
| Main model | Gemma 4 E2B (about 2.6 GB file) | Gemma 4 E4B (12 GB phones), Qwen3.5 4B | Apache 2.0, image and audio input |
| Embeddings | EmbeddingGemma | EmbeddingGemma 2 | Compare size and recall in Phase 1 |
| Optional larger model | Any API behind `ModelGateway` | Qwen4-35B-A3B on your own computer | Hard reasoning |
| Storage | SQLite with FTS5; graph as tables | — | One encrypted file, no server |
| Vector search | Exact search in Kotlin | [sqlite-vec](https://github.com/vlasky/sqlite-vec) | Simple first; sqlite-vec is pre-1.0 |
| Speech | Android on-device recognizer and TTS | A Whisper-class model | No extra download to start |
| Background work | WorkManager | — | Consolidate while charging and idle |
| CI | GitHub Actions | — | Builds the APK; no local setup required |
| Fine-tuning | PEFT or Unsloth on a rented GPU | — | Phones do not train |

For scale: the [E2B model card](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm) reports about 47 output tokens per second and about 1.7 GB of memory on the CPU of a Galaxy S26 Ultra, a flagship. Mid-range phones will be slower. Small models are also clearly weaker at hard reasoning, which is why the cognitive layer uses tools and checks and can route upward.

## Memory frameworks

Zep/Graphiti, Mem0, Letta, A-Mem and HippoRAG are useful references. We build our own store because memory is the core of this project, it must run inside an Android app, and it needs provenance and trust rules. Borrowed ideas: time-aware facts (Zep), self-linking notes (A-Mem), graph spreading (HippoRAG), background consolidation (several). Vendor benchmark scores are self-reported; we run our own.

## Learning methods

| Method | Use | Phase |
|---|---|---|
| Retrieval over memory | Knowledge and personal facts | 2 |
| Consolidation and reflection | Turn episodes into knowledge | 6 |
| Skill learning from successful traces | Procedures | 6 |
| Prompt and retrieval-weight search against evals | Behaviour tuning | 7 |
| LoRA fine-tuning on verified data | Format, style, routing, extraction | 8 |
| Distillation into small task models | Faster router, extractor, verifier | 9 |

Fine-tuning suits behaviour and skills, not fast-changing facts. Repeated weight updates can erase earlier abilities (catastrophic forgetting, still open: [survey](https://arxiv.org/abs/2603.12658)). Plan to merge adapters into the model before converting it for the phone; loading separate adapters at run time in LiteRT-LM is not confirmed.

## Feasibility

### Achievable now with ordinary resources

- On-device chat and voice with a small pretrained model
- Episodic, semantic and procedural memory with association and forgetting
- Attention, working memory and explicit world graph
- Web research with source comparison, document understanding
- Planning with tools, evidence-based checking, user confirmation
- Skill learning, evaluation gates, rollback

### Achievable with effort or some paid compute

- Reliable UI automation across changing apps (`personal` build)
- LoRA fine-tuning on your verified data
- Small distilled specialist models
- Always-available voice as device assistant
- Aze drafting its own tools as pull requests

### Open research

- Learning continuously in the weights without forgetting
- Dependable self-evaluation without external evidence ([study](https://arxiv.org/abs/2310.01798))
- A learned world model that generalizes causal structure
- Human-level common sense and transfer
- Full defence against prompt injection

### Needs very large resources

- A competitive foundation model trained from scratch. This takes large GPU clusters, very large licensed datasets and a team.

## Path to custom neural models

```mermaid
flowchart LR
    A["Stage 1: pretrained model plus cognitive layer"] --> B["Stage 2: LoRA adapters on verified data"]
    B --> C["Stage 3: distilled specialist models"]
    C --> D["Stage 4: research architectures, e.g. memory-augmented small models"]
    D --> E["Stage 5: own foundation model, only if resources exist"]
```

Each stage starts only when an eval shows the previous one is the limit. From Phase 2 we log consented, labelled examples so later stages have data. Check each model's license before training on its outputs.
