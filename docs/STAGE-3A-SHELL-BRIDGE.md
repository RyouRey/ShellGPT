# Stage 3A — Historical diagnostic bridge

Stage 3A originally validated `/system/bin/sh` and KernelSU `su -c` as two separate one-shot diagnostics. Those diagnostic controls and the corresponding two-process design have been removed in Stage 3B.

The current architecture uses one persistent Termux `TerminalSession` PTY. The terminal starts as an app shell; `su` elevates interactively inside the same PTY.
