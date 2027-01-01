# Brian — Android personal assistant

Brian is a native Kotlin Android app. Alpha 1.1 keeps the lightweight on-device SmolLM2 360M chat baseline and adds direct answers for time, battery and connectivity, plus more app-launch shortcuts.

## Current capabilities
- On-device SmolLM2 360M Instruct GGUF Q4_K_M inference (downloaded on first use; approximately 271 MB).
- Text chat, tap-to-dictate using Android speech recognition, and spoken replies using Android Text-to-Speech.
- Local conversation history.
- Phone shortcuts: launch supported apps, open the dialer for review, open the alarm UI, flashlight, and selected Android settings panels.
- Direct device answers for local time, battery level/charging state, and internet connectivity.

## Important limitations
This is still an early assistant, not a full autonomous phone agent. It does not currently implement a wake phrase, always-on/background listening, speaker verification, Android Accessibility screen control, notification reading/replies, cloud AI, general multi-step task planning, or task recovery. App launch shortcuts depend on the app being installed and visible to Android.

The local 360M model is intentionally small. It is not comparable to a modern cloud model for reasoning or factual knowledge. No API key or cloud inference is used by this build.

## Device expectations
The model is approximately 271 MB on disk. Runtime memory use is higher and performance depends on the phone CPU, RAM, thermal state and Android background load. Real-device performance and battery use must be measured on the target phone.

## Build
Pushes to main trigger the GitHub Actions Android build. Download the debug APK artifact from the completed workflow run.