#!/usr/bin/env python3
"""Apply the Android API 24 compatibility fix to libtirpc's netnamer.c."""
from __future__ import annotations

import re
import stat
import sys
from pathlib import Path


ANDROID_BRANCH = """#ifdef __ANDROID__
	/* Bionic does not expose group enumeration before API 26.
	 * getgrouplist() on Android reports only the primary group, so this
	 * function returns no supplementary groups while netname2user()
	 * continues to provide the primary GID separately.
	 */
	return (0);
#else
"""

ANDROID_END = "#endif /* __ANDROID__ */"


def patch_libtirpc(source_dir: Path) -> None:
    path = source_dir / "src/netnamer.c"
    if not path.is_file():
        raise SystemExit(f"libtirpc netnamer.c not found: {path}")

    content = path.read_text()
    if ANDROID_BRANCH in content and ANDROID_END in content:
        print("Already applied: libtirpc Android API 24 group-enumeration fallback")
        return

    # Match the K&R-style _getgroups definition in the pinned libtirpc 1.3.8
    # source. Keep the upstream implementation unchanged for non-Android.
    match = re.search(
        r"(?ms)^static int\s+_getgroups\s*\(uname,\s*groups\)\s*.*?\n\{",
        content,
    )
    if match is None:
        raise SystemExit(
            f"Could not locate the expected libtirpc _getgroups() definition: {path}"
        )

    body_start = match.end()
    return_marker = "return (ngroups);"
    return_at = content.find(return_marker, body_start)
    if return_at < 0:
        raise SystemExit(
            f"Could not locate _getgroups() return marker after its definition: {path}"
        )

    # Ensure the return marker belongs to this function and that the original
    # implementation still contains all three unavailable Bionic calls.
    next_function = content.find("\n}\n", body_start)
    if next_function < 0 or return_at > next_function:
        raise SystemExit("Unexpected _getgroups() function structure; refusing to patch.")
    function_body = content[body_start:next_function]
    for symbol in ("setgrent();", "getgrent()", "endgrent();"):
        if function_body.count(symbol) != 1:
            raise SystemExit(
                f"Expected exactly one {symbol!r} in libtirpc _getgroups(); refusing to patch."
            )

    patched = (
        content[:body_start]
        + "\n"
        + ANDROID_BRANCH
        + content[body_start:return_at + len(return_marker)]
        + "\n"
        + ANDROID_END
        + content[return_at + len(return_marker):]
    )

    # Assert that the Android branch is an early return and all unsupported
    # enumeration calls remain confined to the non-Android branch.
    android_start = patched.index(ANDROID_BRANCH)
    android_end = patched.index(ANDROID_END, android_start)
    android_region = patched[android_start:android_end]
    if any(symbol in android_region for symbol in ("setgrent", "getgrent", "endgrent")):
        raise SystemExit("Unsupported group-enumeration call leaked into Android branch.")
    if patched.count(ANDROID_BRANCH) != 1 or patched.count(ANDROID_END) != 1:
        raise SystemExit("libtirpc Android patch markers are not unique.")

    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(patched)
    finally:
        path.chmod(original_mode)

    verified = path.read_text()
    if ANDROID_BRANCH not in verified or ANDROID_END not in verified:
        raise SystemExit("libtirpc Android patch verification failed.")
    print(f"Applied libtirpc Android API 24 group-enumeration fallback: {path}")


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit(f"Usage: {Path(sys.argv[0]).name} TERMUX_PKG_SRCDIR")
    patch_libtirpc(Path(sys.argv[1]))


if __name__ == "__main__":
    main()
