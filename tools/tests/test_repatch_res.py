import os
from pathlib import Path
import subprocess
import tempfile
import unittest

REPO = Path(__file__).resolve().parents[2]
SCRIPT = REPO / "tools/ci/repatch-res.py"

HEADER = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n{body}\n</resources>\n'
PLAIN = '    <string name="game_zoom_hint">100%에서 300%까지</string>'
PATCHED = '    <string name="game_zoom_hint" formatted="false">100%에서 300%까지</string>'


def run(root, *args):
    env = dict(os.environ, RES_DIR=str(root))
    proc = subprocess.run(["python3", str(SCRIPT), *args], capture_output=True, text=True, env=env,
                          cwd=str(REPO))
    return proc.returncode, proc.stdout + proc.stderr


class RepatchResTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)

    def write(self, rel, body):
        path = self.root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(HEADER.format(body=body), encoding="utf-8")
        return path

    def test_clean_tree_passes_check(self):
        self.write("values-ko/strings.xml", PATCHED)
        code, out = run(self.root, "--check")
        self.assertEqual(0, code, out)

    def test_lost_attribute_is_reported_then_restored(self):
        path = self.write("values-ko/strings.xml", PLAIN)
        code, out = run(self.root, "--check")
        self.assertEqual(1, code)
        self.assertIn("game_zoom_hint needs", out)

        code, out = run(self.root)
        self.assertEqual(0, code, out)
        self.assertIn('formatted="false"', path.read_text(encoding="utf-8"))

        # Fixing twice must not stack a second attribute.
        run(self.root)
        self.assertEqual(1, path.read_text(encoding="utf-8").count('formatted="false"'))
        self.assertEqual(0, run(self.root, "--check")[0])

    def test_check_does_not_write(self):
        path = self.write("values-fr/strings.xml", PLAIN)
        before = path.read_text(encoding="utf-8")
        run(self.root, "--check")
        self.assertEqual(before, path.read_text(encoding="utf-8"))

    def test_untouched_locales_stay_untouched(self):
        clean = self.write("values-de/strings.xml", '<string name="unrelated">nothing here</string>')
        before = clean.read_text(encoding="utf-8")
        self.write("values-ko/strings.xml", PLAIN)
        run(self.root)
        self.assertEqual(before, clean.read_text(encoding="utf-8"))

    def test_missing_directory_is_an_error(self):
        code, _ = run(self.root / "nope", "--check")
        self.assertEqual(2, code)


if __name__ == "__main__":
    unittest.main()
