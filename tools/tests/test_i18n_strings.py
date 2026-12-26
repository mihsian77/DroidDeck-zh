import importlib.util
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]


def load_pick_up_module():
    path = REPO / "tools/i18n/pick-up-new-strings.py"
    spec = importlib.util.spec_from_file_location("pick_up_new_strings", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


class PruneOrphanZhTest(unittest.TestCase):
    def test_prunes_keys_removed_from_english(self):
        module = load_pick_up_module()
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            zh = root / "app/src/main/res/values-zh-rCN"
            zh.mkdir(parents=True)
            path = zh / "strings.xml"
            path.write_text(
                '<?xml version="1.0" encoding="utf-8"?>\n'
                '<resources>\n'
                '    <string name="keep">保留</string>\n'
                '    <string name="removed">已删除</string>\n'
                '    <plurals name="removed_plurals">\n'
                '        <item quantity="one">一条</item>\n'
                '    </plurals>\n'
                '    <string name="keep_self_closing" />\n'
                '</resources>\n',
                encoding="utf-8",
            )
            removed = module.prune_orphan_zh(
                str(root), {"keep", "keep_self_closing"}
            )
            self.assertEqual(["removed", "removed_plurals"], removed)
            text = path.read_text(encoding="utf-8")
            self.assertIn('name="keep"', text)
            self.assertIn('name="keep_self_closing"', text)
            self.assertNotIn("removed", text)

    def test_prunes_orphans_in_split_locale_files(self):
        module = load_pick_up_module()
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            zh = root / "app/src/main/res/values-zh-rCN"
            zh.mkdir(parents=True)
            split = zh / "extra.xml"
            original = '<resources>\n    <string name="orphan">孤儿</string>\n</resources>\n'
            split.write_text(original, encoding="utf-8")
            # 分文件也属于 zh-rCN 资源目录，孤儿条目同样需要清理
            removed = module.prune_orphan_zh(str(root), set())
            self.assertEqual(["orphan"], removed)
            self.assertNotIn("orphan", split.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()