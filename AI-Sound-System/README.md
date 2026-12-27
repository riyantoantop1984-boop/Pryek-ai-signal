# AI Sound System (Android)

Prototype equalizer Android with Balanced, Bass, Vocal, and Film presets.

## Build APK
The GitHub Actions workflow **Build AI Sound System APK** builds a debug APK.
Open Actions, select the workflow, run it, then download the `AI-Sound-System-debug-apk` artifact.

## Compatibility and limitations
- minSdk 23; targetSdk 28.
- Uses Android `Equalizer` and `BassBoost` with audio session ID 0 to request global output effects.
- Android vendors/ROMs may reject or ignore global effects. This cannot be guaranteed to change YouTube or every app's audio.
- This is a rule-based equalizer prototype, not a trained machine-learning model.
- Test at moderate volume. Excessive bass can distort or damage small speakers.
