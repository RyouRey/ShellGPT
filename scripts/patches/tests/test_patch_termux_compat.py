#!/usr/bin/env python3
"""Regression tests for the lsof 4.99.7 Android mblen compatibility patch."""
from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

HELPER = Path(__file__).resolve().parents[2] / "ci" / "patch-termux-compat.py"
SPEC = importlib.util.spec_from_file_location("patch_termux_compat", HELPER)
assert SPEC is not None and SPEC.loader is not None
PATCHER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(PATCHER)

FIXTURE = """#include "common.h"
#include "dlsof.h"

#if defined(HASWIDECHAR)
int sample(void) {
    return mblen("x", 1);
}
#endif
"""


class LsofPatchTests(unittest.TestCase):
    def test_android_declaration_is_scoped_and_idempotent(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            source_dir = Path(tmp)
            (source_dir / "lib").mkdir()
            source = source_dir / "lib/misc.c"
            source.write_text(FIXTURE)

            PATCHER.patch_lsof(source_dir)
            once = source.read_text()
            PATCHER.patch_lsof(source_dir)
            twice = source.read_text()

            expected = FIXTURE.replace(
                '#include "dlsof.h"',
                '#include "dlsof.h"\n\n' + PATCHER.LSOF_MBLEN_DECLARATION,
                1,
            )
            self.assertEqual(once, expected)
            self.assertEqual(twice, once)
            self.assertEqual(twice.count(PATCHER.LSOF_MBLEN_DECLARATION), 1)
            self.assertIn("#ifdef __ANDROID__", twice)
            self.assertIn("extern int mblen(const char *s, size_t n);", twice)
            self.assertIn("#if defined(HASWIDECHAR)", twice)

    def test_missing_include_marker_fails_closed(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            source_dir = Path(tmp)
            (source_dir / "lib").mkdir()
            source = source_dir / "lib/misc.c"
            original = '#include "common.h"\nint sample(void) { return 0; }\n'
            source.write_text(original)

            with self.assertRaises(SystemExit):
                PATCHER.patch_lsof(source_dir)
            self.assertEqual(source.read_text(), original)


if __name__ == "__main__":
    unittest.main()
