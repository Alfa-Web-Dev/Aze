# Architecture

## Principles

1. **The brain is model-independent.** Every model sits behind a `ModelGateway` interface.
2. **The core is plain Kotlin.** It has no Android imports, so it is tested on any machine and in CI.
3. **On-device first.** Personal data stays on the phone unless the user allows otherwise.
4. **The model proposes, code decides.** Permissions, confirmations and memory writes are enforced by deterministic code.
5. **Everything learned is versioned** and traceable to its source, so it can be undone.

## System overview

```mermaid
flowchart TB
    subgraph APP["Android shell"]
        UI["Chat and voice UI"]
        SENSE["Sensors: text, speech, screen, files, notifications"]
        ACT["Actuators: intents, app APIs, automation"]
    end

    subgraph BRAIN["Cognitive core (pure Kotlin)"]
        PER["Perception"] --> ATT["Attention"]
        ATT --> WM["Working memory"]
        WM <--> ASSOC["Associative retrieval"]
        WM <--> WORLD["World model"]
        WM --> REASON["Reasoning and planning"]
        REASON --> META["Metacognition"]
        META -->|revise| REASON
    end

    subgraph MEM["Long-term memory (encrypted SQLite)"]
        EPI["Episodic"]
        SEM["Semantic graph"]
        PROC["Procedural skills"]
    end

    subgraph GATE["Trusted kernel"]
        POLICY["Policy engine"]
        AUDIT["Audit log"]
    end

    MODEL["Model gateway: on-device, optional cloud"]

    SENSE --> PER
    UI <--> PER
    ASSOC <--> MEM
    META -->|answer| UI
    REASON -->|action request| POLICY
    POLICY -->|allowed or confirmed| ACT
    POLICY --> AUDIT
    ACT -->|outcome| PER
    PER -.-> MODEL
    REASON -.-> MODEL
    MEM --> CONS["Consolidation and learning"]
    CONS --> MEM
```

## One request, end to end

```mermaid
sequenceDiagram
    actor U as User
    participant P as Perception
    participant A as Attention and working memory
    participant M as Memory
    participant R as Reasoner
    participant C as Metacognition
    participant L as Learning

    U->>P: "How does rain happen?"
    P->>A: intent = explain, topic = rain
    A->>M: cues: rain, water, weather
    M-->>A: linked concepts: evaporation, cooling, condensation, clouds
    A->>R: focused context, not the whole database
    R->>R: order the causal chain
    R->>C: draft plus the evidence used
    C->>C: any missing link or unsupported step?
    C-->>U: explanation, with uncertainty if any
    C->>L: record episode and outcome
    Note over L: later: strengthen links used, note gaps
```

## Fast path and slow path

A phone cannot afford many model calls for every message.

```mermaid
flowchart LR
    IN["Input"] --> R{"Router: familiar, low risk, confident?"}
    R -->|yes| FAST["Fast path: retrieve, one model call"]
    R -->|no| SLOW["Slow path: plan, verify, research, revise"]
    FAST --> CHK{"Cheap checks pass?"}
    CHK -->|yes| OUT["Respond"]
    CHK -->|no| SLOW
    SLOW --> OUT
```

## Modules

| Module | Responsibility | Depends on |
|---|---|---|
| `core:types` | Shared data types and interfaces | nothing |
| `core:model` | `ModelGateway`, routing, structured output | types |
| `core:memory` | Episodic, semantic, procedural stores; retrieval | types |
| `core:cognition` | Perception, attention, working memory, world model, reasoning, metacognition | types, model, memory |
| `core:learning` | Consolidation, skill learning, datasets, proposals | types, model, memory, eval |
| `core:policy` | Risk tiers, confirmations, data-flow rules, audit | types |
| `core:tools` | Tool registry and sandboxed execution | types, policy |
| `android:app` | UI, settings, memory inspector | all |
| `android:voice`, `android:screen`, `android:actions` | Platform adapters | types, policy |
| `android:runtime` | On-device model engines | model |
| `eval` | Benchmarks and regression gates | core modules |

```mermaid
flowchart BT
    types["core:types"]
    model["core:model"] --> types
    memory["core:memory"] --> types
    policy["core:policy"] --> types
    tools["core:tools"] --> policy
    cog["core:cognition"] --> model
    cog --> memory
    learn["core:learning"] --> memory
    learn --> model
    evalm["eval"] --> cog
    learn --> evalm
    app["android:*"] --> cog
    app --> tools
    app --> learn
```

`core:cognition` never imports `core:tools`. It emits action requests; only the policy layer can turn one into an action.

## Planned repository layout

```
core/{types,model,memory,cognition,learning,policy,tools}
android/{app,voice,screen,actions,runtime}
eval/{suites,fixtures}
training/          # later: dataset and fine-tuning scripts
docs/
.github/workflows/ # build, test, eval gates, APK artifact
```
