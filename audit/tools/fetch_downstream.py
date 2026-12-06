"""Clones the read-only downstream design-input repos used by ath_inventory.py at the commits pinned in A0.
Usage (from <Athenaeum>/audit/tools):  python fetch_downstream.py      -> ../../downstream/<name>"""
import os, subprocess
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "..") if os.path.basename(os.path.dirname(HERE)) == "audit" else os.path.join(HERE, "..")
PINS = [  # (folder, url, branch, commit)
    ("artisan-worktables-1.12", "https://github.com/codetaylor/artisan-worktables-1.12.git", "master", "01e0c7e"),
    ("artisan-worktables-1.16", "https://github.com/codetaylor/artisan-worktables-1.16.git", "master", "7806063"),
    ("artisan-workstumps-1.12", "https://github.com/codetaylor/artisan-workstumps-1.12.git", "master", "2305a80"),
    ("artisan-automation-1.12", "https://github.com/codetaylor/artisan-automation-1.12.git", "master", "7ae073b"),
    ("watercan-1.12", "https://github.com/codetaylor/watercan.git", "master/1.12", "c43f830"),
    ("advancedmortars", "https://github.com/codetaylor/advancedmortars.git", "master", "b106f3d"),
]
os.makedirs(os.path.join(ROOT, "downstream"), exist_ok=True)
for name, url, branch, commit in PINS:
    dest = os.path.join(ROOT, "downstream", name)
    if not os.path.isdir(dest):
        subprocess.run(["git", "clone", "-q", "-b", branch, url, dest], check=True)
    subprocess.run(["git", "-C", dest, "checkout", "-q", commit], check=True)
    print("ok", name, commit)
