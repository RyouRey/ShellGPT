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

    def test_wake_lock_scripts_target_shellgpt_service(self):
        source = (
            b'am startservice \\\n'
            b'\t--user "$TERMUX__USER_ID" \\\n'
            b'\t-a "com.termux.service_wake_lock" \\\n'
            b'\t"com.termux/com.termux.app.TermuxService" \\\n'
            b'\t> /dev/null'
        )
        actual, count = MODULE.rewrite_text(source, "bin/termux-wake-lock")
        self.assertEqual(count, 1)
        self.assertIn(b"com.suirei.shellgpt.action.WAKE_LOCK", actual)
        self.assertIn(b"com.suirei.shellgpt.terminal.ShellGptWakeLockService", actual)
        self.assertNotIn(b"com.termux/com.termux.app.TermuxService", actual)

    def test_open_uses_android_view_for_urls_without_termux_receiver(self):
        source = (
            b'am broadcast --user "$TERMUX__USER_ID" \\\n'
            b'\t-a "$ACTION" \\\n'
            b'\t-n "com.termux/com.termux.app.TermuxOpenReceiver" \\\n'
            b'\t$EXTRAS \\\n'
            b'\t-d "$FILE" \\\n'
            b'\t> /dev/null'
        )
        actual, count = MODULE.rewrite_text(source, "bin/termux-open")
        self.assertEqual(count, 1)
        self.assertIn(b"am start --user", actual)
        self.assertIn(b"http://*|https://*", actual)
        self.assertNotIn(b"TermuxOpenReceiver", actual)

    def test_open_url_accepts_only_one_http_or_https_url(self):
        source = (
            b"#!/data/data/com.termux/files/usr/bin/sh\n"
            b'exec am start --user "$TERMUX__USER_ID" -a android.intent.action.VIEW -d "$@"\n'
        )
        actual, count = MODULE.rewrite_text(source, "bin/termux-open-url")
        self.assertEqual(count, 2)
        self.assertIn(b'http://*|https://*', actual)
        self.assertIn(b'-d "$1"', actual)
        self.assertIn(b"TERMUX__USER_ID=0", actual)
        self.assertNotIn(b'-d "$@"', actual)

    def test_storage_setup_fails_fast_without_termux_receiver(self):
        source = (
            b"#!/data/data/com.termux/files/usr/bin/bash\n"
            b"am broadcast --user 0 -a com.termux.app.reload_style\n"
        )
        actual, count = MODULE.rewrite_text(source, "bin/termux-setup-storage")
        self.assertEqual(count, 2)
        self.assertIn(b"Storage Access Framework", actual)
        self.assertNotIn(b"am broadcast", actual)

    def test_change_repo_fails_fast_instead_of_waiting_for_dialog_input(self):
        source = (
            b"#!/data/data/com.termux/files/usr/bin/bash\n"
            b"dialog --radiolist\n"
        )
        actual, count = MODULE.rewrite_text(source, "bin/termux-change-repo")
        self.assertEqual(count, 2)
        self.assertIn(b"termux-change-repo is interactive", actual)
        self.assertNotIn(b"dialog --radiolist", actual)

    def test_reset_command_fails_safely_without_termux_service(self):
        source = (
            b"#!/data/data/com.termux/files/usr/bin/bash\n"
            b"unset LD_PRELOAD LD_LIBRARY_PATH\n"
            b'echo "You are going to reset your Termux installation."\n'
        )
        actual, count = MODULE.rewrite_text(source, "bin/termux-reset")
        self.assertEqual(count, 2)
        self.assertIn(b"termux-reset is disabled in ShellGPT", actual)
        self.assertNotIn(b"com.termux.app.TermuxService", actual)
        self.assertNotIn(b"rm -rf", actual)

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
