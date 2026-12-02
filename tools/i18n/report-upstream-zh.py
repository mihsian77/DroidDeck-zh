#!/usr/bin/env python3
"""同步上游后，报告上游对中文词条做了什么，以及我们的中文文件最终落在什么状态。

为什么单独做一个：中文文件不在白名单里，冲突时走 case 分支保留我们的版本，
上游的改动就这么没了，日志里只有一行 RESOLVED。不冲突时上游新增的行又会直接
并进来，可能是英文原文。两种情况 check-strings.py 都不看——它只查重复、占位符
和缺失，查不出「中文值等于英文值」。

输出到 stdout 的 Markdown 给 sync 的 run 摘要用，退出码恒为 0：只提醒，不阻断。

用法：
    python3 tools/i18n/report-upstream-zh.py --base <合并前 HEAD> [--upstream upstream/main]
"""
import argparse
import re
import subprocess
import sys

ZH = "app/src/main/res/values-zh-rCN/strings.xml"
EN = "app/src/main/res/values/strings.xml"
STRING_RE = re.compile(r'<string name="([^"]+)"(?:[^>]*)>(.*?)</string>', re.S)


def read(ref, path):
    try:
        text = subprocess.run(
            ["git", "show", f"{ref}:{path}"], capture_output=True, text=True, check=True
        ).stdout
    except subprocess.CalledProcessError:
        return None
    return dict(STRING_RE.findall(text))


def read_worktree(path):
    with open(path, encoding="utf-8") as f:
        return dict(STRING_RE.findall(f.read()))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", required=True, help="合并前的 HEAD，用来取上游旧版中文")
    ap.add_argument("--upstream", default="upstream/main")
    a = ap.parse_args()

    old = read(a.base, ZH)
    new = read(a.upstream, ZH)
    if old is None or new is None:
        print("上游没有 values-zh-rCN/strings.xml，跳过")
        return

    ours = read_worktree(ZH)
    en = read_worktree(EN)

    added = sorted(set(new) - set(old))
    changed = sorted(k for k in old if k in new and old[k] != new[k])
    removed = sorted(set(old) - set(new))

    untranslated = []  # 中文值等于英文值：上游写进来的英文原文
    kept_old = []      # 上游改了文案，我们还是旧译法
    for k in changed:
        if k not in en:
            continue
        if ours.get(k) == en[k] and new[k] != en[k]:
            untranslated.append(k)
        elif k in ours and ours[k] == old[k] and ours[k] != new[k]:
            kept_old.append(k)
    for k in added:
        if k in en and ours.get(k) == en[k]:
            untranslated.append(k)

    if not (added or changed or removed or untranslated):
        print("上游这批没动中文词条")
        return

    print("### 上游这批对中文词条做了什么")
    print()
    print(f"新增 {len(added)} 条 / 改文案 {len(changed)} 条 / 删除 {len(removed)} 条")
    if added:
        print()
        print("新增：" + "、".join(f"`{k}`" for k in added[:20]) + ("…" if len(added) > 20 else ""))
    if changed:
        print()
        print("文案变了：" + "、".join(f"`{k}`" for k in changed[:20]) + ("…" if len(changed) > 20 else ""))
    if removed:
        print()
        print("上游删掉：" + "、".join(f"`{k}`" for k in removed[:20]) + ("…" if len(removed) > 20 else ""))
    if untranslated:
        print()
        print(f"**中文值仍是英文原文（{len(untranslated)} 条，多为无冲突自动并入）**：")
        print()
        print("、".join(f"`{k}`" for k in untranslated[:30]))
    if kept_old:
        print()
        print(f"**上游改了文案，我们还是旧译（{len(kept_old)} 条，需人工确认是否跟改）**：")
        print()
        print("、".join(f"`{k}`" for k in kept_old[:30]))
    print()
    print("处理方式：文案变了或删了词的，人工决定跟不跟；新增的按 `tools/i18n/pick-up-new-strings.py` 补完再翻。")


if __name__ == "__main__":
    sys.exit(main())
