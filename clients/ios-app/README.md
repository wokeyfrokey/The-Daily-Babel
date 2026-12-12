Placeholder for the future Swift/SwiftUI client.

Milestone 0 intentionally contains no Xcode project. Milestone 6 activates:

- `shared` `iosArm64()` / `iosSimulatorArm64()` targets and an `.xcframework`
- `NativeSqliteDriver` reading `daily_babel.db`
- `AVSpeechSynthesizer` implementation of `SpeechEngine`
- SwiftUI shell consuming the shared `StateFlow` domain layer (via SKIE)

No code here may duplicate domain logic that belongs in `shared/`.
