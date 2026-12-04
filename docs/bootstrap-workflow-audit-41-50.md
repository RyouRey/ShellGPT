# Audit Workflow #41–#50 — ShellGPT Termux Bootstrap

- Repository: RyouRey/ShellGPT
- Workflow: Build ShellGPT Termux bootstrap
- Branch: fix/bootstrap-ci-hardening
- Audited: 2026-12-04
- All runs #41–#50 ended in failure. This record distinguishes the first actionable error from the outer summary “Failed to build package 'apt'”: apt is the top-level target; the actual failing dependency varied.

## Run-by-run record

| Run | Commit | Actual failing component | First actionable failure | Diagnosis / corrective direction |
|---:|---|---|---|---|
| #41 | a7febdc76f17c0874e26f36a806a0eb92b2a96ba | attr | `libmisc/walk_tree.c:228`: undeclared `IFTODT` | Android/Bionic does not expose the expected macro. Add a narrowly scoped Android-compatible mode-to-dirent conversion using available `DT_*` constants; ensure it is visible before use. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47149676451) |
| #42 | f065888eafce613d14606cda202813d24887b2a0 | attr/build.sh | line 15: shell syntax error near unexpected token `('` | The hook edit generated invalid shell syntax before C compilation. Keep C patch payload out of raw shell syntax; use a correctly quoted patch/heredoc and run `bash -n` before CI. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47149684454) |
| #43 | e0204587e7e6d28107c518d675f89736e6c8d5c7 | libacl | `libmisc/walk_tree.c:228`: undeclared `IFTODT` | The attr-focused correction did not cover libacl's independent source/build path. Patch both packages and verify the actual extracted source used by each. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47149778711) |
| #44 | 64917a30d7abb1ac18ab7d35a2160cd8ffb484a1 | libacl | Same undeclared `IFTODT` | Repeated failure means the effective compiled source still lacked the fix. Compare #43/#44; assert patch context matched and inspect build-tree source after patching. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47157969645) |
| #45 | ef0e24023109b143f0bb1b97c342f952f504a9a6 | tar | `gnu/nstrftime.c:1189`: undeclared `mktime_z` | The gnulib timezone path expects an API unavailable/not declared for this Android target. Provide a target-aware implementation/fallback; preserve timezone semantics and avoid unsafe global-TZ substitutions. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47157992304) |
| #46 | 333e7e72c6c8c197bfb4a073bc07e6e90cc93d93 | tar | Same undeclared `mktime_z` | The attempted fix did not affect the source/configuration actually compiled or lacked a real implementation. Verify declaration, implementation/link availability, and effective build-tree source before rerunning. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47165511161) |
| #47 | 4506be89774e5dcc11f9ae47fff508485212505f | dpkg | `src/main/archives.c:72,1143`: undeclared `sync_file_range` | Android/Bionic target lacks the expected declaration/API. Add a narrowly guarded Android fallback for both call sites and associated flags; preserve behavior on other Linux targets. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47165532292) |
| #48 | 807a106c5c53b3efaffc90ead251a644d779c8fb | dpkg | Same two undeclared `sync_file_range` calls | Prior attempt did not cover the compiled source or all call sites. Inspect patched build-tree `archives.c`, ensure Android branch selected, and compile-check it. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47174940770) |
| #49 | 1a467dbdd68b7d2726983625d0fa0d5fa44973c8 | dpkg/build.sh | line 91: unexpected EOF from `{` opened at line 74 | Malformed hook block (brace/quote/heredoc/line-ending issue), not a C API error. Inspect lines 74–91 and run shell syntax validation before expensive CI. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47174983983) |
| #50 | f2569f67b791e812e6a3ec4bf7702e4fe77c560c | findutils | `find/parser.c:2399`: undeclared `endpwent` | The run passed earlier blockers far enough to reach findutils. Add a platform-guarded compatibility path or safely omit the unsupported cleanup call on Android; inspect related passwd APIs too. [Log](https://github.com/RyouRey/ShellGPT/actions/runs/47175005779) |

## Cross-run lessons

1. Do not treat the final “apt failed” line as the root cause. Identify the first compiler or shell error and the actual dependency.
2. A fix in attr does not automatically fix libacl; patch and validate every independent source path.
3. A patch file in Git does not prove it reached the extracted source compiled by CI. Inspect the effective build-tree file.
4. Make patch application deterministic: require expected context, fail on zero/multiple matches, and assert the resulting source contains the intended change.
5. Validate every edited package hook with the shell parser (`bash -n`, or the actual interpreter) before running the full workflow. Inspect braces, quotes, heredoc delimiters, and line endings.
6. Use Android/Bionic feature detection. Do not assume Linux/glibc-oriented APIs (`IFTODT`, `mktime_z`, `sync_file_range`, `endpwent`) are available on Android.
7. A later package failure means only that the run progressed past earlier steps; it is not a successful bootstrap and does not alone prove earlier patches regression-free.
8. These ten failures are compiler/API or shell-hook failures, not download/network failures.

## Handoff checklist

- Start from the latest run's first actionable error, not the final apt summary.
- Check historical blockers: attr/libacl `IFTODT` (#41–44); tar `mktime_z` (#45–46); dpkg `sync_file_range` (#47–48); malformed dpkg hook (#49); findutils `endpwent` (#50).
- Verify current commits already contain valid fixes before touching these areas again.
- Inspect both the repository hook and the exact extracted source after patching.
- Make the smallest targeted change; validate shell syntax and patch application before triggering CI.
- Avoid unrelated edits to previously fixed packages/hooks.

**Historical record only:** this audit does not claim that all listed issues were ultimately fixed or that a complete bootstrap artifact was produced.
