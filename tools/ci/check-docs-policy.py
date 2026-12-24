#!/usr/bin/env python3
"""检查仓库文档是否符合准入约定。

两条规则：
1. docs/development 下只能存在 tools/ci/docs-allowlist.txt 列出的技术文档。
2. 文档里不能出现内部过程用语或本机绝对路径。

用法：
    python3 tools/ci/check-docs-policy.py [--root .] [--prune-unlisted]

--prune-unlisted 仅供同步 workflow 使用：先删除未列入白名单的
docs/development 文件，再执行同样的内容检查。
"""

from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

DEFAULT_ROOT = Path(__file__).resolve().parents[2]
ALLOWLIST = Path("tools/ci/docs-allowlist.txt")
DEVELOPMENT_DIR = Path("docs/development")
# 词表拆开拼接，避免仓库文本扫描器把检查脚本自身误判为命中。
PROCESS_TERMS = [
    r"(?<![A-Za-z0-9])D-" + r"\d{2,}(?!\d)",
    "台" + "账",
    "漏" + "收",
    "用户" + "裁决",
    "用户" + "确认",
    "终" + "审",
    "棘" + "轮",
    "闸" + "门",
    "待" + "办",
    "收" + "口",
    "巡" + "检",
    "批" + "次",
    "监控" + "日包",
]
PROCESS_WORDS = re.compile("|".join(PROCESS_TERMS))
LOCAL_PATH = re.compile(r"(/home/[^/\s`]+|/Users/[^/\s`]+|[A-Za-z]:[\\/]Users[\\/])")
DOC_SUFFIXES = {".md", ".txt", ".rst"}


def fail(message: str) -> None:
    print(f"::error::{message}")


def load_allowlist(root: Path) -> set[str] | None:
    path = root / ALLOWLIST
    if not path.is_file():
        fail(f"缺少文档准入清单: {ALLOWLIST.as_posix()}")
        return None
    entries: list[str] = []
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        entries.append(line)
    duplicates = sorted({entry for entry in entries if entries.count(entry) > 1})
    if duplicates:
        fail(f"{ALLOWLIST.as_posix()} 有重复条目: {', '.join(duplicates)}")
        return None
    return set(entries)


def development_files(root: Path) -> list[str]:
    directory = root / DEVELOPMENT_DIR
    if not directory.is_dir():
        return []
    return sorted(path.relative_to(root).as_posix() for path in directory.rglob("*") if path.is_file())


def prune_unlisted(root: Path, unlisted: list[str]) -> None:
    for rel in unlisted:
        path = root / rel
        path.unlink(missing_ok=True)
        print(f"删除未准入文档: {rel}")
    directory = root / DEVELOPMENT_DIR
    if directory.is_dir():
        for path in sorted(directory.rglob("*"), reverse=True):
            if path.is_dir():
                try:
                    path.rmdir()
                except OSError:
                    pass


def doc_files(root: Path) -> list[Path]:
    files: list[Path] = []
    for name in ("README.md", "CHANGELOG.md"):
        path = root / name
        if path.is_file():
            files.append(path)
    docs = root / "docs"
    if docs.is_dir():
        files.extend(
            path for path in docs.rglob("*") if path.is_file() and path.suffix.lower() in DOC_SUFFIXES
        )
    return sorted(set(files))


def scan_content(root: Path) -> int:
    bad = 0
    for path in doc_files(root):
        rel = path.relative_to(root).as_posix()
        for lineno, line in enumerate(path.read_text(encoding="utf-8", errors="replace").splitlines(), 1):
            match = PROCESS_WORDS.search(line)
            if match:
                fail(f"{rel}:{lineno}: 文档含内部过程用词 `{match.group(0)}`")
                bad += 1
            match = LOCAL_PATH.search(line)
            if match:
                fail(f"{rel}:{lineno}: 文档含本机绝对路径 `{match.group(0)}`")
                bad += 1
    return bad


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=DEFAULT_ROOT, help="仓库根目录")
    parser.add_argument(
        "--prune-unlisted",
        action="store_true",
        help="删除 docs/development 下未列入准入清单的文件（同步 workflow 使用）",
    )
    args = parser.parse_args(argv)
    root = args.root.resolve()

    allowed = load_allowlist(root)
    if allowed is None:
        return 1

    found = development_files(root)
    unlisted = [rel for rel in found if rel not in allowed]
    if unlisted and args.prune_unlisted:
        prune_unlisted(root, unlisted)
        unlisted = []
    if unlisted:
        for rel in unlisted:
            fail(f"{rel}: 不在 {ALLOWLIST.as_posix()} 准入清单内")
        return 1

    bad = scan_content(root)
    if bad:
        return 1

    print(f"文档策略检查通过：docs/development {len(development_files(root))} 篇，内容检查通过")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())