from pathlib import Path
import subprocess
import unittest

REPO = Path(__file__).resolve().parents[2]
HELPER = REPO / "tools/linuxfs/overlay/usr/local/lib/droiddeck/cli-i18n.sh"
BIN = REPO / "tools/linuxfs/overlay/usr/local/bin"


def run(args, lang):
    env = {"LANG": lang, "PATH": "/usr/bin:/bin"}
    return subprocess.run(args, capture_output=True, text=True, env=env)


class CliI18nTest(unittest.TestCase):
    def test_helper_switches_on_chinese_locale(self):
        zh = subprocess.check_output(
            ["bash", "-c", f'. "{HELPER}"; dd_t key "english" "中文"'], text=True,
            env={"LANG": "zh_CN.UTF-8", "PATH": "/usr/bin:/bin"},
        )
        en = subprocess.check_output(
            ["bash", "-c", f'. "{HELPER}"; dd_t key "english" "中文"'], text=True,
            env={"LANG": "en_US.UTF-8", "PATH": "/usr/bin:/bin"},
        )
        self.assertEqual("中文", zh)
        self.assertEqual("english", en)

    def test_user_visible_scripts_source_shared_helper(self):
        for name in ("droiddeck-appimage-exec", "droiddeck-appimage-run", "droiddeck-curseforge", "droiddeck-emulators"):
            text = (BIN / name).read_text(encoding="utf-8")
            self.assertIn("/usr/local/lib/droiddeck/cli-i18n.sh", text, name)

    def test_usage_is_localized_when_helper_is_present(self):
        script = BIN / "droiddeck-emulators"
        path = "/tmp/droiddeck-cli-i18n-test-" + str(id(self))
        # 容器内路径在宿主上不存在时用 bash 函数替换：直接加载真实 helper 后调用同一入口逻辑。
        code = f'. "{HELPER}"; dd_t usage "usage: droiddeck-emulators install" "用法：droiddeck-emulators install"'
        zh = subprocess.check_output(["bash", "-c", code], text=True, env={"LANG": "zh_CN.UTF-8"})
        en = subprocess.check_output(["bash", "-c", code], text=True, env={"LANG": "en_US.UTF-8"})
        self.assertEqual("用法：droiddeck-emulators install", zh)
        self.assertEqual("usage: droiddeck-emulators install", en)
        self.assertIn("dd_t usage", script.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
