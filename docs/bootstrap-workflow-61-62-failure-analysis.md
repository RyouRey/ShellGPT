# Bootstrap workflow failures #61–#62

Date: 2026-12-04  
Repository: \`RyouRey/ShellGPT\`  
Branch: \`fix/bootstrap-ci-hardening\`  
Workflow: \`.github/workflows/build-termux-bootstrap.yml\`

## Summary

Workflow runs **#61 and #62 both fail at the same native compilation point**. The failure is not in the ShellGPT-specific workflow setup steps, the Docker/FUSE fallback, or the recently added Bash/command-not-found shell-hook checks. Both runs reach the ARM64 bootstrap build and stop while building the \`lsof\` dependency chain, specifically while compiling **libtirpc**.

The first actionable failure is in \`src/netnamer.c\`: Android API 24 does not expose the group-database iteration functions \`setgrent()\`, \`getgrent()\`, and \`endgrent()\` to this target. Clang treats their undeclared calls as errors, and the pointer assignment from the implicit \`int\` result of \`getgrent()\` also fails.

## Run records

| Run | Run ID | Commit | Result | Failed step |
|---|---:|---|---|---|
| [#61](https://github.com/RyouRey/ShellGPT/actions/runs/47285203808) | \`47285203808\` | \`ae951e406e07657b4d41f8f729a06dae630a98fd\` | failure | Build ARM64 bootstrap |
| [#62](https://github.com/RyouRey/ShellGPT/actions/runs/47285232788) | \`47285232788\` | \`9252dcf231153a1fb8fa814f5e68ba2ed8412832\` | failure | Build ARM64 bootstrap |

Both runs have the same completed step pattern:
- Steps 1–14 completed successfully.
- Step 15, **Build ARM64 bootstrap**, failed.
- Artifact collection and upload were skipped because the build did not produce the expected archive.

## Exact failure evidence

Both logs report errors in:

\`\`\`text
/home/builder/.termux-build/libtirpc/src/src/netnamer.c
\`\`\`

The failing calls are:

\`\`\`text
error: call to undeclared function 'setgrent'
error: call to undeclared function 'getgrent'
error: incompatible integer to pointer conversion assigning to 'struct group *' from 'int'
error: call to undeclared function 'endgrent'
\`\`\`

The failing source statements are in libtirpc's \`_getgroups()\` implementation:

\`\`\`c
setgrent();
while ((grp = getgrent())) {
    ...
}
...
endgrent();
\`\`\`

The compiler then aborts the libtirpc target:
- \`libtirpc_la-netnamer.lo\` fails.
- Recursive \`make\` exits with status 2.
- Termux reports: \`Failed to build package 'lsof' for arch 'aarch64'\`.

The log also contains libtirpc configure warnings about unrecognized optional flags (\`--disable-rpath\`, \`--disable-rpath-hack\`, \`--disable-nls\`) and legacy C prototype warnings. These are **not the fatal error** in either run.

## Root cause

This is an Android Bionic API-level compatibility issue.

The bootstrap toolchain targets Android API 24. Bionic's \`grp.h\` only makes the group enumeration APIs \`getgrent()\`, \`setgrent()\`, and \`endgrent()\` available starting at API 26. Therefore, libtirpc's \`_getgroups()\` implementation cannot compile as written for this API 24 target.

The earlier compatibility work for Python's \`grp\` module does not fix this failure: Python's \`grpmodule.c\` and libtirpc's \`src/netnamer.c\` are separate consumers of the same unavailable group-enumeration API. Likewise, the existing coreutils/findutils \`endpwent\` changes do not affect libtirpc.

## Recommended repair

**Preferred direction: patch libtirpc's Android implementation, not the global API level.**

1. Add a narrowly scoped \`termux_step_pre_configure()\` hook to \`packages/libtirpc/build.sh\` in the pinned Termux packages checkout. Apply the patch after the libtirpc source has been extracted and before configure/compile.
2. Replace the \`_getgroups()\` dependency on \`setgrent/getgrent/endgrent\` with an Android-compatible implementation based on \`getgrouplist()\`, if the pinned NDK/Bionic headers and API 24 target confirm that interface is available.
3. Preserve the existing function contract carefully:
   - Keep the primary GID handling consistent with \`netname2user()\`.
   - Bound the number of returned GIDs to \`NGROUPS\` (16).
   - Handle \`getgrouplist()\` reporting a required count larger than the supplied buffer without reading beyond the buffer.
   - Preserve duplicate filtering if the replacement API can return duplicates.
   - Decide explicitly whether the primary GID belongs in \`gidlist\`; do not silently change the existing behavior.
4. If a reliable \`getgrouplist()\` implementation cannot be used at API 24, use a compile-time Android fallback that returns zero supplementary groups while preserving the primary \`gidp\` already set by \`netname2user()\`. Document this reduced supplementary-group behavior. Do not call API 26-only enumeration functions on the API 24 path.
5. Keep the change Android-scoped (\`#ifdef __ANDROID__\`) so non-Android platforms retain the upstream implementation.
6. Add a pre-build assertion or compile-only test that verifies the Android branch contains no references to \`setgrent/getgrent/endgrent\` for the API 24 build.
7. Build/test the libtirpc package by itself first, then resume the full ARM64 bootstrap. This isolates the package-level fix and avoids spending a full bootstrap cycle on an unverified patch.

**Do not solve this by globally raising the Android API target to 26** unless the app's minimum supported Android version is intentionally being changed. That would alter the compatibility target for the entire bootstrap rather than fixing this package's unsupported API usage.

## Regression-prevention notes

- A successful workflow setup step is not proof that every downstream native package is API-compatible.
- Compatibility patches must be attached to the package that owns the failing source file. A Python patch does not cover libtirpc, even when both involve \`grp\` APIs.
- Keep package patches idempotent and fail closed when the expected source marker is absent or appears an unexpected number of times.
- Validate the resulting patched source, not only the helper script syntax.
- After the libtirpc package build passes, confirm the build proceeds beyond the \`lsof\` dependency before recording the bootstrap as repaired.

## Source links

- [Workflow #61](https://github.com/RyouRey/ShellGPT/actions/runs/47285203808)
- [Workflow #62](https://github.com/RyouRey/ShellGPT/actions/runs/47285232788)
- [Termux libtirpc package recipe at the pinned upstream revision](https://github.com/termux/termux-packages/blob/463d49939b992e4ea5acd12e636c4053fb8b3377/packages/libtirpc/build.sh)
- [Termux lsof package recipe at the pinned upstream revision](https://github.com/termux/termux-packages/blob/463d49939b992e4ea5acd12e636c4053fb8b3377/packages/lsof/build.sh)
- [AOSP Bionic grp.h](https://github.com/aosp-mirror/platform_bionic/blob/master/libc/include/grp.h)

## Handoff status

- [x] #61 log inspected; fatal error recorded.
- [x] #62 log inspected; same fatal error confirmed.
- [x] Root cause identified as libtirpc group enumeration vs Android API 24.
- [x] Suggested package-scoped repair and regression checks documented.
- [ ] libtirpc patch implemented.
- [ ] Isolated libtirpc build passed.
- [ ] Full ARM64 bootstrap and artifact upload passed.

This document records diagnosis and recommendations only. No #61/#62 repair is claimed as implemented.
