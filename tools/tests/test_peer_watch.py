import importlib.util
import unittest
from datetime import datetime, timedelta, timezone
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
SCRIPT = REPO / "tools/ci/peer-watch.py"


def load():
    spec = importlib.util.spec_from_file_location("peer_watch", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


peer_watch = load()
SHA_A = "a" * 40
SHA_B = "b" * 40


def repo(stars=100, archived=False, pushed="2026-11-29T10:00:00Z"):
    return {"stargazers_count": stars, "archived": archived, "pushed_at": pushed}


class SnapshotTest(unittest.TestCase):
    def test_reads_the_four_fields_we_diff(self):
        snap = peer_watch.snapshot(repo(stars=22641), SHA_A)
        self.assertEqual(snap, {"sha": SHA_A, "pushed_at": "2026-11-29T10:00:00Z",
                                "stars": 22641, "archived": False})


class ChangesTest(unittest.TestCase):
    def old(self, **kwargs):
        return peer_watch.snapshot(repo(), SHA_A) | kwargs

    def test_identical_state_is_quiet(self):
        old = self.old()
        self.assertEqual(peer_watch.changes_for("x/y", old, old), ([], []))

    def test_new_head_counts_as_movement(self):
        moved, notes = peer_watch.changes_for("x/y", self.old(), self.old(sha=SHA_B))
        self.assertEqual(len(moved), 1)
        self.assertIn("head", moved[0])
        self.assertEqual(notes, [])

    def test_archived_flip_counts_as_movement(self):
        moved, _ = peer_watch.changes_for("x/y", self.old(), self.old(archived=True))
        self.assertIn("archived False -> True", moved[0])

    def test_ref_only_push_is_a_note_not_movement(self):
        new = self.old(pushed_at="2026-11-30T09:00:00Z")
        moved, notes = peer_watch.changes_for("x/y", self.old(), new)
        self.assertEqual(moved, [])
        self.assertEqual(len(notes), 1)

    def test_star_drift_is_a_note_not_movement(self):
        moved, notes = peer_watch.changes_for("x/y", self.old(), self.old(stars=23000))
        self.assertEqual(moved, [])
        self.assertIn("stars 100 -> 23000", notes[0])


class ForkCandidatesTest(unittest.TestCase):
    def since(self):
        return datetime.now(timezone.utc) - timedelta(days=14)

    def fork(self, name, stars=20, pushed=None):
        pushed = pushed or datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")
        return {"full_name": name, "stargazers_count": stars, "pushed_at": pushed,
                "archived": False, "description": "droiddeck fork"}

    def test_recent_starred_fork_is_a_candidate(self):
        found = peer_watch.fork_candidates([self.fork("new/thing")], set(), self.since(), 10)
        self.assertEqual([item["name"] for item in found], ["new/thing"])

    def test_known_fork_is_skipped(self):
        found = peer_watch.fork_candidates([self.fork("known/thing")], {"known/thing"}, self.since(), 10)
        self.assertEqual(found, [])

    def test_stale_push_is_skipped(self):
        stale = self.fork("old/thing", pushed="2026-10-01T00:00:00Z")
        self.assertEqual(peer_watch.fork_candidates([stale], set(), self.since(), 10), [])

    def test_unstarred_mirror_is_skipped(self):
        found = peer_watch.fork_candidates([self.fork("mirror/x", stars=0)], set(), self.since(), 10)
        self.assertEqual(found, [])


if __name__ == "__main__":
    unittest.main()
