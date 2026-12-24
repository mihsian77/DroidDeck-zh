import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
SCRIPT = REPO / "tools/ci/check-docs-policy.py"
ALLOW = "docs/development/a.md\ndocs/development/nested/b.md\n"


def write(root, rel, body):
    path = root / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(body, encoding="utf-8")


class DocsPolicyTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        write(self.root, "tools/ci/docs-allowlist.txt", "# comment\n\n" + ALLOW)
        write(self.root, "docs/development/a.md", "technical notes\n")
        write(self.root, "docs/development/nested/b.md", "nested notes\n")
        write(self.root, "README.md", "readme\n")

    def run_check(self, *extra):
        proc = subprocess.run(
            [sys.executable, str(SCRIPT), "--root", str(self.root), *extra],
            capture_output=True,
            text=True,
        )
        return proc.returncode, proc.stdout + proc.stderr

    def test_allowed_docs_pass(self):
        code, out = self.run_check()
        self.assertEqual(0, code, out)
        self.assertIn("文档策略检查通过", out)

    def test_unlisted_development_doc_fails(self):
        write(self.root, "docs/development/stray.md", "temp\n")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("docs/development/stray.md", out)

    def test_prune_removes_unlisted_doc_and_passes(self):
        write(self.root, "docs/development/stray.md", "temp\n")
        code, out = self.run_check("--prune-unlisted")
        self.assertEqual(0, code, out)
        self.assertFalse((self.root / "docs/development/stray.md").exists())
        self.assertTrue((self.root / "docs/development/a.md").exists())
        self.assertIn("删除未准入文档", out)

    def test_process_word_in_docs_fails(self):
        forbidden = "D-" + "123" + " 和 " + "台" + "账"
        write(self.root, "docs/guide.md", "写了 " + forbidden + "\n")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("内部过程用词", out)

    def test_local_path_in_docs_fails(self):
        write(self.root, "docs/guide.md", "see /home/alice/project\n")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("本机绝对路径", out)

    def test_windows_local_path_fails(self):
        write(self.root, "docs/guide.md", r"copy from C:\Users\alice\project" + "\n")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("本机绝对路径", out)

    def test_missing_allowlist_fails(self):
        (self.root / "tools/ci/docs-allowlist.txt").unlink()
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("缺少文档准入清单", out)


if __name__ == "__main__":
    unittest.main()