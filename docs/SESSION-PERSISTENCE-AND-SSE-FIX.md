# Session persistence and SSE parser fix

## Diagnosed issues

1. The screenshot's `Value event of type java.lang.String cannot be converted to JSONObject` occurs because the Function Calling request uses `stream=true` but its response body was parsed as one JSON object. A streamed Responses API body is Server-Sent Events (`data: {...}`), not a single JSON document.
2. The chat request path did not actually retry a 401 with the stored refresh token. The repository had a refresh callback, but the ordinary send path left a placeholder and did not use it.
3. Multiple simultaneous 401 responses could attempt refresh-token rotation at once.

## Changes

- Parse streamed function-tool response lines and extract the `response` object from `response.completed`.
- Parse ordinary text stream from SSE in a consistent helper.
- On HTTP 401, refresh the SIWC access token and retry the request once.
- Serialize refresh operations with a coroutine Mutex to avoid concurrent refresh-token rotation.
- Keep access token, refresh token, ID token, scopes and account identity in EncryptedSharedPreferences; do not clear the session on ordinary network/API errors.
- Startup now reports that it is restoring the saved session while model loading validates or refreshes it.

## Important

This reduces repeated login prompts caused by expired access tokens or app process recreation. It cannot preserve a session if Android app data is cleared, the refresh token is revoked/expired, the user signs out, or the OS invalidates the encrypted-preferences master key. No login is required merely because the app is removed from recents.

This project update is not yet compiled or runtime-tested in Code On The Go.
