# Bootstrap workflow failures #63–#64

- Repository: `RyouRey/ShellGPT`
- Branch: `fix/bootstrap-ci-hardening`
- Workflow: `.github/workflows/build-termux-bootstrap.yml`
- Recorded: 2026-12-04
- Scope: full failing job logs for runs #63 and #64 were inspected.

## Confirmed run results

| Run | Commit | Result | Failed package / stage | Run URL |
|---|---|---|---|---|
| #63 | `03d4f291a74a5f4d88174c620e0c15f9cef69ea2` | `completed / failure` | `lsof` dependency build: libtirpc patch helper argument validation | https://github.com/RyouRey/ShellGPT/actions/runs/47303007701 |
| #64 | `e6b744d3dace147f109b4e8dac1b0c03103129f1` | `completed / failure` | `lsof` dependency build: libtirpc source-function locator | https://github.com/RyouRey/ShellGPT/actions/runs/47303032042 |

Job IDs:
- #63: `144938961271`
- #64: `144939044895`

Both runs checked out Termux packages at pinned revision `463d49939b992e4ea5acd12e636c4053fb8b3377`.

## Workflow progression

The following steps passed in both runs:
- Checkout ShellGPT and Termux packages
- Savannah URL redirection
- ShellGPT package configuration
- Android POSIX semaphore compatibility
- Docker/AppArmor/FUSE CI configuration
- Docker output permissions
- GMP langinfo diagnostics
- coreutils, findutils and less Android compatibility
- Prepare Android Bionic compatibility patches

The ARM64 bootstrap build started. The package sequence reached `lsof`; its dependency `libtirpc` triggered the custom patch helper and failed. Artifact collection and upload were skipped because the build step failed.

The logs show earlier packages including `apt` and `command-not-found` completing successfully. The command-not-found prefix macro was therefore not the blocker in these runs.

## Failure #63 — helper called without the required source directory

Relevant final log output:

```text
Applying patch: no-getdomainname.patch
Applying patch: poll-definitions.patch
Applying patch: types.patch
Usage: patch-libtirpc.py TERMUX_PKG_SRCDIR
[*] Building 'lsof' exited with exit code 1
Failed to build package 'lsof' for arch 'aarch64'
```

The helper's CLI requires exactly one positional argument: the extracted libtirpc source directory. The run reached the helper, but its argument-count guard rejected the invocation.

### Source-level cause

The workflow revision used this insertion:

```python
autoreconf_marker, libtirpc_call + "\\n" + autoreconf_marker, 1
```

That expression creates a literal backslash-n sequence in the generated package script rather than an actual line break. The package hook therefore did not get a clean command boundary. The subsequent commit changed it to a real newline:

```python
autoreconf_marker, libtirpc_call + "\\n" + autoreconf_marker, 1
```

This explains why #63 reported the helper usage string. The corrected newline was included in the #64 revision.

## Failure #64 — helper cannot locate the expected function

Relevant final log output:

```text
Applying patch: no-getdomainname.patch
Applying patch: poll-definitions.patch
Applying patch: types.patch
Could not locate the expected libtirpc _getgroups() definition:
/home/builder/.termux-build/libtirpc/src/src/netnamer.c
Failed to build package 'lsof' for arch 'aarch64'
```

The usage error from #63 is gone: the helper now receives an argument and opens the expected `src/netnamer.c` path. It fails at the next stage, while locating `_getgroups()`.

The helper currently assumes this source declaration shape:

```python
r"(?ms)^static int\\s+_getgroups\\s*\\(uname,\\s*groups\\)\\s*.*?\\n\\{"
```

This is an overly specific source-layout assumption. It hard-codes a K&R-style parameter list and whitespace/line structure. The actual source archive used by the workflow is libtirpc 1.3.8, downloaded from the configured SourceForge URL. The run proves that the exact downloaded file does not match the helper's regex. The logs do not print the function declaration itself, so its exact formatting must be inspected from that extracted source rather than guessed.

## Recommended fixes

1. **Inspect the exact 1.3.8 source before changing the matcher.** In the failing build environment, print the declaration and body around `_getgroups` from `$TERMUX_PKG_SRCDIR/src/netnamer.c`. Do not derive the regex from a different libtirpc version or an unrelated BSD copy.
2. **Replace the brittle full-signature regex.** Locate the actual function definition by its identifier, then identify its opening brace and matching closing brace. Handle the source's real declaration style; do not assume K&R or ANSI form without checking.
3. **Keep the edit limited to `_getgroups()`.** Insert the Android early-return branch at the start of that function and put the unchanged upstream body under `#else`. Close the conditional before the function's closing brace. Do not globally remove group APIs or alter other libtirpc functions.
4. **Preserve non-Android behavior.** The original group enumeration implementation must remain intact under `#else`. On Android API 24, the fallback must avoid `setgrent()`, `getgrent()`, and `endgrent()`.
5. **Add an offline fixture test for the exact upstream source.** Store a small representative `netnamer.c` fixture (or extract the pinned archive in a dedicated preflight) and test: first application, second/idempotent application, unique target function, and verification that all unsupported calls are outside the Android branch.
6. **Validate before the full bootstrap.** Run helper syntax checks, apply the helper to the pinned libtirpc 1.3.8 source, inspect the resulting function, and compile the libtirpc package in isolation for aarch64/API 24 before rebuilding the complete bootstrap.
7. **Keep one failure per iteration.** Do not change unrelated package patches. The #63 newline issue is already corrected in #64; preserve that correction.

## Important implementation caution

The previous proposed fallback returns zero supplementary groups from `_getgroups()`. That behavior should remain confined to the Android branch only. The primary GID is assigned separately by `netname2user()` before `_getgroups()` is called; retain that assignment and verify the function's return contract against the exact 1.3.8 source.

## Resume checklist

- [ ] Inspect the exact downloaded libtirpc 1.3.8 `src/netnamer.c` function declaration and body.
- [ ] Update the helper's locator based on that source, not an assumed signature.
- [ ] Add fixture/idempotence tests for the patch.
- [ ] Verify the resulting preprocessor structure and unchanged non-Android branch.
- [ ] Build libtirpc alone for aarch64 with Android API 24.
- [ ] Re-run the full ARM64 bootstrap only after isolated libtirpc and lsof builds pass.
- [ ] Confirm bootstrap ZIP and SHA256 artifact upload.

## Handoff

Start the next repair session from this file and branch `fix/bootstrap-ci-hardening`. The immediate blocker is the libtirpc 1.3.8 `_getgroups()` source matcher. #63's malformed newline insertion was corrected in #64; do not reintroduce it. Neither run produced a bootstrap artifact.


---

# Bootstrap workflow failures #65–#69

- Repository: `RyouRey/ShellGPT`
- Branch: `fix/bootstrap-ci-hardening`
- Workflow: `.github/workflows/build-termux-bootstrap.yml`
- Recorded: 2026-12-04
- Scope: all five run summaries, job steps, and failed-step logs inspected.

## Confirmed run results

| Run | Commit | Result | Failed stage | Run URL |
|---|---|---|---|---|
| #65 | `d3927e3b3f2b82b5a426f08cf2b8f1ade9078d50` | `failure` | Regression test: Android branch validation | https://github.com/RyouRey/ShellGPT/actions/runs/47329771305 |
| #66 | `d01ee498bddabd7ef11c1f37cf8bf22c120abcc3` | `failure` | Regression test: branch marker parsing | https://github.com/RyouRey/ShellGPT/actions/runs/47329873198 |
| #67 | `35072d05d77eb3afdda7f971745b48c83173741d` | `failure` | Regression test: branch marker parsing | https://github.com/RyouRey/ShellGPT/actions/runs/47329882918 |
| #68 | `89bb87105e09c7cdd4ea0915057c1219a2b1f76c` | `failure` | Regression test: branch marker parsing | https://github.com/RyouRey/ShellGPT/actions/runs/47329959529 |
| #69 | `ebe4eee667ffa64396831c429676bca4f2be1af2` | `failure` | Regression test: branch marker parsing | https://github.com/RyouRey/ShellGPT/actions/runs/47329982700 |

Job IDs:
- #65: `145030136115`
- #66: `145030488020`
- #67: `145030523327`
- #68: `145030792203`
- #69: `145030877122`

## Common workflow progression

All five runs passed:
- Checkout ShellGPT and pinned Termux packages
- Savannah URL redirection
- ShellGPT package configuration
- Android POSIX semaphore compatibility
- Docker/AppArmor/FUSE CI configuration
- Docker output permissions
- GMP langinfo diagnostics
- coreutils, findutils and less Android compatibility

All five failed in step **Prepare Android Bionic compatibility patches**, at the newly inserted libtirpc regression test. Consequently:
- ARM64 bootstrap build was skipped.
- Artifact collection was skipped.
- Artifact upload was skipped.
- None of these runs tested libtirpc compilation or lsof linking.

## Failure #65 — validator included the upstream body in the Android region

The helper's `ANDROID_BEGIN` constant incorrectly included both the Android fallback and the `#else` directive. Validation then sliced from the end of that constant to `ANDROID_END`, which was actually the original upstream body, and treated it as Android code.

The resulting error was:

```text
Unsupported group-enumeration call leaked into Android branch.
```

This was a bug in our new validation code, not a newly observed Bionic incompatibility.

## Failures #66–#69 — test and helper disagreed about marker boundaries

The first attempted correction split the helper's marker definition and validation inconsistently:
- The test attempted to find `#else /* !__ANDROID__ */` inside a slice that began after that marker.
- In #67–#69, this raised `ValueError: not enough values to unpack`.
- In #66, the test failed earlier while looking for the Android fallback in the wrongly sliced region.

The repeated commits changed assertions or comments without correcting the underlying marker model. These four runs are one repeated test-design failure, not four independent package failures.

## Corrective change committed after #69

Commit `6af4982625dc34c4fa441eb6c06abf46318d0e56`:
- `ANDROID_BEGIN` now contains only the Android conditional and fallback.
- A separate `ANDROID_ELSE` constant represents `#else /* !__ANDROID__ */`.
- `ANDROID_END` represents the closing conditional.
- Validation extracts the Android region strictly between BEGIN and ELSE.
- Validation extracts the upstream region strictly between ELSE and END.
- Each marker must occur exactly once.
- The original upstream group-enumeration calls must remain in the upstream region only.

Commit `547ca4b583174f9ecd989e6b0ff3ec8e254e709c` updates the regression test to use the same three explicit markers and validate each branch independently.

## Current verification state at handoff

- Run #70 (`6af4982`) was triggered for the helper correction while the previous test revision was still present; do not use it as the final verdict for the paired helper+test correction.
- Run #71 (`547ca4b`) contains both the helper and regression-test corrections and is the relevant validation run.
- At the time of this note, #70 and #71 had not yet completed.
- Do not claim the fix is verified until #71 completes successfully and its job steps are inspected.
- Even if the regression test passes, a real pinned-source patch application and isolated ARM64/API 24 libtirpc build remain required before declaring libtirpc fixed.

## Resume checklist

- [ ] Check final status and step logs for #71.
- [ ] If #71 fails, inspect its first failing assertion/log line; do not make speculative edits.
- [ ] If #71 passes the regression test, inspect the actual source from pinned libtirpc 1.3.8 and test patch application against it.
- [ ] Compile libtirpc in isolation for aarch64 / Android API 24.
- [ ] Build lsof after its dependency passes.
- [ ] Only then run the full ARM64 bootstrap.
- [ ] Confirm ZIP and SHA256 artifact upload.

## Lessons to preserve

1. Keep marker definitions semantically atomic: BEGIN, ELSE, END must each denote one boundary.
2. Regression tests must parse the exact structure emitted by the helper, not reconstruct assumptions about a marker's contents.
3. A successful fixture test is not equivalent to validating the exact pinned upstream source.
4. Never interpret a preparation-stage regression-test failure as a compiler or package failure.
5. Do not modify unrelated compatibility hooks while fixing this libtirpc-only issue.


---

# Bootstrap workflow failures #70–#71

- Recorded: 2026-12-04
- Branch: `fix/bootstrap-ci-hardening`
- Workflow: `.github/workflows/build-termux-bootstrap.yml`

## Confirmed run results

| Run | Commit | Job ID | Result | Run URL |
|---|---|---|---|---|
| #70 | `6af4982625dc34c4fa441eb6c06abf46318d0e56` | `145033295309` | `failure` | https://github.com/RyouRey/ShellGPT/actions/runs/47330703874 |
| #71 | `547ca4b583174f9ecd989e6b0ff3ec8e254e709c` | `145033345578` | `failure` | https://github.com/RyouRey/ShellGPT/actions/runs/47330718470 |

Both runs passed the setup and compatibility-hook preparation before failing in `Prepare Android Bionic compatibility patches`. The ARM64 bootstrap build, artifact collection, and upload were skipped. These runs do not establish a libtirpc compiler or linker failure.

## Exact failure

Both runs fail in:

`test_modern_definition_and_idempotence`

Assertion:

```text
self.assertIn("return (0);", android)
AssertionError: 'return (0);' not found in ''
```

The patch helper itself reports that it applied the fallback, and the second invocation reports that it is already applied. The failure is in the test's slicing logic.

## Root cause

The test calculated:

```python
begin = patched_twice.index(PATCHER.ANDROID_BEGIN) + len(PATCHER.ANDROID_BEGIN)
android = patched_twice[begin:else_at]
```

But `ANDROID_BEGIN` is not just a boundary token. It contains the complete `#ifdef __ANDROID__` directive and fallback body, including `return (0);`. Adding its length advances the slice to the end of the fallback. Since `#else` follows immediately, the resulting Android slice is empty.

The helper's own validator uses the same conceptual distinction differently: it checks the region after the begin marker for unsupported group calls. That check is valid for its narrow purpose, but the test also needs to assert the fallback contained inside the marker constant.

## Corrective change

Commit `7434744bf657a81fb1f0f9df1ed5809387f93f8b` changes the test to:

- Set `begin` to the start index of `ANDROID_BEGIN`, without adding its length.
- Slice the Android branch from the beginning of the marker through `ANDROID_ELSE`.
- Keep the upstream slice after `ANDROID_ELSE` and before `ANDROID_END`.
- Add an explanatory comment so a future change does not repeat this boundary mistake.

This correction is deliberately limited to the regression test. It does not change the source patch, upstream non-Android implementation, or unrelated compatibility hooks.

## Verification still required

- [ ] Confirm the next workflow passes the libtirpc regression test.
- [ ] Apply the helper to the exact pinned libtirpc 1.3.8 source.
- [ ] Build libtirpc alone for aarch64 / Android API 24.
- [ ] Build lsof after libtirpc succeeds.
- [ ] Run the full ARM64 bootstrap.
- [ ] Verify ZIP and SHA256 artifact upload.

Do not mark libtirpc or the bootstrap as fixed based solely on this test correction. #70 and #71 never reached compilation.


---

# Bootstrap workflow failure #72

- Recorded: 2026-12-04
- Repository: `RyouRey/ShellGPT`
- Branch: `fix/bootstrap-ci-hardening`
- Workflow: `.github/workflows/build-termux-bootstrap.yml`
- Run: https://github.com/RyouRey/ShellGPT/actions/runs/47332413344
- Run ID: `47332413344`
- Commit tested: `7434744bf657a81fb1f0f9df1ed5809387f93f8b`
- Job ID: `145039150958`

## Confirmed result and progression

Run #72 completed with failure in **Build ARM64 bootstrap**, not in the preparation step.

Passed:
- Checkout and setup steps.
- All Android Bionic compatibility preparation hooks.
- libtirpc regression test: `test_modern_definition_and_idempotence ... ok`.
- Helper idempotency check: first invocation applied the fallback; second invocation reported it was already applied.
- Actual pinned libtirpc 1.3.8 source patch application:
  `Applied libtirpc Android API 24 group-enumeration fallback: /home/builder/.termux-build/libtirpc/src/src/netnamer.c`.
- libtirpc ARM64 build: `termux - build of 'libtirpc' done`.

Failed:
- lsof 4.99.7 ARM64 compilation.
- Artifact collection and upload were skipped.
- The full bootstrap did not complete.

Termux packages source revision used by this run:
`463d49939b992e4ea5acd12e636c4053fb8b3377`.

## Exact compiler failure

The first fatal diagnostic at the end of the build is:

```text
lib/misc.c:1419:23: error: call to undeclared function 'mblen';
ISO C99 and later do not support implicit function declarations
 1419 |                 lnc = mblen(sp, sl);
      |                       ^
1 error generated.
make[1]: *** [Makefile:2935: lib/lsof-misc.o] Error 1
make: *** [Makefile:1293: all] Error 2
[*] Building 'lsof' exited with exit code 2
Failed to build package 'lsof' for arch 'aarch64'
```

This is a compile-time missing declaration/prototype for `mblen()` in the lsof translation unit `lib/misc.c`. It is not a libtirpc failure and not a linker failure: compilation stops while creating `lib/lsof-misc.o`.

## Why this is the next blocker

The workflow's compatibility preparation already adds an Android-only `mblen` declaration to:
- procps `src/pmap.c`;
- Bash `locale.c`.

Those declarations are package-local. They do not apply to lsof's separate `lib/misc.c`.

The pinned Termux package recipe for lsof 4.99.7 declares:

```bash
TERMUX_PKG_DEPENDS="libandroid-support, libtirpc"
```

and its pre-configure hook only runs `autoreconf -fiv`. It does not currently add an lsof-specific declaration for `mblen`, nor does that hook explicitly add `-landroid-support` as a link flag.

The log shows libandroid-support was available/built as a dependency, but dependency presence alone does not make a missing C prototype visible to the compiler. The failure occurs before the final link, so adding a library flag alone cannot fix this diagnostic.

## Recommended next fix

Keep the next change narrowly scoped to lsof:

1. Inspect the pinned lsof 4.99.7 source around `lib/misc.c:1419` and its include list. Confirm which header is expected to declare `mblen` and whether the Android API 24 sysroot omits that declaration.
2. Add an Android-only forward declaration in the lsof source, after the relevant standard includes and before the call, using the correct signature:
   `extern int mblen(const char *s, size_t n);`
   Guard it with `#ifdef __ANDROID__` so non-Android builds remain unchanged. Do not globally alter system headers.
3. Verify the actual lsof link command and resulting symbol resolution. Since the package already depends on `libandroid-support`, check whether Termux's build environment automatically includes it. If not, add `-landroid-support` to lsof's link flags in its package hook. Do not assume the dependency declaration alone links the library.
4. Add a small regression test for the source edit: exactly one guarded declaration, no duplicate insertion on repeated runs, and no change to non-Android code.
5. Rebuild lsof alone for aarch64 / API 24. Confirm both compilation and final linking succeed before launching the full bootstrap.

Do not change libtirpc, Bash, or procps while addressing this lsof-specific failure. Their earlier hooks passed the #72 preparation stage, and libtirpc itself built successfully in this run.

## Verification checklist

- [ ] Inspect pinned lsof 4.99.7 `lib/misc.c` include context.
- [ ] Add idempotent Android-only `mblen` prototype patch to lsof.
- [ ] Confirm whether `-landroid-support` is present in the lsof link command; add only if absent.
- [ ] Rebuild lsof for aarch64 / Android API 24.
- [ ] Confirm lsof install/package step succeeds.
- [ ] Run full ARM64 bootstrap.
- [ ] Verify ZIP and SHA256 artifact upload.

## Handoff summary

The libtirpc regression-test slicing bug is fixed: #72 passed the regression test, applied the patch to the real pinned libtirpc 1.3.8 source, and built libtirpc successfully. The next blocker is isolated to lsof 4.99.7: its `lib/misc.c` calls `mblen()` without a visible declaration under the API 24 headers. Resume by adding and testing a narrowly scoped Android-only declaration for lsof, then verify link resolution against libandroid-support.
