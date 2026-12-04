#!/usr/bin/env python3
"""Regression tests for the libtirpc 1.3.8 Android source patch."""
from __future__ import annotations

import importlib.util
import tempfile
import unittest
from pathlib import Path

HELPER = Path(__file__).resolve().parents[1] / "patch-libtirpc.py"
SPEC = importlib.util.spec_from_file_location("patch_libtirpc", HELPER)
assert SPEC is not None and SPEC.loader is not None
PATCHER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(PATCHER)

# libtirpc 1.3.8 uses the modern multi-line ANSI definition. The old helper
# incorrectly assumed the K&R "_getgroups(uname, groups)" declaration.
FIXTURE = """#include <grp.h>
#define NGROUPS 16
static int
_getgroups(
        char *uname,
        gid_t *groups)
{
        gid_t ngroups = 0;
        struct group *grp;
        int i;
        int j;
        int filter;

        setgrent();
        while ((grp = getgrent())) {
                for (i = 0; grp->gr_mem[i]; i++) {
                        if (!strcmp(grp->gr_mem[i], uname)) {
                                if (ngroups == NGROUPS)
                                        goto toomany;
                                filter = 0;
                                for (j = 0; j < ngroups; j++)
                                        if (groups[j] == grp->gr_gid) {
                                                filter++;
                                                break;
                                        }
                                if (!filter)
                                        groups[ngroups++] = grp->gr_gid;
                        }
                }
        }
toomany:
        endgrent();
        return (ngroups);
}
"""


class LibtirpcPatchTests(unittest.TestCase):
    def test_modern_definition_and_idempotence(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            source_dir = Path(tmp)
            (source_dir / "src").mkdir()
            source = source_dir / "src/netnamer.c"
            source.write_text(FIXTURE)

            PATCHER.patch_libtirpc(source_dir)
            patched_once = source.read_text()
            PATCHER.patch_libtirpc(source_dir)
            patched_twice = source.read_text()

            self.assertEqual(patched_once, patched_twice)
            self.assertEqual(patched_twice.count(PATCHER.ANDROID_BEGIN), 1)
            self.assertEqual(patched_twice.count(PATCHER.ANDROID_END), 1)

            branch = patched_twice.split(PATCHER.ANDROID_BEGIN, 1)[1].split(
                PATCHER.ANDROID_END, 1
            )[0]
            android, upstream = branch.split("#else /* !__ANDROID__ */", 1)
            self.assertIn("return (0);", android)
            for symbol in ("setgrent", "getgrent", "endgrent"):
                self.assertNotIn(symbol, android)
                self.assertIn(symbol, upstream)
                self.assertEqual(patched_twice.count(symbol), 1)

            self.assertIn("#else /* !__ANDROID__ */", patched_twice)
            self.assertIn("return (ngroups);", patched_twice)


if __name__ == "__main__":
    unittest.main()
