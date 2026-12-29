# Aze

A personal AI assistant for Android with its own brain-inspired cognitive architecture, built on top of an existing pretrained model.

**Status:** Phase 0 (foundations). Personal use only; not published on Google Play.

## Build and test

GitHub Actions runs the tests and builds the APK on every push; download `aze-debug-apk` from the run. With an Android SDK and JDK 17: `./gradlew verify test :android:app:assembleDebug`.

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

## Open decisions

1. **Target phone:** model, RAM and Android version. This sets the on-device model. Needed for Phase 1.
2. **Cloud models:** the code keeps them off by default; say if they should never be allowed.
3. **Languages:** English only, or also Hindi, Hinglish or others.
4. **Signing key:** needed before Phase 2. CI debug builds use a throwaway key, so a new build cannot update the old one, and uninstalling would erase memory.
5. **License:** this repository is public and has no license file yet.
