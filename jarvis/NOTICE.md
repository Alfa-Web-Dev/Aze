# Source of this folder

The Android app in `jarvis/` comes from DeepX Jarvis by Dipesh Kumar Yadav
(https://github.com/Dipeshkrydv/deepx-jarvis, commit dfc1cbb, 2026-12-29).

The owner of Aze states that the author is a friend and permits this use. The source repository
had no licence file for the application when it was copied. Ask the author to add one, or to
confirm the permission in writing, before this code is shared further. Bundled fonts carry their
own licences in `app/src/main/assets/`.

## Changed for Aze
- Installs as `dev.aze.app`, named Aze, 64-bit ARM only.
- The native model engine is bundled instead of downloaded when the app runs.
- The original project's update check is switched off.
- Its CI workflow, desktop scripts, server and Gradle wrapper were not copied.
