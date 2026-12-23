#!/usr/bin/env python3
"""Reject an APK missing the files a guest install or session cannot start without."""

from pathlib import Path
from zipfile import ZipFile
import importlib.util
import sys

ROOT = Path(__file__).resolve().parents[2]

REQUIRED = [
    # Android 10+ can only execute the loader from the APK's native library directory.
    'lib/arm64-v8a/libproot-loader.so',
    'assets/linuxfs/libddsession.so',
    'assets/linuxfs/libddfastpath.so',
    'assets/linuxfs/libddnatv-hook.so',
    'assets/linuxfs/libddaudit.so',
    'assets/linuxfs/libfakeinput.so',
    'assets/linuxfs/libssbs.so',
    'assets/linuxfs/usr/share/drirc.d/00-droiddeck-mesa.conf',
    'assets/linuxfs/usr/local/share/droiddeck/ime-files.json',
    'assets/linuxfs/usr/local/lib/droiddeck-ime/ibus-engine-pinyin',
    'assets/linuxfs/usr/local/bin/droiddeck-session',
    'assets/linuxfs/usr/local/bin/droiddeck-proton-extra',
    'assets/linuxfs/usr/local/bin/gamescope',
    'assets/linuxfs/usr/local/lib/droiddeck/uruntime',
    'assets/linuxfs/usr/local/lib/droiddeck-pipewire.tzst',
    # Agent helpers staged into the runtime assets for the setup checklist.
    'assets/agent/ctl/droiddeck-scenario',
    'assets/agent/ctl/device_reservation.py',
    'assets/agent/ctl/AGENTS.md',
]


def mali_required():
    """Paths packed from the pinned Mali Xwayland archive; read from assets.py so a pin bump stays in sync."""
    path = ROOT / 'tools/mali-xwayland/assets.py'
    spec = importlib.util.spec_from_file_location('mali_xwayland_assets', path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return ['assets/' + name for name in sorted(module.MEMBERS)]


REQUIRED += mali_required()


def main():
    if len(sys.argv) != 2:
        print('usage: check-apk-assets.py <apk>', file=sys.stderr)
        return 2
    with ZipFile(Path(sys.argv[1])) as package:
        names = set(package.namelist())
    missing = [path for path in REQUIRED if path not in names]
    if missing:
        for path in missing:
            print(f'::error::APK missing {path}')
        return 1
    print(f'APK runtime assets OK ({len(REQUIRED)} checked)')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())