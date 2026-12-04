# ShellGPT Termux Bootstrap — Audit Workflow #51–#60

- Repository: `RyouRey/ShellGPT`
- Workflow: `.github/workflows/build-termux-bootstrap.yml`
- Target: ARM64 / `aarch64` / Android Bionic
- Audit date: 2026-12-04
- Purpose: compact handoff for the next debugging conversation. This is a record only; no workflow was rerun and no bootstrap source was changed.

> **Verified status:** GitHub Actions reports every run #51–#60 as `completed / failure`. In particular, #55 and #56 are NOT successful. Their logs contain compile errors. Prefer GitHub Actions run conclusions and logs over earlier conversational shorthand.

## Run ledger

| Run | Commit focus | First causal failure evidenced by job log | Diagnosis and next action |
|---:|---|---|---|
| #51 | Clarify Android dpkg fallback scope | `findutils/src/find/parser.c:2399`: `endpwent` undeclared; build exits in `parser.o` | The dpkg fallback scope change did not fix findutils. Treat this as a package-specific Bionic passwd API compatibility issue. Check whether the API is genuinely unavailable or merely not declared; do not add a fake prototype without a linkable implementation. |
| #52 | Disable unavailable `endpwent` detection in findutils | `packages/findutils/build.sh:27`: shell syntax error near unexpected token `{\\n'` | The hook/script syntax failed before a valid package build. Fix newline/brace construction and run `bash -n packages/findutils/build.sh` against the actual generated script before spending another full build. The log also contains download timeouts; those are separate and not the shell root cause. |
| #53 | Correct findutils hook newline handling | `procps/src/pmap.c:701`: `mblen` undeclared | The findutils hook edit did not address the new procps blocker. Patch procps specifically and verify the modified source file is the one compiled. |
| #54 | Add narrow procps `mblen` declaration compatibility patch | Repeated `curl: (28) Connection timed out`; failed downloading `https://fossies.org/linux/misc/bzip2-1.0.8.tar.xz` | Network/source-host failure. This run does not prove the procps patch wrong or right. Retry when connectivity/source availability is restored; do not alter source solely because of a timeout. |
| #55 | Wire procps `mblen` patch into package hook | Bash compile errors: `bashline.c` calls `setgrent`, `getgrent`, `endgrent` without declarations; `locale.c` has five undeclared `mblen` calls | The build has moved to Bash and exposes two distinct Bionic compatibility gaps. Handle group-database completion and multibyte locale separately; verify each patch's exact target and source after hook. |
| #56 | Correct procps hook newline handling | Same Bash errors: missing `setgrent/getgrent/endgrent` declarations and `mblen` in `locale.c` | Newline handling did not solve the actual Bash API errors. Do not repeat newline-only variants. Confirm which package hook is executing and which source tree is compiled. |
| #57 | Add Bash Android Bionic compatibility patches | Same Bash errors: missing group database APIs and undeclared `mblen` | The patch did not remove all unsupported calls/declarations from Bash. Inspect the post-patch `bashline.c` and `locale.c`; avoid blind global declarations. |
| #58 | Correct Bash helper newline insertion | Same errors in `bashline.c` and `locale.c` | The helper newline fix did not resolve API compatibility. Separate the group enumeration path from locale/multibyte handling and verify the resulting diff before rebuild. |
| #59 | Wire Bash Android compatibility patch into package hook | `packages/bash/build.sh:72`: `export: '/home/builder/.termux-build/bash/src': not a valid identifier` | Shell hook syntax/assignment error. A path is being parsed as an export identifier, likely due malformed assignment or whitespace/quoting. Inspect exact generated lines 65–75; run `bash -n` and test the assignment in isolation. Do not interpret this as a compiler-level Bash compatibility result. |
| #60 | Correct Bash compatibility hook newline handling | `command-not-found.cpp:25,177`: `__TERMUX_PREFIX__ not defined` | Newest blocker: command-not-found is compiled without the expected Termux prefix macro. Inspect its recipe/CMake compile definitions and upstream Termux build flags. Preserve the custom prefix `/data/data/com.suirei.shellgpt/files/usr`; define the macro through the supported build configuration, not an arbitrary hard-coded global header. |

## Cross-run findings and anti-regression rules

1. **Validate generated shell scripts before builds.** For every hook edit, inspect the final generated script and run `bash -n`. This is mandatory after newline, brace, heredoc, quoting, or export changes.
2. **Patch the package that owns the failing source.** #51–#53 show findutils and procps failures; #55–#58 show Bash failures; #60 is command-not-found. A hook change in one package does not fix another.
3. **Do not silence missing APIs with speculative prototypes.** Confirm Bionic availability, headers, feature-test macros, and link symbols. A declaration-only workaround can turn a compile error into a link/runtime failure.
4. **Separate source failures from network failures.** #54 is a download timeout. It is not evidence of a broken compatibility patch.
5. **Verify patch application, not patch intent.** Check exact source paths, expected match counts, post-patch diff, and compile command. A commit title or successful patch-script exit is not proof the compiled file changed.
6. **Do not treat warning noise as the root cause.** The ignored `mv` messages for static readline archives and optional package warnings are not the fatal error when the log proceeds beyond them.
7. **Keep the custom prefix intact.** Build flags and generated configuration must consistently use `/data/data/com.suirei.shellgpt/files/usr`.
8. **Do not claim a package or bootstrap is fixed until the next Actions log proves it.** Every run in this range ended with workflow conclusion `failure`.

## Next conversation starting point

Start with **#60**, not by re-auditing #51–#59:

1. Inspect `command-not-found`'s package recipe, CMake configuration, and compile definitions for `__TERMUX_PREFIX__`.
2. Compare with the matching Termux upstream recipe/version to determine the intended macro source.
3. Ensure the macro resolves to the custom prefix `/data/data/com.suirei.shellgpt/files/usr`.
4. Before rebuilding, inspect the diff and validate every modified shell hook with `bash -n`.
5. Do not change packages that passed their own build steps in #60 unless a newer log demonstrates regression.
6. After #60 is fixed, use only the first causal error from the next failed run as the next blocker.

## GitHub Actions references

- #51 https://github.com/RyouRey/ShellGPT/actions/runs/47175019301
- #52 https://github.com/RyouRey/ShellGPT/actions/runs/47185325857
- #53 https://github.com/RyouRey/ShellGPT/actions/runs/47185348342
- #54 https://github.com/RyouRey/ShellGPT/actions/runs/47196051594
- #55 https://github.com/RyouRey/ShellGPT/actions/runs/47196066364
- #56 https://github.com/RyouRey/ShellGPT/actions/runs/47196101776
- #57 https://github.com/RyouRey/ShellGPT/actions/runs/47205487190
- #58 https://github.com/RyouRey/ShellGPT/actions/runs/47205506172
- #59 https://github.com/RyouRey/ShellGPT/actions/runs/47205523458
- #60 https://github.com/RyouRey/ShellGPT/actions/runs/47205551819
