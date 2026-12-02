# AI-controlled Terminal

## Function-tool execution

- The model is given a real Responses API function tool named `run_shell`.
- The tool schema requires a single `command` string and uses strict JSON schema.
- ShellGPT executes each `run_shell` call in the same persistent Termux `TerminalSession` / PTY.
- Each result is returned to the model as a `function_call_output` item using the matching `call_id`.
- The model can then analyze the result or request another command.
- The loop is limited to five model/tool rounds per user message.
- The TerminalView is display-only and is not focusable; the chat input is the only user text input.
- The PTY is started on the first tool call even if the Terminal tab has not yet been opened.

## Safety prompt

The developer instruction tells the model not to run destructive commands, alter security settings, install/uninstall apps, modify system partitions, inspect private user data, or request root unless the user explicitly asks for that action. Interactive commands and `exit` are prohibited by default.

This is model guidance, not a hard security sandbox. ShellGPT runs commands with the app process' Android permissions. Treat model-issued commands as code execution.

## Validation

This update replaces the earlier `<shell>...</shell>` text-tag convention with actual Responses API function calling. It has not been compiled or runtime-tested in Code On The Go. Test with harmless requests such as checking `pwd`, `id`, and `getprop ro.build.version.release`. If the selected model/provider rejects function tools, the API will return a visible request error rather than silently claiming it executed commands.
