#!/usr/bin/env python3
"""Apply narrowly-scoped compatibility patches to Termux package sources."""
from __future__ import annotations

import argparse
import stat
from pathlib import Path


def patch_perl(source_dir: Path) -> None:
    path = source_dir / "ext/POSIX/POSIX.xs"
    if not path.is_file():
        raise SystemExit(f"Perl POSIX.xs not found: {path}")

    content = path.read_text()
    marker = "RETVAL = ctermid(s);"
    # This helper runs only for the Android target. Keep the replacement as a
    # plain C expression: xsubpp parses preprocessor conditionals in XS files
    # before the target C compiler sees them.
    replacement = """RETVAL = s ? (strcpy(s, "/dev/tty"), s) : (char *)"/dev/tty";"""

    if replacement in content:
        print("Already applied: Perl ctermid Android compatibility")
        return

    count = content.count(marker)
    if count != 1:
        raise SystemExit(
            f"Perl ctermid patch expected exactly one match, found {count}: {path}"
        )

    # Upstream source archives may mark files read-only. Temporarily add
    # owner-write permission, apply the narrow patch, then restore the mode.
    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(content.replace(marker, replacement, 1))
    finally:
        path.chmod(original_mode)
    print(f"Applied Perl ctermid Android compatibility: {path}")


def patch_attr(source_dir: Path) -> None:
    path = source_dir / "libmisc/walk_tree.c"
    if not path.is_file():
        raise SystemExit(f"attr walk_tree.c not found: {path}")

    content = path.read_text()
    marker = "dirtype = IFTODT(st.st_mode);"
    replacement = "dirtype = (st.st_mode & S_IFMT) >> 12;"

    if replacement in content:
        print("Already applied: attr IFTODT Android compatibility")
        return

    count = content.count(marker)
    if count != 1:
        raise SystemExit(
            f"attr IFTODT patch expected exactly one match, found {count}: {path}"
        )

    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(content.replace(marker, replacement, 1))
    finally:
        path.chmod(original_mode)
    print(f"Applied attr IFTODT Android compatibility: {path}")


def patch_tar_timezone(include_dir: Path) -> None:
    """Hide timezone_t below API 35, where Bionic has no tzalloc/mktime_z."""
    path = include_dir / "time.h"
    if not path.is_file():
        raise SystemExit(f"Android sysroot time.h not found: {path}")

    content = path.read_text()
    start = "struct __timezone_t;"
    typedef = "typedef struct __timezone_t* timezone_t;"

    if "#if __ANDROID_API__ >= 35\n" + start in content:
        print("Already applied: Android timezone_t API-level guard")
        return

    if content.count(start) != 1 or content.count(typedef) != 1:
        raise SystemExit(
            "Expected one timezone_t declaration pair in Android time.h; refusing to patch."
        )

    patched = content.replace(
        start,
        "#if __ANDROID_API__ >= 35\n" + start,
        1,
    )
    patched = patched.replace(typedef, typedef + "\n#endif /* __ANDROID_API__ >= 35 */", 1)

    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(patched)
    finally:
        path.chmod(original_mode)

    print(f"Applied Android timezone_t API-level guard: {path}")



def patch_dpkg(source_dir: Path) -> None:
    """Disable sync_file_range hints for Android Bionic targets.

    dpkg performs a later fsync() for data integrity. sync_file_range() here
    is only an asynchronous writeback hint, and Bionic exposes it starting at
    API 26 while this bootstrap toolchain targets API 24.
    """
    path = source_dir / "src/main/archives.c"
    if not path.is_file():
        raise SystemExit(f"dpkg archives.c not found: {path}")

    content = path.read_text()
    guards = (
        "#if defined(SYNC_FILE_RANGE_WRITE)",
        "#if defined(SYNC_FILE_RANGE_WAIT_BEFORE)",
    )
    for marker in guards:
        replacement = marker + " && !defined(__ANDROID__)"
        if replacement in content:
            continue
        count = content.count(marker)
        if count != 1:
            raise SystemExit(
                f"dpkg sync_file_range guard expected exactly one match, "
                f"found {count}: {marker} in {path}"
            )
        content = content.replace(marker, replacement, 1)

    path.write_text(content)
    print(f"Applied dpkg Android sync_file_range fallback: {path}")

def patch_procps(source_dir: Path) -> None:
    """Declare mblen supplied by libandroid-support on Android API 24."""
    path = source_dir / "src/pmap.c"
    if not path.is_file():
        raise SystemExit(f"procps pmap.c not found: {path}")

    content = path.read_text()
    marker = '#include "pids.h"'
    declaration = """#ifdef __ANDROID__
/* API 24 Bionic headers omit mblen; procps links its implementation from
 * Termux libandroid-support (see packages/procps/build.sh). */
extern int mblen(const char *s, size_t n);
#endif"""
    if declaration in content:
        print("Already applied: procps mblen declaration for Android")
        return
    if content.count(marker) != 1:
        raise SystemExit(
            f"procps mblen patch expected exactly one include marker, found "
            f"{content.count(marker)}: {path}"
        )

    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(content.replace(marker, marker + "\n\n" + declaration, 1))
    finally:
        path.chmod(original_mode)
    print(f"Applied procps Android mblen declaration: {path}")

def patch_bash(source_dir: Path) -> None:
    """Disable unavailable group enumeration and declare support mblen on Android."""
    bashline = source_dir / "bashline.c"
    if not bashline.is_file():
        raise SystemExit(f"Bash bashline.c not found: {bashline}")
    content = bashline.read_text()
    group_guard = "#if defined (__WIN32__) || defined (__OPENNT) || !defined (HAVE_GRP_H)"
    android_guard = "#if defined (__WIN32__) || defined (__OPENNT) || !defined (HAVE_GRP_H) || defined (__ANDROID__)"
    if android_guard not in content:
        if content.count(group_guard) != 1:
            raise SystemExit("Bash group completion guard not found exactly once; refusing to patch.")
        original_mode = stat.S_IMODE(bashline.stat().st_mode)
        try:
            bashline.chmod(original_mode | stat.S_IWUSR)
            bashline.write_text(content.replace(group_guard, android_guard, 1))
        finally:
            bashline.chmod(original_mode)

    locale = source_dir / "locale.c"
    if not locale.is_file():
        raise SystemExit(f"Bash locale.c not found: {locale}")
    content = locale.read_text()
    marker = "#include <errno.h>"
    declaration = """#ifdef __ANDROID__
/* Bionic API 24 omits the prototype; libandroid-support provides mblen. */
extern int mblen(const char *s, size_t n);
#endif"""
    if declaration not in content:
        if content.count(marker) != 1:
            raise SystemExit("Bash locale.c errno include not found exactly once; refusing to patch.")
        original_mode = stat.S_IMODE(locale.stat().st_mode)
        try:
            locale.chmod(original_mode | stat.S_IWUSR)
            locale.write_text(content.replace(marker, marker + "\n\n" + declaration, 1))
        finally:
            locale.chmod(original_mode)

    if android_guard not in bashline.read_text() or declaration not in locale.read_text():
        raise SystemExit("Bash Android compatibility patch verification failed.")
    print("Applied Bash Android group-enumeration and mblen compatibility patches.")


LSOF_MBLEN_DECLARATION = """#ifdef __ANDROID__
#include <stddef.h>
/* Android API 24 omits the mblen prototype; libandroid-support provides it. */
extern int mblen(const char *s, size_t n);
#endif"""


def patch_lsof(source_dir: Path) -> None:
    """Expose libandroid-support's mblen prototype to lsof on Android API 24."""
    path = source_dir / "lib/misc.c"
    if not path.is_file():
        raise SystemExit(f"lsof misc.c not found: {path}")

    content = path.read_text()
    if LSOF_MBLEN_DECLARATION in content:
        if content.count(LSOF_MBLEN_DECLARATION) != 1:
            raise SystemExit("lsof mblen declaration is duplicated; refusing to continue.")
        print("Already applied: lsof Android mblen declaration")
        return

    if "extern int mblen(" in content:
        raise SystemExit("An unexpected mblen declaration already exists in lsof misc.c.")
    marker = '#include "dlsof.h"'
    if content.count(marker) != 1:
        raise SystemExit(
            f"lsof mblen patch expected exactly one include marker, found {content.count(marker)}: {path}"
        )

    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(content.replace(marker, marker + "\n\n" + LSOF_MBLEN_DECLARATION, 1))
    finally:
        path.chmod(original_mode)

    patched = path.read_text()
    if patched.count(LSOF_MBLEN_DECLARATION) != 1:
        raise SystemExit("lsof Android mblen declaration verification failed.")
    if patched.count(marker) != 1:
        raise SystemExit("lsof include marker changed unexpectedly after patch.")
    print(f"Applied lsof Android mblen declaration: {path}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("package", choices=("perl", "attr", "libacl", "tar", "dpkg", "procps", "bash", "lsof"))
    parser.add_argument("source_dir", type=Path)
    args = parser.parse_args()

    if args.package == "perl":
        patch_perl(args.source_dir)
    elif args.package in ("attr", "libacl"):
        patch_attr(args.source_dir)
    elif args.package == "tar":
        patch_tar_timezone(args.source_dir)
    elif args.package == "dpkg":
        patch_dpkg(args.source_dir)
    elif args.package == "procps":
        patch_procps(args.source_dir)
    elif args.package == "bash":
        patch_bash(args.source_dir)
    elif args.package == "lsof":
        patch_lsof(args.source_dir)


if __name__ == "__main__":
    main()
