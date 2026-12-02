# Stage 2 — SIWC integration report

The uploaded `SIWCGPTModule.zip` was inspected and added as the `:siwcgpt-core` Android library module.

Source components:
- `SiwcAuthRepository`
- `SiwcChatRepository`
- `SiwcTokenStore`
- `EncryptedSiwcTokenStore`

Application wiring:
- `ShellGptViewModel` owns the repositories and UI state.
- `ShellGptScreen` exposes Connect, model selection, refresh, local sign-out and chat input.
- User transcript items remain right-aligned; assistant transcript items remain left-aligned.
- Responses API text deltas are appended to the assistant transcript.
- AI command/tool execution is deliberately not implemented in this stage.

## Review notes
The uploaded module's README itself says it was not independently built/tested after extraction. It uses the documented model catalog shape (`models[]`, `visibility == list`) and Responses API endpoint, `store:false`, `stream:true`. The current official docs require a persistent host ID, a new dynamic client ID only for first registration, reuse of the issued client ID for returning authorization, and checking the granted `chatgpt.tokens.use.direct` scope. The existing module's sign-in path requires the callback to return a client ID and always starts with `dynamic_agent_client`; returning-account support therefore needs a follow-up correction.

The streaming client also does not retry a 401 in its streaming `send()` path, despite accepting a refresh callback. This should be fixed before production use. Multi-account separation, subject binding, token expiry metadata, refresh serialization, and remote revocation are also not complete.

## Safety
No shell command execution is enabled. Do not infer that a natural-language response is executable. Future terminal tools must use structured tool calls, approval policy, and separate TERMUX / ROOT sessions.
