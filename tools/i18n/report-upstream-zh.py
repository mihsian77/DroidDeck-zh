#!/usr/bin/env python3
"""同步上游后，报告上游本轮对词条做了什么，以及我们的中文文件最终落在什么状态。

为什么单独做一个：中文文件在冲突时保留我们的版本，上游的改动就这么没了；不冲突时
上游新增的行会直接并进来，可能是英文原文。两种情况 check-strings.py 都不看——它只查
重复、占位符和缺失，查不出「中文值等于英文值」。

旧版拿合并前的 HEAD（我们自己的树）当「上游旧版」，把 fork 与上游历年的译法差异
全算成本轮改动，每次都报几百条；同时上游只改英文、把新 key 加进 strings.xml 时，
中文侧看不出缺口。现在先取 HEAD 与 upstream/main 的共同祖先，只比较本轮上游的
zh-rCN 和英文 strings.xml 变化；上游只加英文 key 导致中文占位是英文的也算缺口。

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


def upstream_base(base, upstream):
    """合并前 HEAD 与上游的共同祖先，也就是上一轮同步到的上游位置。"""
    try:
        return subprocess.run(
            ["git", "merge-base", base, upstream],
            capture_output=True, text=True, check=True
        ).stdout.strip()
    except subprocess.CalledProcessError:
        return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", required=True,
                    help="合并前的 HEAD；用它和 upstream/main 的共同祖先取上游旧版词条")
    ap.add_argument("--upstream", default="upstream/main")
    a = ap.parse_args()

    base = upstream_base(a.base, a.upstream)
    if not base:
        print("找不到与上游的共同祖先，跳过")
        return

    old = read(base, ZH)
    new = read(a.upstream, ZH)
    old_en = read(base, EN)
    new_en = read(a.upstream, EN)
    if old is None or new is None:
        print("上游没有 values-zh-rCN/strings.xml，跳过")
        return

    ours = read_worktree(ZH)
    en = read_worktree(EN)

    added = sorted(set(new) - set(old))
    changed = sorted(k for k in old if k in new and old[k] != new[k])
    removed = sorted(set(old) - set(new))
    if old_en is not None and new_en is not None:
        en_added = sorted(set(new_en) - set(old_en))
        en_changed = sorted(k for k in old_en if k in new_en and old_en[k] != new_en[k])
    else:
        en_added, en_changed = [], []

    # 中文值等于英文值：上游写进来的英文原文，或 pick-up-new-strings.py 刚补的占位。
    # 只看本轮上游动过或新增的 key，避免把一直同值的品牌/缩写词条每天报一遍。
    touched = set(added) | set(changed) | set(en_added)
    untranslated = sorted(
        k for k in touched
        if k in en and ours.get(k) == en[k] and new.get(k) != en[k]
    )
    # 上游改了中文文案，我们还是旧译法
    kept_old = sorted(
        k for k in changed
        if k in en and k in ours and ours[k] == old[k] and ours[k] != new[k]
    )

    if not (added or changed or removed or en_added or en_changed or untranslated or kept_old):
        print("上游这批没动词条")
        return

    print("### 上游这批对词条做了什么")
    print()
    print(f"中文新增 {len(added)} 条 / 改文案 {len(changed)} 条 / 删除 {len(removed)} 条")
    if added:
        print()
        print("中文新增：" + "、".join(f"`{k}`" for k in added[:20]) + ("…" if len(added) > 20 else ""))
    if changed:
        print()
        print("中文文案变了：" + "、".join(f"`{k}`" for k in changed[:20]) + ("…" if len(changed) > 20 else ""))
    if removed:
        print()
        print("上游中文 strings.xml 删掉：" + "、".join(f"`{k}`" for k in removed[:20]) + ("…" if len(removed) > 20 else ""))
    if en_added:
        print()
        print(f"英文新增 {len(en_added)} 条：" + "、".join(f"`{k}`" for k in en_added[:20]) + ("…" if len(en_added) > 20 else ""))
    if en_changed:
        print()
        print(f"**上游改了已有英文文案，白名单保留旧文（{len(en_changed)} 条，需人工确认是否移植）**：")
        print()
        print("、".join(f"`{k}`" for k in en_changed[:30]))
    if untranslated:
        print()
        print(f"**中文值仍是英文原文（{len(untranslated)} 条，需补翻译）**：")
        print()
        print("、".join(f"`{k}`" for k in untranslated[:30]))
    if kept_old:
        print()
        print(f"**上游改了中文文案，我们还是旧译（{len(kept_old)} 条，需人工确认是否跟改）**：")
        print()
        print("、".join(f"`{k}`" for k in kept_old[:30]))
    print()
    print("处理方式：中文文案变了或删了词的，人工决定跟不跟；英文新增缺中文的按 `tools/i18n/pick-up-new-strings.py` 补完再翻；英文改文案被白名单挡住的，人工决定要不要移植。")


if __name__ == "__main__":
    sys.exit(main())
