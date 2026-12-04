#!/usr/bin/env python3
"""Apply the Android API 24 compatibility fix to libtirpc's netnamer.c."""
from __future__ import annotations

import re
import stat
import sys
from pathlib import Path


ANDROID_BEGIN = """#ifdef __ANDROID__
	/* Bionic does not expose group enumeration before API 26.
	 * netname2user() sets the primary GID separately; return no
	 * supplementary groups on this Android API 24 path.
	 */
	return (0);
"""
ANDROID_ELSE = "#else /* !__ANDROID__ */"
ANDROID_END = "#endif /* !__ANDROID__ */"


def _matching_delimiter(text: str, start: int, opening: str, closing: str) -> int:
    """Return the matching delimiter, ignoring C comments and literals."""
    depth = 0
    i = start
    state = "code"
    while i < len(text):
        ch = text[i]
        nxt = text[i + 1] if i + 1 < len(text) else ""
        if state == "line_comment":
            if ch == "\n":
                state = "code"
        elif state == "block_comment":
            if ch == "*" and nxt == "/":
                state = "code"
                i += 1
        elif state in ("string", "char"):
            if ch == "\\":
                i += 1
            elif (state == "string" and ch == '"') or (state == "char" and ch == "'"):
                state = "code"
        else:
            if ch == "/" and nxt == "/":
                state = "line_comment"
                i += 1
            elif ch == "/" and nxt == "*":
                state = "block_comment"
                i += 1
            elif ch == '"':
                state = "string"
            elif ch == "'":
                state = "char"
            elif ch == opening:
                depth += 1
            elif ch == closing:
                depth -= 1
                if depth == 0:
                    return i
        i += 1
    raise SystemExit(f"Unbalanced C delimiter {opening}{closing}; refusing to patch.")


def _locate_getgroups(text: str) -> tuple[int, int]:
    """Locate the ANSI-style _getgroups definition used by pinned libtirpc 1.3.8."""
    declaration = re.compile(r"(?m)^\s*static\s+int\s+_getgroups\s*\(")
    matches = list(declaration.finditer(text))
    definitions: list[tuple[int, int]] = []

    for match in matches:
        paren_open = text.find("(", match.start(), match.end())
        paren_close = _matching_delimiter(text, paren_open, "(", ")")
        # A prototype ends at ';'. A definition has '{' first, either
        # immediately (ANSI) or after old-style parameter declarations (K&R).
        brace = text.find("{", paren_close + 1)
        semicolon = text.find(";", paren_close + 1)
        if brace < 0 or (semicolon >= 0 and semicolon < brace):
            continue
        definitions.append((brace, _matching_delimiter(text, brace, "{", "}")))

    if len(definitions) != 1:
        raise SystemExit(
            f"Expected exactly one _getgroups() definition, found {len(definitions)}; refusing to patch."
        )
    return definitions[0]


def patch_libtirpc(source_dir: Path) -> None:
    path = source_dir / "src/netnamer.c"
    if not path.is_file():
        raise SystemExit(f"libtirpc netnamer.c not found: {path}")

    content = path.read_text()
    markers = (ANDROID_BEGIN, ANDROID_ELSE, ANDROID_END)
    if all(content.count(marker) == 1 for marker in markers):
        print("Already applied: libtirpc Android API 24 group-enumeration fallback")
        return
    if any(marker in content for marker in markers):
        raise SystemExit("Partial/duplicate libtirpc patch markers found; refusing to patch.")

    body_open, body_close = _locate_getgroups(content)
    original_body = content[body_open + 1:body_close]
    for symbol in ("setgrent", "getgrent", "endgrent"):
        if original_body.count(symbol) != 1:
            raise SystemExit(
                f"Expected exactly one {symbol} reference in _getgroups(); refusing to patch."
            )

    patched = (
        content[:body_open + 1]
        + "\n"
        + ANDROID_BEGIN
        + ANDROID_ELSE
        + original_body
        + ANDROID_END
        + "\n"
        + content[body_close:]
    )

    # Verify each preprocessor branch independently. ANDROID_BEGIN ends
    # before #else; do not include the upstream branch in the Android region.
    begin = patched.index(ANDROID_BEGIN)
    else_at = patched.index(ANDROID_ELSE, begin)
    end = patched.index(ANDROID_END, else_at)
    android_region = patched[begin + len(ANDROID_BEGIN):else_at]
    upstream_region = patched[else_at + len(ANDROID_ELSE):end]
    if any(symbol in android_region for symbol in ("setgrent", "getgrent", "endgrent")):
        raise SystemExit("Unsupported group-enumeration call leaked into Android branch.")
    if any(symbol not in upstream_region for symbol in ("setgrent", "getgrent", "endgrent")):
        raise SystemExit("Original non-Android group enumeration was not preserved.")
    if any(patched.count(marker) != 1 for marker in (ANDROID_BEGIN, ANDROID_ELSE, ANDROID_END)):
        raise SystemExit("libtirpc Android patch markers are not unique.")

    original_mode = stat.S_IMODE(path.stat().st_mode)
    try:
        path.chmod(original_mode | stat.S_IWUSR)
        path.write_text(patched)
    finally:
        path.chmod(original_mode)

    verified = path.read_text()
    _locate_getgroups(verified)
    if any(verified.count(marker) != 1 for marker in (ANDROID_BEGIN, ANDROID_ELSE, ANDROID_END)):
        raise SystemExit("libtirpc Android patch verification failed.")
    print(f"Applied libtirpc Android API 24 group-enumeration fallback: {path}")


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit(f"Usage: {Path(sys.argv[0]).name} TERMUX_PKG_SRCDIR")
    patch_libtirpc(Path(sys.argv[1]))


if __name__ == "__main__":
    main()
