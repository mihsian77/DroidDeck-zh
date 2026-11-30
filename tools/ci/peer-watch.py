#!/usr/bin/env python3
"""Compares the peers we track against what GitHub reports right now.

The daily check is supposed to spend nothing on the comparison and only wake a
model when something moved. Doing that by hand each morning drifts: one repo gets
half-checked, a fork nobody updated gets reported as news. This script asks the
API for each repo's head SHA, star count and archived flag, diffs against the
recorded baseline and says which of them moved. Two requests per repo, no model.

    tools/ci/peer-watch.py                  # report, exit 1 when something moved
    tools/ci/peer-watch.py --update         # fold the current state into the baseline
    tools/ci/peer-watch.py --forks Droid-Deck/DroidDeck --since-days 14

A fork scan is separate because it answers a different question: not "did a repo
we watch change", but "did someone we never listed start shipping". Candidates
still need a human look — the heuristics only decide what is worth listing.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import urllib.error
import urllib.request
from datetime import datetime, timedelta, timezone
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
BASELINE = REPO / "tools/ci/peers.json"
API = "https://api.github.com"


def token() -> str | None:
    """Token from the environment, else the one this checkout already pushes with."""
    if os.environ.get("GITHUB_TOKEN"):
        return os.environ["GITHUB_TOKEN"]
    try:
        url = subprocess.run(["git", "-C", str(REPO), "remote", "get-url", "origin"],
                             capture_output=True, text=True, check=True).stdout
    except (subprocess.CalledProcessError, FileNotFoundError):
        return None
    match = re.match(r"https://[^@/]+:([^@]+)@", url)
    return match.group(1) if match else None


def get(path: str):
    request = urllib.request.Request(API + path, headers={"Accept": "application/vnd.github+json"})
    auth = token()
    if auth:
        request.add_header("Authorization", f"token {auth}")
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def snapshot(repo: dict, sha: str) -> dict:
    return {
        "sha": sha,
        "pushed_at": repo.get("pushed_at"),
        "stars": repo.get("stargazers_count"),
        "archived": bool(repo.get("archived")),
    }


def read_baseline(path: Path) -> dict:
    if not path.exists():
        return {"checked": None, "repos": {}}
    data = json.loads(path.read_text(encoding="utf-8"))
    data.setdefault("repos", {})
    return data


def changes_for(name: str, old: dict, new: dict) -> tuple[list[str], list[str]]:
    """Splits what moved into real movement and colour.

    Only a new head SHA or an archived flip means the repo is not where we left
    it. `pushed_at` moves for ref-only pushes too, so it rides along as a note
    instead of waking anyone up.
    """
    moved, notes = [], []
    if old.get("archived") != new["archived"]:
        moved.append(f"{name}: archived {old.get('archived')} -> {new['archived']}")
    if old.get("sha") != new["sha"]:
        moved.append(f"{name}: head {str(old.get('sha'))[:9]} -> {new['sha'][:9]}")
    stars = (new.get("stars") or 0) - (old.get("stars") or 0)
    if stars:
        notes.append(f"{name}: stars {old.get('stars')} -> {new['stars']}")
    if old.get("pushed_at") != new["pushed_at"]:
        notes.append(f"{name}: pushed_at {old.get('pushed_at')} -> {new['pushed_at']}")
    return moved, notes


def fork_candidates(forks: list[dict], known: set[str], since: datetime, min_stars: int) -> list[dict]:
    """Forks that pushed recently, carry a star or two, and nobody has listed yet."""
    out = []
    for fork in forks:
        name = fork.get("full_name") or ""
        if name in known or fork.get("archived"):
            continue
        if (fork.get("stargazers_count") or 0) < min_stars:
            continue
        pushed = fork.get("pushed_at")
        if not pushed:
            continue
        if datetime.fromisoformat(pushed.replace("Z", "+00:00")) < since:
            continue
        out.append({"name": name, "stars": fork.get("stargazers_count"), "pushed_at": pushed,
                    "description": (fork.get("description") or "")[:80]})
    return out


def head_sha(name: str) -> str:
    return get(f"/repos/{name}/commits?per_page=1")[0]["sha"]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--baseline", type=Path, default=BASELINE)
    parser.add_argument("--update", action="store_true", help="write the current state back")
    parser.add_argument("--forks", help="owner/repo to scan its fork list")
    parser.add_argument("--since-days", type=int, default=14)
    parser.add_argument("--min-stars", type=int, default=10)
    args = parser.parse_args()

    baseline = read_baseline(args.baseline)
    repos = baseline["repos"]

    if args.forks:
        forks = get(f"/repos/{args.forks}/forks?sort=newest&per_page=100")
        since = datetime.now(timezone.utc) - timedelta(days=args.since_days)
        found = fork_candidates(forks, set(repos), since, args.min_stars)
        for item in found:
            print(f"CANDIDATE {item['name']} stars={item['stars']} pushed={item['pushed_at']}"
                  f" {item['description']}")
        if not found:
            print("no new forks worth listing")
        return 1 if found else 0

    moved, failed, notes = [], [], []
    fresh = dict(repos)
    for name, old in repos.items():
        try:
            new = snapshot(get(f"/repos/{name}"), head_sha(name))
        except (urllib.error.URLError, urllib.error.HTTPError, KeyError, IndexError) as error:
            failed.append(f"{name}: {error}")
            continue
        pair = changes_for(name, old, new)
        moved += pair[0]
        notes += pair[1]
        fresh[name] = new

    for line in moved:
        print(f"CHANGED {line}")
    for line in notes:
        print(f"NOTE    {line}")
    for line in failed:
        print(f"FAILED  {line}")
    if not moved and not failed:
        print(f"no head movement across {len(repos)} repos")

    if args.update and not failed:
        fresh_all = {"checked": datetime.now(timezone.utc).strftime("%Y-%m-%d"), "repos": fresh}
        args.baseline.write_text(json.dumps(fresh_all, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(f"baseline updated: {args.baseline}")

    return 2 if failed else (1 if moved else 0)


if __name__ == "__main__":
    sys.exit(main())
