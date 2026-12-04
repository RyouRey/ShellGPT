#!/usr/bin/env python3
"""Regression tests for the generated bootstrap app-data path migration."""
from __future__ import annotations

import importlib.util
from pathlib import Path
import unittest

HELPER = Path(__file__).resolve().parents[2] / "ci" / "patch-bootstrap-prefix.py"
SPEC = importlib.util.spec_from_file_location("patch_bootstrap_prefix", HELPER)
assert SPEC and SPEC.loader
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class BootstrapPrefixMigrationTests(unittest.TestCase):
    def test_private_paths_are_rewritten(self):
        source = (
            b'PREFIX="/data/data/com.termux/files/usr"\n'
            b'HOME="/data/data/com.termux/files/home"\n'
            b'CACHE="/data/data/com.termux/cache"\n'
        )
        actual, count = MODULE.rewrite_text(source)
        self.assertEqual(count, 3)
        self.assertIn(b"/data/data/com.suirei.shellgpt/files/usr", actual)
        self.assertIn(b"/data/data/com.suirei.shellgpt/files/home", actual)
        self.assertIn(b"/data/data/com.suirei.shellgpt/cache", actual)
        self.assertNotIn(b"/data/data/com.termux/files", actual)

    def test_android_component_names_are_not_globally_replaced(self):
        source = (
            b'"com.termux/com.termux.app.TermuxService"\n'
            b'"com.termux/com.termux.app.TermuxOpenReceiver"\n'
            b'"com.termux.termuxam.Am"\n'
        )
        actual, count = MODULE.rewrite_text(source)
        self.assertEqual(count, 0)
        self.assertEqual(actual, source)

    def test_pkg_user_agent_and_termux_info_app_id_are_updated(self):
        source = (
            b'Termux (com.termux; install-prefix:/data/data/com.termux/files/usr)'
            b' echo -n "com.termux"'
        )
        actual, count = MODULE.rewrite_text(source)
        self.assertEqual(count, 3)
        self.assertIn(b"ShellGPT (com.suirei.shellgpt; install-prefix:", actual)
        self.assertIn(b'echo -n "com.suirei.shellgpt"', actual)

    def test_binary_payload_is_untouched(self):
        source = b"ELF\0/data/data/com.termux/files/usr"
        actual, count = MODULE.rewrite_text(source)
        self.assertEqual(count, 0)
        self.assertEqual(actual, source)

    def test_migration_is_idempotent(self):
        once, first_count = MODULE.rewrite_text(
            b'/data/data/com.termux/files/usr/bin/bash'
        )
        twice, second_count = MODULE.rewrite_text(once)
        self.assertEqual(first_count, 1)
        self.assertEqual(second_count, 0)
        self.assertEqual(twice, once)


if __name__ == "__main__":
    unittest.main()
