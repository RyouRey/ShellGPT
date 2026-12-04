# Bootstrap workflow failures #61–#62

- Repository: `RyouRey/ShellGPT`
- Branch: `fix/bootstrap-ci-hardening`
- Workflow: `.github/workflows/build-termux-bootstrap.yml`
- Recorded: 2026-12-04
- Scope: failure metadata and source-level follow-up recommendations. Workflow logs were intentionally not inspected.

## Confirmed failures

| Run | Commit | Commit message | Result | Run URL |
|---|---|---|---|---|
| #61 | `ae951e406e07657b4d41f8f729a06dae630a98fd` | Fix command-not-found prefix macro for Android bootstrap | `completed / failure` | https://github.com/RyouRey/ShellGPT/actions/runs/47285203808 |
| #62 | `9252dcf231153a1fb8fa814f5e68ba2ed8412832` | Validate Bash and command-not-found hooks independently | `completed / failure` | https://github.com/RyouRey/ShellGPT/actions/runs/47285232788 |

Both runs belong to the ARM64 Termux bootstrap workflow on the same branch. Run #62 followed #61 by adding separate shell syntax checks for the Bash and command-not-found package hooks.

## What is known and what is not

Confirmed from GitHub run metadata:
- #61 failed after the commit that introduced a dynamic `__TERMUX_PREFIX__` definition in `packages/command-not-found/build.sh`.
- #62 also failed after the follow-up commit that separated the `bash -n` checks into independent commands.
- Neither run produced a successful bootstrap result.

Not established in this record:
- The exact failing step, command, compiler diagnostic, or root cause for either run.
- Whether #62 failed in the new preflight checks or later in the package/bootstrap build.

The exact cause must not be guessed from the run title or commit message. The failure logs were not inspected, in accordance with the requested scope.

## Source-level findings to carry forward

The current workflow injects `__TERMUX_PREFIX__` by editing the upstream `packages/command-not-found/build.sh` during the workflow. The C++ source `command-not-found.cpp` requires this macro to be defined and uses it as a string prefix.

The current injection builds a compiler flag through nested Python, shell, and C++ quoting. This is a fragile boundary: a value can pass a simple text-presence check while still becoming an incorrectly quoted compiler argument. The existing `grep -Fq '__TERMUX_PREFIX__'` check only proves that the token appears; it does not prove that the compiler receives a valid C++ string-literal macro.

## Recommended next fixes

1. **Prove macro expansion independently before the full bootstrap.** In the same package build environment, compile a tiny C++ translation unit that includes the macro and verifies that it expands to the expected prefix string. Fail immediately if quoting or escaping is wrong.
2. **Avoid relying on token-presence checks.** Replace the grep-only assertion with a compile/preprocess assertion using the actual `CXX` and the exact flags that the package build will consume.
3. **Prefer the package build system's supported flag mechanism.** Check how this pinned Termux revision propagates package-specific `CXXFLAGS` into CMake. If package hooks are reset or flags are overwritten later, put the definition in the supported configure/build hook rather than exporting it too early.
4. **Build the affected package in isolation first.** Validate `command-not-found` for aarch64 with the same pinned Termux revision and environment before spending time on the complete bootstrap.
5. **Keep validation stages separate.** Run shell syntax checks, Python helper checks, macro compile checks, and package compilation as distinct named steps so each failure is localized.
6. **Do not alter unrelated compatibility patches until the first failing stage is identified.** Preserve the known-good changes and make one narrowly scoped correction per attempt.

## Resume checklist

- [ ] Inspect the failing job/step for #61 and #62 to identify the actual first failure.
- [ ] Compare the exact command-not-found `CXXFLAGS` value at configure and compile time.
- [ ] Add a compile-time test for `__TERMUX_PREFIX__` quoting.
- [ ] Build `command-not-found` alone for aarch64.
- [ ] Re-run the full ARM64 bootstrap only after the isolated package build passes.
- [ ] Confirm that the ZIP and SHA256 artifacts are produced and uploaded.

## Handoff note

Start the next session from this file and branch `fix/bootstrap-ci-hardening`. Treat the exact causes of #61 and #62 as **unconfirmed** until their failing step output is examined. Do not describe either run as a confirmed macro-quoting failure without that evidence.
