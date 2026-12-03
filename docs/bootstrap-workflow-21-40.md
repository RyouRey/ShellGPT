# ShellGPT Termux Bootstrap — Workflow #21–#40

Repository: RyouRey/ShellGPT  
Workflow: .github/workflows/build-termux-bootstrap.yml  
Target: aarch64 / Android Bionic  
Audit date: 2026-12-04

> All runs #21–#40 ended in failure. A commit title containing “Fix” is not proof that the issue was fixed. Always use the first causal error in the corresponding job log, not the final generic “Failed to build package apt”.

## Executive summary

The failures form several distinct clusters:
1. Coreutils/locale: attempts to force or repair langinfo handling did not cover all call sites. #22 failed in coreutils/src/ls.c because nl_langinfo and ABMON_1 were undeclared; #23 moved to coreutils/src/sort.c with the same undeclared symbols. #32 exposed the same nl_langinfo issue in less/src/charset.c.
2. Android POSIX semaphore: #24 and #25 failed in libandroid-posix-semaphore/semaphore.c because _PATH_TMP was undeclared and sem_open/sem_close/sem_unlink were redefined. #26 then failed a source URL validation check (“Savannah URLs remain”); that is not proof semaphore compilation was fixed.
3. Python grp / patch-script reliability: #28 had an unterminated Python string; #29 failed in Configure ShellGPT package (log included Savannah URL validation; inspect full log before assigning a grp compiler cause); #30–#31 still failed after escaping/newline revisions. Treat script parser errors separately from C compiler errors.
4. Perl POSIX.xs / ctermid: #33–#34 had invalid Python patch-script syntax and brittle exact hook matching; #35–#36 still compiled a call to undeclared ctermid; #37 invoked helper at a nonexistent path; #38 hit PermissionError on Perl POSIX.xs; #39 generated an unmatched #else; #40 moved past Perl and failed later in procps.
5. Latest blocker in this range: #40 failed at procps/libmisc/walk_tree.c:228 because IFTODT was undeclared.

## Per-run ledger

| Run | Commit title | Failure / diagnosis |
|---:|---|---|
| #21 | Force Termux langinfo shim in coreutils build | coreutils make failed in long-options/malloca objects; forced langinfo shim attempt not validated. Log also showed a libgmp hook guard mismatch. |
| #22 | Remove broken forced langinfo include from coreutils build | ls.c: nl_langinfo and ABMON_1 undeclared. |
| #23 | Fix coreutils ls langinfo include guard on Android | sort.c: nl_langinfo and ABMON_1 undeclared; fixing ls alone did not cover sort. |
| #24 | Fix coreutils langinfo declarations in ls and sort | semaphore.c: _PATH_TMP undeclared and sem_open/sem_close/sem_unlink redefined. |
| #25 | Build ShellGPT Termux bootstrap | Same semaphore errors as #24 on the same source SHA. |
| #26 | Fix Android POSIX semaphore bootstrap build | Source URL check failed: Savannah URLs remained. Do not count as a semaphore fix verification. |
| #27 | Fix semaphore compatibility patch matching | Python compilation stage failed; use full log to identify first compiler error before further action. |
| #28 | Patch Python grp module for Android Bionic | Configure step: SyntaxError, unterminated string literal. Patch script invalid before grp behavior could be validated. |
| #29 | Fix Python grp Android compatibility patch | Configure step still failed; log shows Savannah URL check. No confirmed grp compiler diagnosis from current summary. |
| #30 | Correct escaping in Python grp workflow patch | Build stage failed after configure; escaping change did not establish grp fix. Check first causal error in full log. |
| #31 | Fix Python grp patch newline syntax | Build stage still failed; newline revision did not yield successful workflow. |
| #32 | Fix less langinfo compatibility for Android Bionic | less/src/charset.c: nl_langinfo undeclared, followed by int-to-pointer conversion error. |
| #33 | Fix Perl ctermid compatibility for Android Bionic | Patch script SyntaxError: unexpected character after line continuation character. |
| #34 | Correct Perl ctermid patch matching | Same script SyntaxError; exact-hook guards for libgmp/less/Perl also failed to find expected hook exactly once. |
| #35 | Fix Perl ctermid patch script quoting | Perl POSIX.xs:3655 ctermid undeclared; int-to-pointer conversion. Script advanced, source compatibility not fixed. |
| #36 | Remove nested Perl patch heredoc from bootstrap workflow | Same ctermid compile error persisted. |
| #37 | Invoke Perl compatibility patch during package build | Helper path wrong: /home/builder/termux-packages/ci/patch-termux-compat.py not found. |
| #38 | Fix Perl compatibility helper path | Helper reached source but PermissionError writing /home/builder/.termux-build/perl/src/ext/POSIX/POSIX.xs. |
| #39 | Handle read-only Perl source during compatibility patch | Generated source had #else without matching #if at POSIX.xs line 3663. |
| #40 | Fix Perl XS ctermid patch for xsubpp | New blocker: procps/libmisc/walk_tree.c:228, IFTODT undeclared. Do not revisit Perl unless a later run shows regression. |

## Lessons / anti-regression rules

### Locale
- Search all actual package source call sites of nl_langinfo and locale constants; do not patch only ls.c when sort.c and less also use them.
- Avoid global forced includes as a blind workaround. Use Android/Bionic-appropriate headers and feature guards at the relevant call sites.
- Validate each affected package separately.

### Semaphore
- Inspect Bionic-provided declarations and feature guards before supplying a fallback implementation.
- Do not create duplicate definitions of sem_open, sem_close, or sem_unlink.
- Distinguish source URL validation failures from C compilation failures.

### Python patch helpers
- Avoid complex nested Python heredocs inside YAML.
- Keep patch logic in a standalone .py helper; run python -m py_compile before the build.
- Verify target path exists and match count is exactly one; print context when matching fails.
- Separate script syntax failures from C compilation failures.

### Perl ctermid
- Confirm helper path is relative to the actual termux-packages checkout and confirm the file being compiled is the patched file.
- Do not chmod source trees blindly. Use a writable working copy or the package's supported patch mechanism.
- Validate balanced #if/#ifdef/#ifndef, #elif, #else, #endif and run the XS generation step before full compilation.
- Ensure Android code path no longer calls ctermid; do not add a fake declaration to silence the compiler.
- Since #40 reached procps, do not modify Perl again without fresh evidence.

### procps — next investigation
- Start with the newest workflow run after #40. If IFTODT remains the first error, inspect procps/libmisc/walk_tree.c and the Android/Bionic headers/macros in context.
- Determine the exact expected value/semantics before considering a fallback using S_IS* or DT_*; do not add a speculative macro definition.

## Required workflow for future debugging

1. Check newest run, branch, commit SHA, job and first causal error.
2. Determine whether each patch ran, matched, wrote its target, and affected the file actually compiled.
3. Validate helpers (python -m py_compile), paths, exact match counts, and generated source syntax before full build.
4. Fix one blocker at a time and check for regressions in locale, semaphore, Python, and Perl.
5. Only mark a fix verified after a complete workflow run ends with conclusion=success.

## Start point for the next conversation

Begin at the newest run after #40. If no later run exists, investigate #40's procps IFTODT failure first. Do not re-audit #21–#39 unless a new log proves a regression.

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
Update this ledger incrementally for new runs. Record run number, first causal error, root cause, attempted change, and verification status; do not repeat the full historical audit each time.
