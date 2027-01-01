# Brian — Android personal assistant

Brian 1.2 Agent Preview adds an opt-in Android Accessibility Service bridge to the existing lightweight assistant. It is an early foundation for screen-aware phone actions, not yet a complete autonomous agent.

## Current app
- Local SmolLM2 360M GGUF inference, downloaded on first use.
- Text chat, tap-to-dictate and spoken replies.
- Local conversation history and basic phone shortcuts.
- New optional Accessibility bridge: exposes visible screen labels and callable click-by-label, text-entry and swipe operations to in-app code.

## Enable phone control
Open Android Settings → Accessibility → Installed apps/Downloaded apps → Brian phone control and enable it. Android requires the user to enable this service manually. Disable it any time in the same screen.

## Important limitations
- This preview does not yet connect the language model to the Accessibility bridge as an agent tool loop.
- No wake phrase, background microphone, speaker verification, cloud reasoning, notification access, or automatic multi-step task recovery.
- Accessibility behaviour varies by app and Android version. Sensitive actions must be explicitly confirmed before future automation is connected.
- The small local model is not comparable to a modern cloud reasoning model. Real-device speed, reliability and battery use are not yet measured.

## Open-source notices
The Accessibility bridge is an original minimal implementation informed by the Apache-2.0 MiniSkydive project. No MiniSkydive source file is copied into this preview. See upstream: https://github.com/MiG-NJU/MiniSkydive

## Build
Pushes to main trigger GitHub Actions. Download the debug APK from the completed workflow run.
