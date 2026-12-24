import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]


def entries(rel):
    values = []
    for raw in (REPO / rel).read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if line and not line.startswith("#"):
            values.append(line)
    return values


class SyncPolicyTest(unittest.TestCase):
    def test_protected_and_whitelist_are_disjoint(self):
        protected = set(entries("tools/ci/fork-protected.txt"))
        whitelist = set(entries("tools/ci/fork-whitelist.txt"))
        self.assertTrue(protected)
        self.assertEqual(set(), protected & whitelist)

    def test_protected_files_exist(self):
        for rel in entries("tools/ci/fork-protected.txt"):
            self.assertTrue((REPO / rel).is_file(), rel)

    def test_docs_allowlist_entries_exist(self):
        allowlist = entries("tools/ci/docs-allowlist.txt")
        self.assertEqual(4, len(allowlist), allowlist)
        for rel in allowlist:
            self.assertTrue((REPO / rel).is_file(), rel)

    def test_sync_workflow_uses_docs_policy_and_protected_list(self):
        workflow = (REPO / ".github/workflows/sync-upstream.yml").read_text(encoding="utf-8")
        self.assertIn("tools/ci/fork-protected.txt", workflow)
        self.assertIn("check-docs-policy.py --prune-unlisted", workflow)
        self.assertIn("/tmp/protected-conflicts.txt", workflow)
        self.assertIn("共享文件冲突，已停止自动同步", workflow)

    def test_fork_assertion_format_and_critical_subset(self):
        lines = entries("tools/ci/fork-assertions.txt")
        self.assertTrue(lines)
        for line in lines:
            self.assertEqual(2, line.count("|"), line)
        critical = [line for line in lines if line.startswith("!")]
        self.assertTrue(0 < len(critical) < len(lines))

    def test_fork_assertions_block_sync(self):
        workflow = (REPO / ".github/workflows/sync-upstream.yml").read_text(encoding="utf-8")
        start = workflow.index("Check fork features survived")
        block = workflow[start: workflow.index("Check upstream session tools survived", start)]
        self.assertIn("exit 1", block)
        self.assertIn("::error::", block)
        self.assertIn("critical", block)

    def test_build_workflow_runs_docs_policy(self):
        workflow = (REPO / ".github/workflows/build.yml").read_text(encoding="utf-8")
        self.assertIn("Check docs policy", workflow)
        self.assertIn("python3 tools/ci/check-docs-policy.py", workflow)


if __name__ == "__main__":
    unittest.main()