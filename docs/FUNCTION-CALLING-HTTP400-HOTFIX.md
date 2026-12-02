# Function Calling HTTP 400 compatibility hotfix

The SIWC model list and ordinary chat path were previously working, but the first Function Calling update sent a `tools` array on every message. The selected model route rejected that request with HTTP 400, so even ordinary greetings failed.

Changes:
- On Function Calling HTTP 400, retry the same turn through the existing ordinary streaming chat method (without tools).
- The fallback explicitly tells the model not to claim that it executed shell commands.
- The user receives a clear notice that ordinary chat is available but terminal execution is unavailable on this model route until tool support is resolved.
- Include up to 1200 characters of the server response body in API errors to reveal the actual rejection reason in the next diagnostic.

This is a compatibility hotfix, not a claim that Function Calling now works. It prevents a tool-capability mismatch from breaking all chat. For device commands, test after the hotfix and share the full `[Info]` / server error detail.
