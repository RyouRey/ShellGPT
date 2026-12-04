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
autoreconf_marker, libtirpc_call + "\\\\n" + autoreconf_marker, 1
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
