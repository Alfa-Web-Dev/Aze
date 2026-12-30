# Android and safety

Facts checked on 29 December 2026. Platform rules change often; recheck at the start of each phase.

## Constraints that shape the design

1. **Aze is for personal use and is not published on Google Play** (decided 29 December 2026). Play bans AI-driven control through the Accessibility API ([policy](https://support.google.com/googleplay/android-developer/answer/10964491)), so publishing later would mean removing that feature.
2. **AppFunctions cannot yet call other apps for us.** Executing other apps' functions needs `EXECUTE_APP_FUNCTIONS`, which Android grants only to authorized system assistants ([docs](https://developer.android.com/ai/appfunctions)).
3. **Screen capture needs consent for every session** ([MediaProjection](https://developer.android.com/media/grow/media-projection)).
4. **Android 17 Advanced Protection blocks non-accessibility apps from accessibility services** ([report](https://thehackernews.com/2026/10/android-17-advanced-protection-locks.html)). Aze must work without them when this is on.
5. **Microphone use from the background is restricted** ([docs](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)). Hands-free use needs the user to choose Aze as the device assistant (`VoiceInteractionService`).
6. **Developer verification goes global in 2027** ([Android](https://developer.android.com/developer-verification/guides)). Aze needs a registration plan, or installation through ADB or the advanced sideloading flow.

## One personal build

Aze is installed on your own device only. Operating other apps uses an AccessibilityService that you switch on yourself in Settings. This is a permission Android offers to the user; it bypasses no protection. Screen capture still asks for consent each session. Because this permission is powerful, the trusted kernel below applies to every action.

## Action ladder

Use the highest rung that works.

1. Official Android API or intent
2. A service's own API or MCP server
3. AppFunctions, if Android ever opens access to us
4. User does the last tap while Aze guides
5. UI automation

## Trusted kernel

`core:policy` sits outside the model and outside self-improvement.

| Tier | Examples | Rule |
|---|---|---|
| 0 Read public | Web search | Allowed, logged |
| 1 Read personal | Calendar, screen | Permission per capability |
| 2 Reversible change | Create a draft or reminder | Allowed within a granted scope, with undo |
| 3 Sensitive | Send, delete, share, install | Confirm each time, showing exact content and target |
| 4 Forbidden | Passwords, OTPs, payments, banking apps, security settings, granting itself permissions | Refused |

Also: a visible stop button during tasks, limits on steps and spend, an append-only audit log the user can read, and confirmations drawn by native UI that automation cannot tap.

## Hostile content

A web page, message or screenshot can contain text written to hijack an agent.

```mermaid
flowchart LR
    U["User request (trusted)"] --> PL["Planner: writes the plan"]
    W["Web, screen, files, messages (untrusted)"] --> Q["Reader: no tools, returns typed data only"]
    PL --> EX["Executor"]
    Q -->|labelled values| EX
    EX --> POL{"Policy: may this value flow there?"}
    POL -->|yes| A["Action"]
    POL -->|no| C["Block or ask user"]
```

This follows the [CaMeL](https://arxiv.org/abs/2503.18813) design of separating planning from untrusted data. It reduces injection risk but does not remove every attack: on-screen content can still steer an agent among the steps a plan allows ([computer-use study](https://arxiv.org/abs/2601.09923)). Memory is protected too: untrusted text cannot create a skill, a permission or an `ACTIVE` fact.

## Privacy

- Database encrypted, key held in Android Keystore.
- No telemetry by default.
- `SECRET` data never leaves the device. `PERSONAL` data leaves only if the user enables a cloud model, with a visible indicator.
- Never commit personal data, API keys or memory exports to this repository. It is public.

## Protecting the safety rules

`core/policy/`, `core/learning/`, `eval/` and `.github/` are listed in CODEOWNERS, and `ProposalGuard` rejects self-improvement proposals that touch them or the build files. Protect `main` on GitHub: require a pull request and a passing CI run. Required owner approval becomes useful once Aze proposes changes from a separate account, because GitHub does not let an author approve their own pull request. Any token Aze later uses to propose pull requests must not be able to merge them or edit repository settings.

## Screen control as built

The owner approves a multi-step task once. `ScreenGuard` then checks every step: ordinary taps,
typing and scrolling run; sending, deleting, installing, calling, confirming and unnamed buttons
ask again; payment, bank, password, permission and system-settings screens are refused even if
approved. A task is limited to 15 steps and has a stop button. Screen content is not stored.
The guard works from app names and button labels, so it is a strong filter, not a proof: a button
with a misleading label, or a money app with an unusual name, could get through.
