# Brian — Android Personal AI Agent

Brian Alpha 0.1 is a starter Android project intended for a low-resource Android phone.

## Included
- A simple Brian home screen
- Tap-to-listen speech recognition using the Android speech service
- Text input
- A GitHub Actions workflow that builds a debug APK and stores it as an artifact

## Not included yet
This is **not yet the complete AI agent**. It does not yet connect to an AI provider, run a wake word in the background, control other apps, read the screen, or fill forms. Those features need later implementation and testing, with Android permissions and platform restrictions respected.

## Build
The workflow runs on pushes to main. Download the `brian-alpha-debug-apk` artifact from a completed workflow run.
