# Brian — Offline-first Android Assistant

Brian Alpha 0.5 is a native Android app built with Kotlin and Android's standard UI widgets. It does not use a WebView and does not require an API key to start.

## Offline baseline
- Local greeting and assistant/help responses
- Current time and date
- Basic arithmetic with parentheses
- Up to 100 quick notes saved on-device, with note listing, copy and share actions
- Launch Android Settings, Wi-Fi, Bluetooth, camera, phone dialer, and installed apps by name
- Open the system alarm screen
- Chat history stored locally on the device
- Battery percentage and charging-state summary
- Optional Android speech recognition and text-to-speech

## Important limitations
The offline baseline is a lightweight command and intent handler, not a generative large language model. It cannot answer arbitrary factual questions like a full AI model. Speech recognition may rely on an installed Android speech service and may need network access depending on the device. Web search requires connectivity. Some actions depend on installed system apps and Android permissions.

A future release can optionally bundle a compact on-device language model, subject to device storage, RAM, CPU and battery constraints. An API provider can remain optional, never a startup requirement.

## Build
Pushes to `main` trigger the GitHub Actions Android build. Download the `brian-alpha-debug-apk` artifact from the completed run.


## Alpha 0.6 voice build
- Redesigned native conversation home with a welcome panel and quick prompt chips.
- Offline English speech recognition powered by Vosk small English model, bundled into the APK by CI.
- Spoken replies use Android Text-to-Speech.
- The English speech model is included in the APK, so voice recognition works after installation without downloading a model separately.
