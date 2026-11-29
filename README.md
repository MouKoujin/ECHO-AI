# ECHO AI — Android starter project

ECHO AI is an ad-free, hybrid AI companion/roleplay Android starter app built with Kotlin and Jetpack Compose.

## Included
- Chat UI with locally persisted conversation history
- Character name and persona editor
- OpenAI-compatible online chat-completions endpoint configuration
- Model-name switching (use any compatible model exposed by your provider)
- On-device offline inference through MediaPipe Tasks GenAI
- Import a compatible `.task` model from device storage
- User-editable background and accent colors
- No advertising SDKs, ad placements, or mandatory subscription code

## Open in Android Studio
1. Install Android Studio with Android SDK 35.
2. Open this folder (`EchoAI`) in Android Studio.
3. Let Gradle sync.
4. Build and run on an Android device (Android 8.0/API 26 or newer).

## Online mode
Open Settings and configure:
- API base URL, e.g. `https://api.openai.com/v1`
- Your API key
- A model name available to your provider

The app sends requests to `{base-url}/chat/completions`. This supports providers that implement the OpenAI-compatible Chat Completions API. Do not share your API key. For a public release, move provider credentials behind your own secure backend rather than embedding a shared key in the APK.

## Offline mode
1. Obtain a compatible MediaPipe LLM Inference `.task` model.
2. In ECHO AI Settings, tap **Import offline model** and select the file.
3. Switch the mode chip to **OFFLINE**.

On-device inference is demanding. Performance and compatibility depend on the model, RAM, chipset, and available storage. A smaller quantized model is usually a better starting point on phones. The app does not bundle a model because model files can be hundreds of megabytes or larger and have separate licenses.

### SDK note
This starter currently uses `com.google.mediapipe:tasks-genai:0.10.27` because it has a documented Android API for `.task` model inference. Google's current guidance marks this API as maintenance-only and recommends migration to LiteRT-LM for new long-term production work. Review the current Google AI Edge documentation before shipping a production app.

## Design
Change the background and accent hex values in Settings. This is a starter theme editor, not yet a full drag-and-drop layout editor or arbitrary component/theme marketplace. Those can be added as a next development milestone.

## Privacy and safety
- Chat history and settings are stored locally in app preferences.
- Online prompts are sent to the selected provider.
- Offline prompts are processed on-device after the model is imported.
- The app includes no ad SDKs.
- The app does not promise to bypass model-provider policies. Online providers and downloaded model licenses/terms may impose their own requirements.
- API keys are stored in app-private preferences in this prototype. For production, use Android Keystore-backed encryption and preferably a private proxy service.
