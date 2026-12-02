# HTTP 400 diagnostic detail hotfix

The previous compatibility fallback hid the actual HTTP 400 response body and printed a generic claim that the model route rejected Function Calling. This patch:
- Displays the exception's actual server detail (including the JSON error body already extracted by `apiError`) in the chat.
- Fixes Kotlin newline escaping so the fallback displays real line breaks instead of literal `\\n`.
- Changes no authentication, token storage, terminal, JNI, or PTY code.

Use the exact `[Detail HTTP 400]` text to identify whether the failure is an unsupported tool type, invalid schema, model restriction, endpoint/gateway mismatch, or another request validation error. Redact tokens before sharing logs; the error body should not contain the access token.
