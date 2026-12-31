# Brian — On-device conversational AI for Android

Brian is a native Kotlin Android chat app. Its primary purpose is natural English conversation powered by a language model running locally on the phone. No API key or cloud inference service is required.

## Alpha 0.7 model

- Runtime: llama.cpp Android (CPU/ARM NEON).
- Model: SmolLM2 360M Instruct, GGUF Q4_K_M (approximately 271 MB).
- Model download: first-run, from Hugging Face, stored in app-private storage. It is downloaded once and reused.
- Initial inference configuration: 1,024-token context, two CPU threads, up to 180 generated tokens.
- Chat history: last messages are stored locally and supplied as context.
- Spoken replies: Android Text-to-Speech can read generated answers aloud.

The APK contains the Android app and inference runtime; the language model is downloaded separately on first setup to avoid shipping a very large APK. The first model download needs internet access. After it is installed, text generation works offline.

## Device expectations

This is a conservative first model for a 4 GB RAM phone, not a claim that every device will run it smoothly. Generation speed, available memory, and thermal behavior depend on the phone's processor and Android background load. The model is small and its reasoning and factual knowledge are limited compared with larger models.

## Build

Pushes to main trigger the GitHub Actions Android build. Download the brian-alpha-0.7-debug-apk artifact from the completed workflow run.
