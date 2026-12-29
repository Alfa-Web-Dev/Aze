# Cognitive engine

"Brain-inspired" means we borrow useful organizing ideas from cognitive science. It does not mean Aze simulates neurons, is conscious, or understands as a person does.

| Idea borrowed | From | Used for |
|---|---|---|
| Shared workspace with limited capacity | Global Workspace Theory | Working memory |
| Activation that grows with use and fades with time | ACT-R | Recall and forgetting |
| Spreading activation across linked concepts | Semantic networks, HippoRAG | Associative memory |
| Fast experience store, slow knowledge store | Complementary learning systems | Consolidation |
| Predict, observe, learn from the difference | Predictive processing | World model |
| Quick response or deliberate thought | Dual-process accounts | Fast and slow paths |

## Components

| Component | Input → output | How it works | Measured by |
|---|---|---|---|
| Perception | raw text, speech, screen, file → `Observation` | Parsers and the model extract intent, entities, time, source, trust level | Extraction accuracy |
| Attention | observations, goals, candidates → ranked focus set | Score = relevance + goal match + recency + importance + novelty, within a token budget | Needed item is in the focus set |
| Working memory | focus set → context | Goal stack, facts in use, open questions, plan state; cleared or saved when the task ends | Multi-step task success |
| Long-term memory | episodes and knowledge | Three stores, below | Recall, update, abstention |
| Associative memory | cues → connected items | Seed by keyword, vector and entity match; spread over graph edges | Multi-hop recall |
| World model | state and action → expected outcome | Typed entity, relation and causal graph plus current device and task state | Prediction accuracy |
| Reasoning | goal and context → answer or plan | Retrieve, decompose, chain, check; uses calculators, date logic and search over guessing | Task and logic suites |
| Metacognition | draft and evidence → accept, revise, research, ask, abstain | External checks first; confidence from evidence | Calibration |
| Consolidation | episodes → knowledge and skills | Background job while charging | Quality after consolidation |

## Memory

| Store | Holds | Example |
|---|---|---|
| Episodic | What happened, append-only | "On Tuesday the alarm task failed: permission missing" |
| Semantic | Facts and relations | `condensation —causes→ cloud formation` |
| Procedural | How to do things, as versioned step lists | "Send my weekly report" |

A semantic record:

```
Statement(
  subject, predicate, object,
  validFrom, validTo,          // when it was true in the world
  recordedAt, retractedAt,     // when Aze believed it
  confidence, sourceIds,
  origin: USER | OBSERVED | WEB | INFERRED,
  sensitivity: PUBLIC | PERSONAL | SECRET,
  status: CANDIDATE | ACTIVE | SUPERSEDED | QUARANTINED
)
```

- A changed fact closes the old statement instead of overwriting it.
- Web content and model inferences start as `CANDIDATE`. A model's own output is never evidence for itself.
- Forgetting lowers recall priority. Deleting on the user's request removes the data and everything derived from it.
- The user can view, correct, export and erase memory.

### Recall strength

Each item has a base activation `B = ln(Σ t_j^-d)`, where `t_j` is the time since use `j` and `d` is a decay rate (0.5 is the usual ACT-R starting value). Final rank combines `B`, similarity to the cue, spread from linked items and confidence. Weights are tuned on the eval suite, not guessed once and kept.

## World model

It begins as an explicit graph: entities, typed relations (`is-a`, `part-of`, `causes`, `requires`, `enables`, `precedes`), and state (device, apps, ongoing tasks, user routines). Before an action Aze records what it expects. Afterwards it compares. A mismatch is a learning signal: a wrong belief, a changed app or a bad procedure.

A learned neural world model is research (see [Technology](TECHNOLOGY.md)). The interface `predict(state, action)` lets one be added later.

## Metacognition

Models are unreliable judges of their own reasoning, so Aze does not treat "are you sure?" as verification. In order of trust:

1. Deterministic checks: schema, arithmetic, dates, code execution, did the action actually happen.
2. Evidence checks: is each claim backed by a stored or cited source; do sources disagree.
3. Independent model check: a fresh context that sees the claim and evidence, not the draft's reasoning.
4. Self-report: a weak signal only.

Confidence is computed from source trust, source independence, age, contradictions and check results, then calibrated against labelled test cases. Low confidence leads to research, a question or "I don't know".

## The learning cycle

| Step | What Aze does | Output |
|---|---|---|
| Observe | Capture input with source and time | Episode |
| Understand | Extract meaning and intent | Candidate statements |
| Associate | Link to what is known; find conflicts | New edges, conflict flags |
| Reason | Infer and plan | Inferences marked `INFERRED` |
| Apply | Answer or act | Prediction and action |
| Evaluate | Compare with outcome, user correction, checks | Success or error record |
| Learn | Update confidence, record mistake and cause, propose a skill | Proposals |
| Consolidate | Merge, summarize, promote, decay | Stable knowledge |

```mermaid
stateDiagram-v2
    [*] --> Candidate: observed
    Candidate --> Active: confirmed by user or independent sources
    Candidate --> Quarantined: conflicts or untrusted
    Quarantined --> Active: resolved
    Active --> Superseded: newer fact
    Active --> Quarantined: contradiction found
    Superseded --> [*]
```

## Five kinds of change, kept separate

| Kind | What changes | When | Gate | Undo |
|---|---|---|---|---|
| Memory update | Data rows | Continuously | Source and trust rules | Revert record |
| Knowledge retrieval | Nothing | Each request | Not learning | — |
| Procedure learning | A versioned skill | After repeated success or user teaching | Dry run, tests, user approval | Previous version |
| Weight fine-tuning | Model or adapter | Rarely, off the phone | Full eval beats current | Previous model file |
| New tool | Code | On proposal | Sandbox, tests, code review | Git revert or disable |

## Self-improvement loop

```mermaid
flowchart LR
    G["Detect gap or repeated error"] --> P["Write proposal"]
    P --> S["Test in sandbox"]
    S --> E{"Beats baseline, no safety regression?"}
    E -->|no| X["Reject and record why"]
    E -->|yes| H["User approves"]
    H --> V["Deploy as new version"]
    V --> M{"Monitor"}
    M -->|worse| RB["Roll back"]
    M -->|fine| K["Keep"]
```

The loop may change prompts, retrieval weights, skills and, through reviewed pull requests, code. It may not change the policy engine, the evaluation gates or its own permissions.
