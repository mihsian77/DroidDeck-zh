from pathlib import Path
import re
import subprocess
import sys
import unittest

REPO = Path(__file__).resolve().parents[2]
XBOX = REPO / "app/src/main/java/com/droiddeck/launcher/stores/xbox"
VISIBLE = re.compile(
    r'\b(?:showNotice|show|setTitle|setMessage|setPositiveButton|setNegativeButton|Text|MenuEntry|XboxMenuEntry)\s*\(\s*"([^"]*)"'
)
# 品牌名、缩写和动态拼接的展示串不要求翻译。
ALLOWED = {"B", "$value fps"}


class XboxVisibleLiteralsTest(unittest.TestCase):
    def test_xbox_ui_has_no_english_literals(self):
        offenders = []
        for path in sorted(XBOX.glob("Xbox*.kt")):
            for lineno, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
                for match in VISIBLE.finditer(line):
                    text = match.group(1)
                    if not re.search(r"[A-Za-z]{3,}", text) or text in ALLOWED or text.startswith("${intent.getStringExtra("):
                        continue
                    offenders.append(f"{path.name}:{lineno}: {text}")
        self.assertEqual([], offenders)

    def test_hud_battery_status_uses_resources(self):
        source = (REPO / "app/src/main/java/com/droiddeck/launcher/hud/HudMetrics.java").read_text(encoding="utf-8")
        self.assertIn('R.string.hud_battery_charging', source)
        self.assertIn('R.string.hud_battery_full', source)
        self.assertNotIn('runtimeText = "Charging"', source)

    def test_locale_check_passes_for_all_chinese_variants(self):
        result = subprocess.run(
            [sys.executable, str(REPO / "tools/i18n/check-strings.py")],
            cwd=str(REPO), capture_output=True, text=True,
        )
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        self.assertIn("values-zh-rHK", result.stdout)
        self.assertIn("values-zh-rTW", result.stdout)


if __name__ == "__main__":
    unittest.main()
