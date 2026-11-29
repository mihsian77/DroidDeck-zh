import os
from pathlib import Path
import subprocess
import tempfile
import unittest

REPO = Path(__file__).resolve().parents[2]
SCRIPT = REPO / "tools/ci/check-resources.sh"

HEADER = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n{body}\n</resources>\n'


def run(res_dir):
    """Runs the checker against a throwaway resource tree; returns (code, output)."""
    env = dict(os.environ, RES_DIR=str(res_dir))
    proc = subprocess.run([str(SCRIPT)], capture_output=True, text=True, env=env, cwd=str(REPO))
    return proc.returncode, proc.stdout + proc.stderr


class CheckResourcesTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        # Exit code 2 means no aapt2 on this machine: nothing to verify here.
        (self.root / "values").mkdir()
        (self.root / "values/strings.xml").write_text(HEADER.format(body='    <string name="ok">fine</string>'),
                                                      encoding="utf-8")
        code, _ = run(self.root)
        if code == 2:
            self.skipTest("no aapt2 available")

    def write(self, rel, body):
        path = self.root / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(HEADER.format(body=body), encoding="utf-8")

    def test_clean_resources_pass(self):
        code, out = run(self.root)
        self.assertEqual(0, code, out)
        self.assertIn("ok:", out)

    def test_unescaped_apostrophe_fails(self):
        # The shape that broke a real build: an English string reading "Couldn't".
        self.write("values/strings.xml", '    <string name="probe">Couldn\'t hand it over</string>')
        code, out = run(self.root)
        self.assertEqual(1, code)
        self.assertIn("unescaped apostrophe", out)

    def test_literal_percent_without_formatted_fails(self):
        # aapt2 reads two bare % as non-positional format arguments once the text
        # around them is not plain ASCII; this is what made the Korean file fail.
        self.write("values-ko/strings.xml",
                   '    <string name="probe">100%에서 300%까지 조정합니다</string>')
        code, out = run(self.root)
        self.assertEqual(1, code)
        self.assertIn("non-positional", out)

    def test_formatted_false_clears_the_percent_error(self):
        self.write("values-ko/strings.xml",
                   '    <string name="probe" formatted="false">100%에서 300%까지 조정합니다</string>')
        code, out = run(self.root)
        self.assertEqual(0, code, out)

    def test_missing_resource_directory_is_not_a_failure(self):
        code, _ = run(self.root / "does-not-exist")
        self.assertEqual(2, code)


if __name__ == "__main__":
    unittest.main()
