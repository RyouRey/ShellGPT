# HTTP 400: Stream must be set to true

## Confirmed cause

The server response was:

`{"detail":"Stream must be set to true"}`

The Function Calling request was sent to the SIWC Responses gateway without the required `stream: true` parameter.

## Fix

The `sendWithShellTool()` request now includes:

`"stream": true`

The legacy `send()` path already used streaming. This patch aligns the Function Calling request with the gateway requirement. It does not change account authentication, stored tokens, the terminal PTY, JNI, or TerminalView.

Also corrected fallback message newline escaping so the UI displays line breaks rather than literal `\n`.

## Validation

Not yet built or runtime-tested in Code On The Go. After building, test a simple chat and then a harmless shell request such as checking `pwd` and `id`. If another API error occurs, capture the exact server detail.
