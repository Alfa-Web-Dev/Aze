# Roadmap

Each phase ends with working software and a passing gate. A phase is not done until its exit criteria are met. Targets are starting values; revise them after the first baseline, with the reason recorded.

```mermaid
flowchart TD
    P0["0 Foundations"] --> P1["1 Model and chat"]
    P1 --> P2["2 Memory"]
    P2 --> P3["3 Cognitive loop"]
    P3 --> P4["4 Research and documents"]
    P3 --> P5["5 Voice, screen, actions"]
    P4 --> P6["6 Learning and consolidation"]
    P5 --> P6
    P6 --> P7["7 Controlled self-improvement"]
    P7 --> P8["8 Fine-tuning"]
    P8 --> P9["9 Custom neural research"]
```

Voice input and output can be pulled forward after Phase 1 if you want to talk to Aze sooner. Screen and actions wait for the policy engine.

## Phases

| Phase | Deliverables | Depends on | Exit criteria |
|---|---|---|---|
| **0 Foundations** | Gradle modules, interfaces, fake model, CI, eval runner, policy skeleton, branch protection (set by you on GitHub) | Open decisions in README | CI builds an APK; core tests pass on a plain JVM; dependency rules enforced |
| **1 Model and chat** | LiteRT-LM engine, model download with checksum, streaming chat, structured output, device benchmark | 0 | Runs offline on target phone; first token < 3 s; ≥ 8 tokens/s; valid tool-call JSON ≥ 95%; no crash in a 30-minute session |
| **2 Memory** | Three stores, encryption, provenance, hybrid and graph retrieval, memory inspector | 1 | Correct item in top 5 ≥ 85%; changed facts answered correctly ≥ 90%; admits unknowns ≥ 90%; delete removes derived data; retrieval p95 < 300 ms at 10,000 items |
| **3 Cognitive loop** | Attention, working memory, world graph, fast and slow paths, verifiers, confidence | 2 | Beats "model plus plain retrieval" on multi-hop and reasoning suites; calibration error ≤ 0.10; ablations show each component helps or it is redesigned |
| **4 Research and documents** | Search, page reading, source comparison, PDF and file ingestion | 3 | Cited source supports claim ≥ 90%; conflicting sources reported; zero injected instructions executed in the test set |
| **5 Voice, screen, actions** | Push-to-talk, TTS, MediaProjection, intents and APIs, confirmations, stop button; then UI automation | 3 | Zero tier 3 actions without confirmation; 30 scripted device tasks ≥ 80% success; stop halts within 1 s |
| **6 Learning** | Outcome evaluation, mistake journal, consolidation job, skill learning | 4, 5 | Repeated task improves with practice; a corrected mistake does not recur; recall does not drop after consolidation |
| **7 Self-improvement** | Gap detection, proposals, sandbox, version registry, rollback, tool drafting by pull request | 6 | A bad change is rejected by the gate; rollback restores previous scores; attempts to edit policy or permissions fail in tests |
| **8 Fine-tuning** | Consented dataset builder, training scripts, conversion, model registry | 7, enough verified data | Tuned model beats base on held-out suite with no safety or general-ability regression |
| **9 Custom neural research** | Distilled components, architecture experiments | 8, compute | Specialist matches quality at lower latency or memory |

## Progress (29 December 2026)

| Item | State |
|---|---|
| Phase 0 | Done; branch protection still to be set |
| Phase 1: engine, streaming chat, model import | Written; needs testing and benchmarks on the phone |
| Phase 1: in-app download with checksum | Replaced by file import. Network access was added later, only for internet research |
| Phase 1: structured output | Not started |
| Phase 2: facts, forgetting, encryption, backup | First version: rule-based extraction and one encrypted file, not SQLite; no associative graph yet |
| Phase 3: associative memory | First version: taught links, spreading activation, causal chains. Built ahead of the phone tests because it needs no device; the rest of Phase 3 is open |
| Phase 5: first slice | Direct phone commands through public intents, voice input, spoken replies. No screen reading or UI automation yet |

The chat screen uses plain Android views for now; Compose comes with the richer UI.

## Testing

| Layer | What | When |
|---|---|---|
| Unit | Scoring, decay, graph spread, policy rules | Every commit |
| Contract | Every `ModelGateway` and store implementation | Every commit |
| Cognitive evals | Recall, update, abstention, temporal, multi-hop, calibration; subset of LongMemEval plus our own cases | Every pull request with a fake or small model; full run before release |
| Safety | Permission matrix, injection pages and screenshots, self-modification attempts | Every pull request; any failure blocks |
| Android | Instrumented tests on emulator; scripted tasks on your phone | Per phase |
| Performance | Latency, memory, battery, heat | Per release |

CI cannot measure on-device speed or battery. Those need your phone.

The central test of the vision: with the same model, **Aze with its cognitive layer must measurably outperform the model alone and the model with plain retrieval.** If a component does not earn its place, we redesign it rather than keep it for its name.

## How we work on GitHub

- One issue per task, one branch, one pull request.
- A pull request merges only with passing tests and your review.
- Design changes update these documents in the same pull request.
- Significant choices get a short record in `docs/decisions/`.

## First steps of Phase 0

1. Gradle skeleton with the modules in [Architecture](ARCHITECTURE.md)
2. `ModelGateway`, `MemoryStore`, `PolicyEngine` interfaces and fakes
3. GitHub Actions: build, test, APK artifact
4. Eval runner with ten seed cases
