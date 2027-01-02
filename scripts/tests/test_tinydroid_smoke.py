"""TinyDroid checks without a device, downloads or a Gradle build."""

import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
from unittest.mock import patch
from xml.etree import ElementTree as ET

from scripts import tinydroid_smoke as td

PACKAGE = "com.silent.android.webhtv"
BADGING = f"package: name='{PACKAGE}' versionCode='560'\napplication-debuggable\nnative-code: 'arm64-v8a'\n"


class TestSmoke(unittest.TestCase):
    def test_playback_requires_first_frame_and_progress(self):
        started = b"action=first-frame key=test\nplaying changed isPlaying=true\n"
        first = b"video.syncKaraokePosition pos=55\n"
        second = b"video.syncKaraokePosition pos=1245\n"
        self.assertTrue(td.playing(started + first + second))
        for log in (started, first + second, started + first + first, started + second + first):
            self.assertFalse(td.playing(log))

    def test_only_mobile_arm64_debug(self):
        self.assertEqual(PACKAGE, td.check_apk(BADGING))
        self.assertEqual(PACKAGE + ".demo", td.check_apk(BADGING.replace(PACKAGE, PACKAGE + ".demo")))
        for badging in (BADGING.replace("application-debuggable", ""),
                        BADGING.replace("arm64-v8a", "armeabi-v7a"),
                        BADGING.replace(PACKAGE, PACKAGE + "other"),
                        BADGING + "uses-feature-not-required: name='android.software.leanback'"):
            with self.subTest(badging=badging), self.assertRaises(ValueError):
                td.check_apk(badging)

    def test_bad_archive_is_never_extracted(self):
        with tempfile.TemporaryDirectory() as temp, patch.object(td.tarfile, "open") as unpack:
            root = Path(temp)
            (root / td.ARCHIVE).write_bytes(b"bad archive")
            with self.assertRaisesRegex(ValueError, "校验失败"):
                td.runtime(root, root / "work")
            unpack.assert_not_called()

    def test_adb_and_network_are_isolated(self):
        root = Path("/fixture")
        with patch.object(td, "sdk_tool", return_value=root / "adb"):
            command = td.sandbox(root, root / "app.apk", root / "output", root)
        for flag in ("--unshare-pid", "--unshare-net", "--clearenv", "--die-with-parent"):
            self.assertIn(flag, command)
        self.assertNotIn("--net", command)
        self.assertNotIn(str(Path.home()), command)
        with patch.object(subprocess, "run") as run:
            td.adb("install", "-r", "/test.apk")
            self.assertEqual(["/adb", "-s", "127.0.0.1:5555", "install", "-r", "/test.apk"],
                             run.call_args.args[0])

    def test_wait_for_own_window_then_use_actual_view_bounds(self):
        state = f"mResumedActivity: {PACKAGE}/Home".encode()
        xml = f'<hierarchy><node resource-id="{PACKAGE}:id/search" bounds="[15,10][51,30]"/></hierarchy>'
        responses = [b"mResumedActivity: other/Home", state, subprocess.CalledProcessError(255, "dump"),
                     state, b"ok", xml.encode()]
        with tempfile.TemporaryDirectory() as temp, patch.object(td, "OUT", Path(temp)), \
                patch.object(td, "adb", side_effect=responses), patch.object(td.time, "sleep"), \
                patch.object(td, "screenshot") as shot:
            node = td.page(PACKAGE, "home", "search")["search"]
            self.assertEqual((33, 20), td.center(node))
            shot.assert_called_once_with("home")
        with self.assertRaises(ValueError):
            td.center(ET.fromstring('<node bounds="[5,0][5,10]"/>'))

    def test_crash_and_timeout_fail(self):
        with patch.object(td, "adb", return_value=b"mResumedActivity: CrashActivity"), \
                patch.object(td.time, "sleep"), self.assertRaisesRegex(RuntimeError, "CrashActivity"):
            td.page(PACKAGE, "home", "search")
        with patch.object(td.time, "monotonic", side_effect=[0, 13]), \
                self.assertRaisesRegex(RuntimeError, "超时"):
            td.page(PACKAGE, "home", "search")

    def test_install_failure_never_launches_app_and_keeps_logs(self):
        with tempfile.TemporaryDirectory() as temp, patch.object(td, "OUT", Path(temp)), \
                patch.object(subprocess, "Popen") as server, patch.object(subprocess, "run") as connect, \
                patch.object(td, "adb", side_effect=[b"30", b"Failure", b"device log"]) as adb, \
                patch.object(td, "screenshot") as shot:
            server.return_value.poll.return_value = None
            connect.return_value.stdout = b"connected to 127.0.0.1:5555"
            with self.assertRaisesRegex(RuntimeError, "覆盖安装失败"):
                td.check_device(PACKAGE)
            self.assertIn("--no-stats", server.call_args.args[0])
            self.assertNotIn("--net", server.call_args.args[0])
            self.assertEqual(("install", "-r", "/test.apk"), adb.call_args_list[1].args)
            shot.assert_called_once_with("failure")
            self.assertEqual(b"device log", (Path(temp) / "logcat.txt").read_bytes())
            server.return_value.terminate.assert_called_once()


class TestBuildEntry(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        (self.root / "scripts").mkdir()
        self.script = self.root / "scripts/build_arm64_debug_install.sh"
        shutil.copy(td.ROOT / "scripts" / self.script.name, self.script)
        self.apk = td.APK.relative_to(td.ROOT)
        (self.root / self.apk).parent.mkdir(parents=True)
        (self.root / self.apk).touch()
        self.fake("gradlew", """
echo "gradle $*" >> actions
if [[ "$1" = --status && ! -e ready ]]; then echo '  42 BUSY 9.5'; touch ready; fi
""")
        self.fake("sleep", 'echo "sleep $*" >> actions')
        self.fake("python3", 'echo "python3 $*" >> actions; exit 7')
        self.fake("adb", 'echo "adb $*" >> actions')

    def fake(self, name, body):
        target = self.root / name
        target.write_text("#!/bin/bash\n" + body + "\n")
        target.chmod(0o700)

    def invoke(self, *args):
        env = dict(os.environ, HOME=str(self.root), PATH=f"{self.root}:{os.environ['PATH']}")
        return subprocess.run(["bash", self.script, *args], env=env, cwd=self.root,
                              capture_output=True, timeout=5).returncode

    def test_local_build_waits_and_propagates_failure_without_remote_fallback(self):
        self.assertEqual(7, self.invoke("--tinydroid"))
        self.assertEqual(["gradle --status", "sleep 10", "gradle --status",
                          "gradle --no-daemon :app:assembleMobileArm64_v8aDebug",
                          f"python3 scripts/tinydroid_smoke.py --apk {self.apk}"],
                         (self.root / "actions").read_text().splitlines())

    def test_reject_incompatible_arguments_before_any_action(self):
        for args in (("--serial", "remote"), ("--adb", "other"), ("--flavor", "leanback"),
                     ("--abi", "armeabi-v7a"), ("--skip-check",), ("--unknown",)):
            with self.subTest(args=args):
                self.assertEqual(2, self.invoke("--tinydroid", *args))
        self.assertFalse((self.root / "actions").exists())

    def test_remote_install_remains_explicitly_targeted(self):
        (self.root / "ready").touch()
        self.assertEqual(0, self.invoke("--serial", "example:5555", "--adb", str(self.root / "adb")))
        actions = (self.root / "actions").read_text()
        self.assertIn(f"adb -s example:5555 install -r {self.apk}", actions)
        self.assertNotIn("tinydroid", actions)
