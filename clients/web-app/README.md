Placeholder for the future Web client.

Milestone 0 intentionally contains no web project. Milestone 6 activates:

- `shared` `js { browser() }` / Wasm target
- SQLDelight web-worker driver reading `daily_babel.db`
- Web Speech API implementation of `SpeechEngine`
- React/TypeScript (or Compose Web) shell consuming the shared domain layer

No code here may duplicate domain logic that belongs in `shared/`.
