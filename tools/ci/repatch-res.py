#!/usr/bin/env python3
"""Re-applies the resource attributes our fork adds on top of upstream files.

Upstream writes literal percentages into `game_zoom_hint`, which aapt2 reads as
format arguments and refuses ("multiple substitutions specified in non-positional
format"). Every locale therefore carries `formatted="false"` in this fork. That is
the one place where we edit a file upstream owns, so a sync that touches it drops
the attribute and the build fails a few minutes later, far from the cause.

Run after merging upstream. `--check` only reports, and is what the assertions use.

    tools/ci/repatch-res.py            # fix in place
    tools/ci/repatch-res.py --check    # report, exit 1 when something is missing
"""
from __future__ import annotations

import argparse
import os
import re
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]

# name -> the attribute upstream drops. Add an entry when we patch another one.
RULES = {"game_zoom_hint": 'formatted="false"'}


def entries(text: str, name: str):
    """Yields (start, end, attrs) for every <string name="name" ...> start tag."""
    pattern = re.compile(r'<string name="%s"(?P<attrs>[^>]*)>' % re.escape(name))
    for match in pattern.finditer(text):
        yield match.start(0) + len('<string name="%s"' % name), match.end(0) - 1, match.group("attrs")


def resource_files(root: Path):
    return sorted(path for path in root.glob("values*/strings.xml") if path.is_file())


def fix(text: str, name: str, attribute: str):
    """Returns (new text, number of tags that gained the attribute, duplicates seen)."""
    tags = list(entries(text, name))
    duplicates = max(0, len(tags) - 1)
    added = 0
    # Replace from the end so earlier offsets stay valid.
    for _, end, attrs in reversed(tags):
        if attribute.split("=")[0] in attrs:
            continue
        text = text[:end] + " " + attribute + text[end:]
        added += 1
    return text, added, duplicates


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--check", action="store_true", help="report instead of writing")
    parser.add_argument("--res-dir", default=os.environ.get("RES_DIR", ""),
                        help="resource directory (default: app/src/main/res)")
    args = parser.parse_args(argv)

    root = Path(args.res_dir) if args.res_dir else REPO / "app/src/main/res"
    if not root.is_dir():
        print("repatch-res: no such resource directory: %s" % root, file=sys.stderr)
        return 2

    missing, duplicates, written = [], [], []
    for path in resource_files(root):
        text = path.read_text(encoding="utf-8")
        changed_any = False
        for name, attribute in RULES.items():
            new_text, added, dupes = fix(text, name, attribute)
            if dupes:
                duplicates.append("%s: %s defined %d times" % (path.relative_to(root), name, dupes + 1))
            if added:
                changed_any = True
                missing.append("%s: %s needs %s" % (path.relative_to(root), name, attribute))
                text = new_text
        if changed_any:
            written.append(path)
            if not args.check:
                path.write_text(text, encoding="utf-8")

    for line in missing:
        print(line)
    for line in duplicates:
        print(line, file=sys.stderr)

    if args.check:
        if missing:
            print("\n%d file(s) lost the attribute; run tools/ci/repatch-res.py" % len(written), file=sys.stderr)
            return 1
        print("ok: every patched string still carries its attribute (%d files scanned)" % len(resource_files(root)))
        return 0

    if written:
        print("repatch-res: added the attribute in %d file(s)" % len(written))
    else:
        print("repatch-res: nothing to do")
    return 1 if duplicates else 0


if __name__ == "__main__":
    sys.exit(main())
