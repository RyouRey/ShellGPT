# SIWCGPTModule — Pure SIWC / ChatGPT Android library

This package contains only generic SIWC authentication, token-storage, and ChatGPT API client components. It contains no application UI, branding, navigation, device-management, terminal, root-management, module-management, or application-specific chat-history code.

## Contents

- `SiwcAuthRepository.kt` — SIWC OAuth authorization-code + PKCE flow, loopback callback, token exchange, ID-token signature/claim validation, and refresh.
- `SiwcChatRepository.kt` — model discovery and streaming Responses API client (`store: false`).
- `SiwcTokenStore.kt` — small storage interface required by the repositories.
- `EncryptedSiwcTokenStore.kt` — generic Android encrypted token storage implementation.
- `build.gradle.kts` — Android library module dependency declarations.
- `src/main/AndroidManifest.xml` — Internet permission.

Package: `com.example.siwcgpt`. Rename the package if desired, updating the namespace and imports consistently.

## Add the module

1. Copy `siwcgpt-core` into your Android project.
2. Add `include(":siwcgpt-core")` to `settings.gradle.kts`.
3. Add `implementation(project(":siwcgpt-core"))` to the consuming app module.
4. Ensure the root project has Android Gradle Plugin and Kotlin Android plugin versions configured.
5. If your app already provides encrypted storage, implement `SiwcTokenStore` instead of using `EncryptedSiwcTokenStore`.

## Basic usage

```kotlin
val tokenStore = EncryptedSiwcTokenStore(applicationContext)
val auth = SiwcAuthRepository(tokenStore, appName = "Your App Name")
val chat = SiwcChatRepository(tokenStore) {
    auth.refreshSession()
}

// From an Activity / lifecycle coroutine:
// val login = auth.signIn(activity)
// if (login.planUsageAllowed) {
//     val availableModels = chat.listModels()
//     val answer = chat.send(
//         model = availableModels.first().slug,
//         history = listOf("user" to "Hello"),
//         onDelta = { partialText -> /* update your UI */ }
//     )
// }
```

## Important implementation notes

- This is a reusable Android library, not a complete app. It intentionally does not include any UI or app-specific chat storage.
- Set `appName` to your own app's name. OAuth dynamic registration sends it as `agent_name_hint`.
- SIWC callback is `http://127.0.0.1:1455/auth/callback`. Ensure this port is available during sign-in.
- The auth repository requests `openid profile email offline_access resource.invoke chatgpt.tokens.use.direct` and reports whether the required usage scope was actually granted.
- `listModels()` and `send()` refuse to proceed unless `chatgpt.tokens.use.direct` is present.
- The chat client sends `store: false`. It streams `response.output_text.delta` events.
- Refresh is supplied as a callback to `SiwcChatRepository`; the consuming app wires it to `auth.refreshSession()`.
- Never log or share access tokens, refresh tokens, ID tokens, or Authorization headers.
- SIWC eligibility and usage are governed by OpenAI's current documentation, account eligibility, granted scopes, and applicable terms. A successful identity login alone does not guarantee plan-usage permission.

## Provenance and limits

This is a standalone, genericized SIWC/ChatGPT library. Only the reusable authentication, token storage, and API-client responsibilities are included. The implementation has not been built or tested as an independent library after extraction; integrate and test it in your own project before production use.
