# Stage 4 — Markdown rendering and live terminal display

## Chat rendering
- Assistant and user transcript bubbles now use a lightweight Compose AnnotatedString Markdown renderer.
- Supported: bold (`**...**`), italic (`*...*`), inline code (`` `...` ``), fenced code blocks, headings (`#` through `###`), unordered lists, and numbered lists.
- No third-party Markdown dependency was added.
- Unsupported Markdown remains readable as plain text.

## Live terminal display
- The Termux TerminalView remains attached to the same TerminalSession.
- TerminalSessionClient.onTextChanged calls refresh(), which invokes TerminalView.onScreenUpdated(); this is the live screen update path.
- This stage preserves that behavior and does not create a second PTY or a second terminal process.

## Not changed
- SIWC authentication, encrypted token storage, refresh-token handling.
- Responses API / Function Calling protocol.
- JNI, libtermux.so, terminal session ownership, shell startup.

## Validation
The source archive was inspected and modified. It has not been built or run in Code On The Go. Please build and test formatting plus a harmless command with multiple output lines.
