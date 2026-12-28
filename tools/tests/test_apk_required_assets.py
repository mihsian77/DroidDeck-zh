import contextlib
import importlib.util
import io
import sys
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

REPO = Path(__file__).resolve().parents[2]


def load_checker():
    path = REPO / "tools/ci/check-apk-assets.py"
    spec = importlib.util.spec_from_file_location("check_apk_assets", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def write_apk(path, names):
    with ZipFile(path, "w") as apk:
        for name in names:
            apk.writestr(name, b"x")


class CheckApkAssetsTest(unittest.TestCase):
    def setUp(self):
        self.checker = load_checker()
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def run_checker(self, apk):
        stdout = io.StringIO()
        stderr = io.StringIO()
        old_argv = sys.argv
        try:
            sys.argv = ["check-apk-assets.py", str(apk)]
            with contextlib.redirect_stdout(stdout), contextlib.redirect_stderr(stderr):
                code = self.checker.main()
        finally:
            sys.argv = old_argv
        return code, stdout.getvalue() + stderr.getvalue()

    def test_required_assets_cover_session_and_ime(self):
        required = set(self.checker.REQUIRED)
        for name in (
            "assets/linuxfs/usr/local/share/droiddeck/ime-files.json",
            "assets/linuxfs/usr/local/lib/droiddeck-ime/ibus-engine-pinyin",
            "assets/linuxfs/usr/local/bin/droiddeck-session",
            "assets/linuxfs/libddsession.so",
            "lib/arm64-v8a/libproot-loader.so",
        ):
            self.assertIn(name, required)

    def test_complete_apk_passes(self):
        apk = self.root / "complete.apk"
        write_apk(apk, self.checker.REQUIRED)
        code, out = self.run_checker(apk)
        self.assertEqual(0, code, out)
        self.assertIn("APK runtime assets OK", out)

    def test_missing_ime_file_fails_with_actionable_path(self):
        apk = self.root / "missing.apk"
        missing = "assets/linuxfs/usr/local/share/droiddeck/ime-files.json"
        write_apk(apk, [name for name in self.checker.REQUIRED if name != missing])
        code, out = self.run_checker(apk)
        self.assertEqual(1, code)
        self.assertIn(f"::error::APK missing {missing}", out)

    def test_build_workflow_prepares_ime_and_checks_apk_assets(self):
        workflow = (REPO / ".github/workflows/build.yml").read_text(encoding="utf-8")
        self.assertIn("tools/ime/prepare.py", workflow)
        self.assertIn('tools/ci/check-apk-assets.py "$APK"', workflow)


if __name__ == "__main__":
    unittest.main()
