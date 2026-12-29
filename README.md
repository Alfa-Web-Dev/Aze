# Aze

A personal AI assistant for Android with its own brain-inspired cognitive architecture, built on top of an existing pretrained model.

**Status:** early Phase 1 and part of Phase 2: on-device chat with persistent memory. Personal use only; not published on Google Play. Not yet tried on a phone.

## Use it

1. Download `aze-debug-apk` from the latest [Actions run](https://github.com/Alfa-Web-Dev/Aze/actions) and install it (64-bit phone, Android 12 or newer).
2. In your browser, download `gemma-4-E2B-it.litertlm` (about 2.6 GB) from [litert-community](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/main). You need room for two copies until you delete the download.
3. In Aze, open the menu, then **Settings → Import model file**.

Phone commands work even without a model: "open YouTube", "torch on karo", "set timer for 5 minutes", "subah 6 baje ka alarm lagao", "call 98…", "whatsapp 98… saying …", "youtube pe … search karo", "navigate to …". Calls and messages are only prepared; you press Call or Send.

Tell it things ("My name is …", "mujhe chai pasand hai", "remember that …"). Teach it how things connect ("learn that clouds cause rain"), then ask "how does rain happen?". Say "forget my city" or use **Settings → Memory** to remove them.

**Before installing a newer build:** debug builds are signed with a different key each time, so you must uninstall first, which erases memory and the model. Use **Settings → Export backup** beforehand and keep the model download.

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
