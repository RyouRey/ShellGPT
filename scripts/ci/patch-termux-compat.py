#!/usr/bin/env python3
"""Apply narrowly-scoped compatibility patches to Termux package sources."""
from __future__ import annotations

import argparse
from pathlib import Path


def patch_perl(source_dir: Path) -> None:
    path = source_dir / "ext/POSIX/POSIX.xs"
    if not path.is_file():
        raise SystemExit(f"Perl POSIX.xs not found: {path}")

    content = path.read_text()
    marker = "RETVAL = ctermid(s);"
    replacement = """#ifdef __ANDROID__
        /* Bionic does not provide ctermid(); POSIX specifies /dev/tty. */
        if (s != NULL) {
            strcpy(s, "/dev/tty");
            RETVAL = s;
        } else {
            RETVAL = (char *)"/dev/tty";
        }
#else
        RETVAL = ctermid(s);
#endif"""

    if replacement in content:
        print("Already applied: Perl ctermid Android compatibility")
        return

    count = content.count(marker)
    if count != 1:
        raise SystemExit(
            f"Perl ctermid patch expected exactly one match, found {count}: {path}"
        )

    path.write_text(content.replace(marker, replacement, 1))
    print(f"Applied Perl ctermid Android compatibility: {path}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("package", choices=("perl",))
    parser.add_argument("source_dir", type=Path)
    args = parser.parse_args()

    if args.package == "perl":
        patch_perl(args.source_dir)


if __name__ == "__main__":
    main()
