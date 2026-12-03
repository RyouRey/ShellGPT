# ShellGPT Termux Bootstrap — Workflow #21–#40

Repository: `RyouRey/ShellGPT`  
Workflow: `.github/workflows/build-termux-bootstrap.yml`  
Target: `aarch64` / Android Bionic  
Audit date: 2026-12-04

> All runs #21–#40 ended in failure. A commit title containing “Fix” is not proof that a fix worked. Diagnose from the first causal error in the job log, not the final generic “Failed to build package apt”.

## Executive summary

The blocker moved through several package and workflow layers:

1. **#21–#23 — coreutils locale/langinfo:** forced or incomplete langinfo handling. #22 failed in `ls.c` and #23 in `sort.c` because `nl_langinfo` and `ABMON_1` were undeclared.
2. **#24–#25 — Android POSIX semaphore:** `_PATH_TMP` undeclared and duplicate definitions of `sem_open`, `sem_close`, `sem_unlink`.
3. **#26 — source URL preflight:** failed because Savannah URLs remained. This is not evidence of a semaphore compile fix.
4. **#27–#30 — Python grp and patcher reliability:** #27 hit missing Bionic group database APIs; #28 and #30 failed due Python script syntax/quoting; #29 stopped at configure/preflight rather than proving the grp patch.
5. **#31–#32 — locale and Perl:** #31 failed in `less` on `nl_langinfo(CODESET)`; #32 failed in Perl `POSIX.xs` because `ctermid` was undeclared.
6. **#33–#39 — Perl patcher:** repeated nested-script syntax errors, then wrong path, read-only source permission, and unbalanced preprocessor directives.
7. **#40 — latest blocker:** build passed the Perl stage and failed in **procps**, `libmisc/walk_tree.c:228`, because `IFTODT` was undeclared.

## Per-run ledger

| Run | Commit title | First relevant failure / diagnosis |
|---:|---|---|
| #21 | Force Termux langinfo shim in coreutils build | coreutils make failed in `long-options.o` and `malloca.o`; forced langinfo attempt was not validated. Available excerpt does not establish the first compiler diagnostic; inspect full log before assigning a more specific root cause. |
| #22 | Remove broken forced langinfo include from coreutils build | `coreutils/src/ls.c:1351`: `nl_langinfo` and `ABMON_1` undeclared. |
| #23 | Fix coreutils ls langinfo include guard on Android | `coreutils/src/sort.c:1429`: same undeclared langinfo symbols; fixing only ls did not cover sort. |
| #24 | Fix coreutils langinfo declarations in ls and sort | `libandroid-posix-semaphore/semaphore.c`: `_PATH_TMP` undeclared; `sem_open`, `sem_close`, `sem_unlink` redefined. |
| #25 | Build ShellGPT Termux bootstrap | Repeated the semaphore errors from #24. |
| #26 | Fix Android POSIX semaphore bootstrap build | Workflow preflight failed: Savannah URLs remained. Not a semaphore compiler verification. |
| #27 | Fix semaphore compatibility patch matching | Python build failed in `Modules/grpmodule.c`: `setgrent`, `getgrent`, `endgrent` undeclared; `getgrent` also caused integer-to-pointer conversion. |
| #28 | Patch Python grp module for Android Bionic | Configure step failed with `SyntaxError: unterminated string literal` (line 20); grp patch was not validated by compilation. |
| #29 | Fix Python grp Android compatibility patch | Configure/preflight step failed; log excerpt indicates Savannah URL validation. No confirmed grp compiler result from this run. |
| #30 | Correct escaping in Python grp workflow patch | Python patch script failed with `SyntaxError: unterminated string literal` (line 6). |
| #31 | Fix Python grp patch newline syntax | Build reached `less`; `less/src/charset.c:440` failed on undeclared `nl_langinfo(CODESET)`. |
| #32 | Fix less langinfo compatibility for Android Bionic | Perl `POSIX.xs:3655` failed: `ctermid` undeclared, followed by integer-to-pointer conversion. |
| #33 | Fix Perl ctermid compatibility for Android Bionic | Patch script failed with `SyntaxError: unexpected character after line continuation character`. |
| #34 | Correct Perl ctermid patch matching | Same Python syntax error. Hook guards for libgmp/less/Perl were also brittle; do not mistake printed guard source for the runtime cause. |
| #35 | Fix Perl ctermid patch script quoting | Perl `POSIX.xs:3655` still compiled a call to undeclared `ctermid`; patching had not fixed Android source compatibility. |
| #36 | Remove nested Perl patch heredoc from bootstrap workflow | Same `ctermid` compile error persisted. |
| #37 | Invoke Perl compatibility patch during package build | Helper path not found: `/home/builder/termux-packages/ci/patch-termux-compat.py`. |
| #38 | Fix Perl compatibility helper path | Helper reached source but failed with `PermissionError` writing `.../perl/src/ext/POSIX/POSIX.xs`. |
| #39 | Handle read-only Perl source during compatibility patch | XS generator failed: `#else` with no matching `#if` in `POSIX.xs`, line 3663. |
| #40 | Fix Perl XS ctermid patch for xsubpp | Perl stage was passed far enough to reach procps; `procps/libmisc/walk_tree.c:228` failed because `IFTODT` was undeclared. This is the current starting blocker, not evidence that the entire bootstrap succeeded. |

## Root-cause patterns and anti-regression rules

### Locale/langinfo
- Audit all call sites in the exact package source version; do not patch only `ls.c` while `sort.c` and `less` still use locale APIs.
- Avoid blind global forced includes. Use correct Android/Bionic headers, feature guards, and package-specific fallbacks.
- `apparmor_parser not found`, missing optional `libacl`/`libcap`, and ignored `libreadline.a`/`libhistory.a` move errors are not automatically fatal. Find the first compiler/script error.

### POSIX semaphore
- Check which declarations and symbols Bionic already provides before adding compatibility code.
- Never introduce duplicate definitions of `sem_open`, `sem_close`, or `sem_unlink`.
- Keep Savannah URL validation failures distinct from semaphore compile failures.

### Python patch scripts
- Avoid nested Python heredocs/strings inside YAML → Bash → Python quoting layers.
- Put complex patch logic in a standalone `.py` file and run `python3 -m py_compile` before starting a costly build.
- Validate target path, exact match count, and source context. A script syntax failure is not a compiler-level compatibility result.
- Python `grp` on Bionic must not call unavailable `setgrent`, `getgrent`, or `endgrent` functions.

### Perl POSIX.xs / ctermid
- Confirm the helper path relative to the actual `termux-packages` checkout. #37 used a nonexistent `ci/patch-termux-compat.py` path; #38 shows the helper was reached under `scripts/ci/patch-termux-compat.py`.
- Do not assume extracted source is writable. Handle the exact target file permission or use the supported writable build-source copy; do not chmod the entire source tree recursively.
- Check balanced `#if/#ifdef/#ifndef`, `#elif`, `#else`, and `#endif` before running xsubpp.
- Verify the patched source is the same file that the build compiles. Do not add a fake declaration to silence `ctermid`.
- Since #40 reached procps, do not modify Perl again unless a newer run proves a Perl regression.

### Current next blocker: procps IFTODT
- Start from the exact procps source/version in the latest run.
- Inspect `libmisc/walk_tree.c` and the Android/Bionic headers/macros in context.
- Determine the intended file-type semantics before adding a fallback. Do not define a speculative `IFTODT`; preserve correct mapping for all relevant file types and test the result.

## Start point for the next conversation

If no newer run exists, begin with **#40 / procps / `IFTODT` undeclared at `libmisc/walk_tree.c:228`**. Do not re-audit #21–#39 unless new logs show a regression. Fix one blocker at a time and mark a fix verified only after a complete workflow run ends with `conclusion=success`.

## GitHub Actions runs

- #21 https://github.com/RyouRey/ShellGPT/actions/runs/46972423770
- #22 https://github.com/RyouRey/ShellGPT/actions/runs/47041635056
- #23 https://github.com/RyouRey/ShellGPT/actions/runs/47045151932
- #24 https://github.com/RyouRey/ShellGPT/actions/runs/47046300054
- #25 https://github.com/RyouRey/ShellGPT/actions/runs/47046414545
- #26 https://github.com/RyouRey/ShellGPT/actions/runs/47048847667
- #27 https://github.com/RyouRey/ShellGPT/actions/runs/47049164915
- #28 https://github.com/RyouRey/ShellGPT/actions/runs/47052174960
- #29 https://github.com/RyouRey/ShellGPT/actions/runs/47052212665
- #30 https://github.com/RyouRey/ShellGPT/actions/runs/47052236775
- #31 https://github.com/RyouRey/ShellGPT/actions/runs/47056052360
- #32 https://github.com/RyouRey/ShellGPT/actions/runs/47061871723
- #33 https://github.com/RyouRey/ShellGPT/actions/runs/47066628828
- #34 https://github.com/RyouRey/ShellGPT/actions/runs/47066671499
- #35 https://github.com/RyouRey/ShellGPT/actions/runs/47067111145
- #36 https://github.com/RyouRey/ShellGPT/actions/runs/47104405208
- #37 https://github.com/RyouRey/ShellGPT/actions/runs/47108591128
- #38 https://github.com/RyouRey/ShellGPT/actions/runs/47118419075
- #39 https://github.com/RyouRey/ShellGPT/actions/runs/47123909271
- #40 https://github.com/RyouRey/ShellGPT/actions/runs/47133680625

---
Update this ledger incrementally for new runs: record run number, first causal error, root cause, attempted change, and verification status. GitHub access here is for reading workflow history and recording this note, not rerunning workflows or changing build code.
