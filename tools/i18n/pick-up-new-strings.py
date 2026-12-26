#!/usr/bin/env python3
"""把上游新增的条目补进 values/strings.xml。

同步时只有 values/strings.xml 走白名单（保留我们自己的版本），上游新增的 key
会被整块挡掉。代码里一旦引用到这些 key，构建就会 Unresolved reference 失败；
aapt 还会因为重复定义报 duplicate。这个脚本从上游那份 strings.xml 里把缺的
条目原样追加进来，string 和 plurals 都算，保证构建不会因为缺 key 挂掉；
中文翻译随后补。

values/ 下的 gestures、input_strings 这些分文件不在白名单，同步时上游改动直接
合进来，不需要这里兜底。反过来，判断某个 key 有没有中文要扫 values-zh-rCN 下
所有分文件，只看 strings.xml 会把已经翻好的 key 误报成待翻译。

用法：
    python3 tools/i18n/pick-up-new-strings.py [--ref upstream/main] [--root .]

只读上游文件。新增的 key 追加进来；上游把 key 从 strings.xml 挪进分文件后
留在白名单那份里的旧条目要删掉，否则同一个 key 在合并树上定义两处，aapt 报
duplicate。删除只针对「分文件里已经有同名 key」的条目，其余本地 key 不动。

zh-rTW / zh-rHK 不在白名单，整份合入上游；本地早前手工补过的译文和上游新加的
同一条可能落在不同位置，合并后同一文件里留下两份同名定义，也在这里按文件去重。
"""

import argparse
import glob
import os
import re
import subprocess
import sys

# string 可能是 <string .../> 自闭合，也可能是成对的；plurals 一定成对且含 <item>。
ENTRY_RE = re.compile(
    r'<(string|plurals)\s+name="([^"]+)"[^>]*?(?:/>|>.*?</\1\s*>)', re.S
)
MARKER = "<!-- 同步时自动补入的上游新 key，未翻译，翻译后请挪进正文 -->"


def git_show(ref, path):
    return subprocess.check_output(["git", "show", f"{ref}:{path}"], text=True)


def upstream_zh_entries(ref):
    """Collect upstream zh-rCN string entries across strings.xml and split files."""
    names = subprocess.check_output(
        ["git", "ls-tree", "-r", "--name-only", ref, "app/src/main/res/values-zh-rCN"],
        text=True,
    ).splitlines()
    entries = {}
    for name in names:
        if not name.endswith(".xml"):
            continue
        for m in ENTRY_RE.finditer(git_show(ref, name)):
            entries.setdefault(m.group(2), m.group(0))
    return entries


def entry_inner(entry):
    """Return the XML body between the resource tags, or None for self-closing tags."""
    m = re.match(r'<(string|plurals)\s+name="([^"]+)"[^>]*?(/>|>(.*?)</\1\s*>)\s*$', entry.strip(), re.S)
    if not m:
        return None
    return m.group(4) if not m.group(3).endswith('/>') else ''


def replace_entry_body(text, key, new_inner):
    for m in ENTRY_RE.finditer(text):
        if m.group(2) != key:
            continue
        entry = m.group(0)
        if entry.rstrip().endswith('/>'):
            continue
        open_end = entry.find('>') + 1
        close_start = entry.rfind('</')
        updated = entry[:open_end] + new_inner + entry[close_start:]
        return text[:m.start()] + updated + text[m.end():], True
    return text, False


def sync_existing_zh(root, local_entries, upstream_zh):
    """Replace existing English placeholders with upstream's Chinese translation.

    Brand names and placeholders legitimately stay identical in both locales, so only
    touch a local zh entry when it equals the English source and upstream zh actually
    differs from the English source.
    """
    zh_path = os.path.join(root, "app/src/main/res/values-zh-rCN/strings.xml")
    if not os.path.exists(zh_path):
        return []
    text = open(zh_path, encoding="utf-8").read()
    local_zh = {}
    for m in ENTRY_RE.finditer(text):
        local_zh.setdefault(m.group(2), m.group(0))
    replaced = []
    for key, zh_entry in local_zh.items():
        en_entry = local_entries.get(key)
        up_entry = upstream_zh.get(key)
        if not en_entry or not up_entry:
            continue
        zh_inner, en_inner, up_inner = entry_inner(zh_entry), entry_inner(en_entry), entry_inner(up_entry)
        if zh_inner is None or en_inner is None or up_inner is None:
            continue
        if (not up_inner.strip() or zh_inner.strip() != en_inner.strip()
                or up_inner.strip() == en_inner.strip()):
            continue
        text, changed = replace_entry_body(text, key, up_inner)
        if changed:
            replaced.append(key)
    if replaced:
        open(zh_path, "w", encoding="utf-8").write(text)
    return replaced


def local_keys(root):
    keys = set()
    for path in glob.glob(os.path.join(root, "app/src/main/res/values/*.xml")):
        keys |= set(re.findall(r'name="([^"]+)"', open(path, encoding="utf-8").read()))
    return keys


def zh_keys(root):
    keys = set()
    for path in glob.glob(os.path.join(root, "app/src/main/res/values-zh-rCN/*.xml")):
        keys |= set(re.findall(r'name="([^"]+)"', open(path, encoding="utf-8").read()))
    return keys


def render_entry(entry):
    """一条 entry 按 4 空格基准重排；plurals 的多行体保持可读。"""
    lines = [line.strip() for line in entry.strip().splitlines() if line.strip()]
    if len(lines) == 1:
        return "    " + lines[0]
    body = ["    " + lines[0]]
    body += ["        " + line for line in lines[1:-1]]
    body.append("    " + lines[-1])
    return "\n".join(body)


def append_entries(path, entries):
    text = open(path, encoding="utf-8").read()
    body = text.rstrip()
    if not body.endswith("</resources>"):
        raise SystemExit(f"{path} 结尾不是 </resources>，不敢动")
    head = body[: -len("</resources>")]
    block = "\n    " + MARKER + "\n"
    block += "".join(render_entry(e) + "\n" for e in entries)
    open(path, "w", encoding="utf-8").write(head + block + "</resources>\n")


def purge_migrated(path, siblings):
    """删掉已经迁到分文件里的 key，返回被删的 key 列表。

    上游从 12 月起陆续把词条从 strings.xml 拆进 input_library.xml、
    zerofg_framegen.xml 这类分文件。分文件不在白名单，同步时整份跟着上游走；
    strings.xml 在白名单里、我们这侧的旧条目还留着，合并树上同一个 key 就有了
    两处定义，aapt 在 merge 阶段直接报 duplicate。同步流水线 12-13、12-14
    连续两次红都是这个原因。

    以分文件为准：key 现在该待的地方是分文件，同名条目从 strings.xml 删掉。
    只有分文件里确实存在同名 key 时才删，本地独有的条目不碰。
    """
    if not os.path.exists(path):
        return []
    in_siblings = set()
    for other in siblings:
        in_siblings |= set(re.findall(r'name="([^"]+)"', open(other, encoding="utf-8").read()))
    if not in_siblings:
        return []

    text = open(path, encoding="utf-8").read()
    kept, last, removed = [], 0, []
    for m in ENTRY_RE.finditer(text):
        if m.group(2) not in in_siblings:
            continue
        # 整行删，避免留下缩进和空行
        start = text.rfind("\n", 0, m.start()) + 1
        end = text.find("\n", m.end())
        end = len(text) if end == -1 else end + 1
        kept.append(text[last:start])
        last = end
        removed.append(m.group(2))
    if not removed:
        return []

    kept.append(text[last:])
    new = re.sub(r"\n{3,}", "\n\n", "".join(kept))
    open(path, "w", encoding="utf-8").write(new)
    return removed


def split_files(root, values_dir, skip):
    """同一资源目录下除 strings.xml 之外的所有 xml。"""
    return [
        p for p in sorted(glob.glob(os.path.join(root, "app/src/main/res", values_dir, "*.xml")))
        if os.path.basename(p) != skip
    ]


def dedupe_same_file(path):
    """同一个资源文件里同名 key 出现多次时只留第一条，返回被删的 key 列表。

    zh-rTW、zh-rHK 不在白名单里，整份跟着上游合入。我们早前手工补过的译文
    如果上游后来也加了同一条，两边新增的位置不同，Git 自动合并会把两条都
    留下，aapt 与 check-strings 都报「定义了 2 次」。
    """
    if not os.path.exists(path):
        return []
    text = open(path, encoding="utf-8").read()
    seen, removed, spans = set(), [], []
    for m in ENTRY_RE.finditer(text):
        key = m.group(2)
        if key in seen:
            start = text.rfind("\n", 0, m.start()) + 1
            end = text.find("\n", m.end())
            end = len(text) if end == -1 else end + 1
            spans.append((start, end))
            removed.append(key)
        else:
            seen.add(key)
    if not removed:
        return []
    kept, last = [], 0
    for start, end in spans:
        kept.append(text[last:start])
        last = end
    kept.append(text[last:])
    new = re.sub(r"\n{3,}", "\n\n", "".join(kept))
    open(path, "w", encoding="utf-8").write(new)
    return removed


def purge_other_zh(root):
    """清理除 zh-rCN 以外中文 locale 的重复定义。

    zh-rTW / zh-rHK 不在白名单里，内容以合入后的上游文件为准：同一文件内
    重复的只留第一条，已迁到同目录分文件的旧条目从 strings.xml 删掉。
    """
    removed, touched = [], []
    for values_dir in sorted(glob.glob(os.path.join(root, "app/src/main/res/values-zh-*"))):
        locale = os.path.basename(values_dir)
        if locale == "values-zh-rCN":
            continue
        for path in sorted(glob.glob(os.path.join(values_dir, "*.xml"))):
            dupes = dedupe_same_file(path)
            if dupes:
                print(f"清理 {locale}/{os.path.basename(path)} 里重复定义的 key：{', '.join(sorted(set(dupes)))}")
                removed += dupes
                touched.append(path)
        strings = os.path.join(values_dir, "strings.xml")
        stale = purge_migrated(strings, split_files(root, locale, "strings.xml"))
        if stale:
            print(f"清理 {locale}/strings.xml 里已迁到分文件的残留 key：{', '.join(sorted(set(stale)))}")
            removed += stale
            touched.append(strings)
    # sync-upstream 的 git add 只点名英文与 zh-rCN 两个 strings.xml，这里改的是
    # 非白名单 locale，不自己 stage 会留在工作区，下一步 checkout main 直接失败。
    if touched and os.environ.get("GITHUB_ACTIONS") == "true":
        rel = [os.path.relpath(p, root) for p in dict.fromkeys(touched)]
        subprocess.run(["git", "-C", root, "add", "--"] + rel, check=True)
    return removed


def prune_orphan_zh(root, english_keys):
    """删除英文侧已经不存在的过期中文条目。

    上游删除或重命名词条时，英文声明如果无冲突会直接跟上游走，中文
    strings.xml 冲突时却整份保留 ours，旧 key 就留在中文侧，check-strings
    报「中文有、英文没有」。这里以合并后的英文资源为准清理孤儿条目。
    """
    removed = []
    for path in sorted(glob.glob(os.path.join(root, "app/src/main/res/values-zh-rCN/*.xml"))):
        with open(path, encoding="utf-8") as fh:
            text = fh.read()
        kept, last, spans = [], 0, []
        for m in ENTRY_RE.finditer(text):
            if m.group(2) in english_keys:
                continue
            start = text.rfind("\n", 0, m.start()) + 1
            end = text.find("\n", m.end())
            end = len(text) if end == -1 else end + 1
            spans.append((start, end))
            removed.append(m.group(2))
        if not spans:
            continue
        for start, end in spans:
            kept.append(text[last:start])
            last = end
        kept.append(text[last:])
        new = re.sub(r"\n{3,}", "\n\n", "".join(kept))
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(new)
    return removed


def zh_report(root):
    """列出英文源里有、zh-rCN 里没有的条目，带英文原文和建议落到的文件。

    合并上游之后要补中文时用这个：按文件对比（values/X.xml 对
    values-zh-rCN/X.xml），这样能说清该往哪个文件里写。上游有时把同一条
    中文放进另一个分文件（比如 input_command_zoom_* 的中文在
    values-zh-rCN/input_zoom_strings.xml，英文在 values/input_strings.xml），
    所以再按全目录的 zh key 兜一层：别的文件里已经有的，不算缺口。
    """
    everywhere = zh_keys(root)
    gaps, elsewhere = [], []
    for path in sorted(glob.glob(os.path.join(root, "app/src/main/res/values/*.xml"))):
        name = os.path.basename(path)
        zh_path = os.path.join(root, "app/src/main/res/values-zh-rCN", name)
        text = open(path, encoding="utf-8").read()
        if os.path.exists(zh_path):
            have = set(re.findall(r'name="([^"]+)"', open(zh_path, encoding="utf-8").read()))
            target = f"values-zh-rCN/{name}（已存在，追加）"
        else:
            have, target = set(), f"values-zh-rCN/{name}（整文件新建）"
        for m in re.finditer(r"<string\s+([^>]*?)>(.*?)</string>", text, re.S):
            attrs, body = m.group(1), m.group(2)
            if 'translatable="false"' in attrs:
                continue
            key = re.search(r'name="([^"]+)"', attrs)
            if not key:
                continue
            k = key.group(1)
            if k in have:
                continue
            if k in everywhere:
                elsewhere.append(k)
                continue
            gaps.append((target, k, " ".join(body.split())))
    return gaps, elsewhere


def fill_zh(root, entries, new_keys, upstream_zh=None):
    """补全 values-zh-rCN/strings.xml 的缺口。

    上游维护了 zh-rCN 译文时直接采用上游中文条目；上游也没翻的才按英文原文
    补入并标记待译。只补英文侧不动中文侧的话，check-strings 会一直报
    「英文有、中文没有」，同步流水线就卡死在这一步。

    返回 (已补, 已在其他分文件跳过, 暂用英文的 key, 采用上游中文的 key)。
    其他分文件里已有的 key 不能再写进 strings.xml，同名资源跨文件重复定义
    aapt 会直接报 duplicate。
    """
    zh_path = os.path.join(root, "app/src/main/res/values-zh-rCN/strings.xml")
    if not os.path.exists(zh_path):
        raise SystemExit(f"{zh_path} 不存在")

    siblings = split_files(root, "values-zh-rCN", "strings.xml")
    stale = purge_migrated(zh_path, siblings)
    if stale:
        print(f"清理 {len(stale)} 个已迁到中文分文件的残留 key：{', '.join(sorted(stale))}")

    have = set(re.findall(r'name="([^"]+)"', open(zh_path, encoding="utf-8").read()))
    other = set()
    for path in siblings:
        other |= set(re.findall(r'name="([^"]+)"', open(path, encoding="utf-8").read()))
    to_add = [k for k in new_keys if k not in have and k not in other]
    skipped = [k for k in new_keys if k in other]
    untranslated = []
    adopted = []
    chosen = []
    for k in to_add:
        up_entry = (upstream_zh or {}).get(k)
        en_entry = entries[k]
        translatable = not re.search(r'translatable\s*=\s*["\']false["\']', en_entry)
        up_inner = entry_inner(up_entry) if up_entry else None
        en_inner = entry_inner(en_entry)
        if (translatable and up_entry and up_inner and en_inner is not None
                and up_inner.strip() and up_inner.strip() != en_inner.strip()):
            chosen.append(up_entry)
            adopted.append(k)
        else:
            chosen.append(en_entry)
            if translatable:
                untranslated.append(k)
    if chosen:
        append_entries(zh_path, chosen)
    return to_add, skipped, untranslated, adopted


def repatch_resources(root):
    """Re-apply the fork's resource attributes that upstream locale strings overwrite."""
    script = os.path.join(root, "tools/ci/repatch-res.py")
    if not os.path.isfile(script):
        return
    subprocess.run([sys.executable, script, "--res-dir", os.path.join(root, "app/src/main/res")], check=False)
    if os.environ.get("GITHUB_ACTIONS") == "true":
        changed = subprocess.run(
            ["git", "-C", root, "diff", "--name-only", "--", "app/src/main/res"],
            capture_output=True, text=True, check=True).stdout.split()
        if changed:
            subprocess.run(["git", "-C", root, "add", "--"] + changed, check=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--ref", default="upstream/main")
    parser.add_argument("--root", default=".")
    parser.add_argument("--zh-report", action="store_true",
                        help="只列出待翻译的条目，不改任何文件")
    parser.add_argument("--fill-zh", action="store_true",
                        help="补全 values-zh-rCN/strings.xml：优先采用上游中文，缺译才用英文原文并输出待译清单")
    args = parser.parse_args()

    root = args.root
    if args.zh_report:
        gaps, elsewhere = zh_report(root)
        if elsewhere:
            print(f"已在其他分文件有中文，不用重翻：{', '.join(sorted(elsewhere))}")
        if not gaps:
            print("中文侧没有缺口")
            return 0
        print(f"待翻译 {len(gaps)} 条：")
        for target, key, source in gaps:
            print(f"{target}\t{key}\t{source}")
        return 0

    upstream = git_show(args.ref, "app/src/main/res/values/strings.xml")

    entries = {}
    for m in ENTRY_RE.finditer(upstream):
        entries.setdefault(m.group(2), m.group(0))

    # 英文侧同理：上游把 key 挪进 values/ 下的分文件后，strings.xml 那份旧条目
    # 留着就是重复定义。分文件不在白名单，内容以它为准。
    en_stale = purge_migrated(
        os.path.join(root, "app/src/main/res/values/strings.xml"),
        split_files(root, "values", "strings.xml"),
    )
    if en_stale:
        print(f"清理 {len(en_stale)} 个已迁到英文分文件的残留 key：{', '.join(sorted(en_stale))}")

    purge_other_zh(root)

    have = local_keys(root)
    missing = sorted(k for k in entries if k not in have)

    if missing:
        append_entries(os.path.join(root, "app/src/main/res/values/strings.xml"),
                       [entries[k] for k in missing])
        print(f"补入 {len(missing)} 个上游新 key（英文原文，未翻译）")
    else:
        print("上游没有新 key，英文侧不用补")

    if args.fill_zh:
        # 缺口按落地后的英文资源算，不看本轮新增了多少：英文侧上一轮已经补过、
        # 中文侧还没跟上的情况同样要补，否则自检照样红。分文件里的 key 也算进来，
        # 否则 values/input_*.xml 这类文件里新增的条目永远没人补，界面上一直是英文。
        local_entries = {}
        for path in sorted(glob.glob(os.path.join(root, "app/src/main/res/values/*.xml"))):
            text = open(path, encoding="utf-8").read()
            for m in ENTRY_RE.finditer(text):
                local_entries.setdefault(m.group(2), m.group(0))
        upstream_zh = upstream_zh_entries(args.ref)
        zh_gap = sorted(set(local_entries) - zh_keys(root))
        filled, skipped, untranslated, adopted = fill_zh(root, local_entries, zh_gap, upstream_zh)
        print(f"补入 {len(filled)} 个中文缺口（{len(adopted)} 条采用上游中文，"
              f"{len(untranslated)} 条待译，{len(filled) - len(adopted) - len(untranslated)} 条不可翻译）")
        if skipped:
            print(f"已在其他中文分文件、跳过不补：{', '.join(sorted(skipped))}")
        synced = sync_existing_zh(root, local_entries, upstream_zh)
        if synced:
            print(f"更新已有英文占位为上游中文 {len(synced)} 条：{', '.join(sorted(synced))}")
        pruned = prune_orphan_zh(root, set(local_entries))
        if pruned:
            print(f"清理 {len(pruned)} 个英文侧已删除的过期中文条目：{', '.join(sorted(pruned))}")
        if untranslated:
            print(f"::warning::其中 {len(untranslated)} 个还没有中文翻译，需要补 values-zh-rCN")
            for k in untranslated:
                print(f"  待翻译: {k}")
    repatch_resources(root)
    return 0


if __name__ == "__main__":
    sys.exit(main())
