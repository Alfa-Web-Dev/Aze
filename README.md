# Aze

A personal AI assistant for Android with its own brain-inspired cognitive architecture, built on top of an existing pretrained model.

**Status:** design stage. There is no application code yet.

## The idea in one paragraph

The language model is Aze's language and intuition. It is not Aze's brain. Memory, attention, the world model, reasoning control, self-evaluation and learning live in Aze's own code and data, so they survive a model swap, can be inspected, and can be rolled back.

## Documents

| Read | What it answers |
|---|---|
| [Vision](docs/VISION.md) | What we are building and what must not be compromised |
| [Architecture](docs/ARCHITECTURE.md) | System diagrams, modules, dependencies |
| [Cognitive engine](docs/COGNITIVE_ENGINE.md) | How Aze remembers, reasons and learns |
| [Android and safety](docs/ANDROID_AND_SAFETY.md) | What Android allows, and the rules Aze cannot change |
| [Technology and feasibility](docs/TECHNOLOGY.md) | Choices, research, what is possible now and what is not |
| [Roadmap](docs/ROADMAP.md) | Phases, exit criteria, testing |

## Decisions needed before Phase 1

1. **Target phone:** model, RAM and Android version. This sets the on-device model.
2. **Distribution:** personal sideloaded app, Google Play, or both. The design assumes both, personal first. See [Android and safety](docs/ANDROID_AND_SAFETY.md).
3. **Cloud models:** allowed as an optional fallback, or on-device only. The design assumes optional and off by default.
4. **Languages:** English only, or also Hindi, Hinglish or others.
5. **License:** this repository is public and has no license file yet.
