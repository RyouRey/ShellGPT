# ShellGPT architecture

- Compose owns the ChatGPT transcript and the Chat/Terminal screen switch.
- SIWC authentication and Responses API remain in `:siwcgpt-core`.
- One `TermuxTerminalController` owns one upstream `TerminalSession` / PTY.
- The process starts as Android `/system/bin/sh`; KernelSU `su` is invoked interactively in the same PTY.
- No separate User Shell or Root Shell process is created by the app.
- AI tool execution remains disabled until a later phase adds structured tool calls, approval gates, and command auditing.
- Termux bootstrap / `$PREFIX` userland is not included in Stage 3B.
