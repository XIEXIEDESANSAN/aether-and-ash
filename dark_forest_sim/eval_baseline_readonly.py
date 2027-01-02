#!/usr/bin/env python3
"""
Task 13: Read-only offline baseline reproduction script.
Reproduces 小G's 20-map x 3-seed (80000, 80001, 80002) = 19,200 action count audit
on dark_forest_policy_mc.json and built-in dark_forest_policy.json without modifying any files.
"""
from __future__ import annotations

import hashlib
import json
import pathlib
import sys

SCRIPT_DIR = pathlib.Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent
sys.path.insert(0, str(SCRIPT_DIR))

from env import ACTIONS, DarkForestWorld
from train_es import TinyMLP, load_mc_map_profiles


def eval_policy(policy_path: pathlib.Path, profiles):
    raw = policy_path.read_bytes()
    sha = hashlib.sha256(raw).hexdigest()[:16]
    net = TinyMLP(weights=json.loads(raw.decode("utf-8")))
    action_counts = [0] * len(ACTIONS)
    survivals = 0
    total_slots = 0
    for _, w_size, richness in profiles:
        for seed in (80000, 80001, 80002):
            world = DarkForestWorld(world_size=w_size, resource_richness=richness, num_factions=4, seed=seed)
            done = False
            while not done:
                acts = {}
                for fid in range(4):
                    if world.factions[fid].alive:
                        a = net.act(world.get_observation(fid))
                        acts[fid] = a
                        action_counts[a] += 1
                done = world.step(acts)
            for f in world.factions:
                total_slots += 1
                if f.alive:
                    survivals += 1
    print(f"\n=== {policy_path.name} (bytes={len(raw)}, sha256={sha}) ===")
    print(f"Total decisions: {sum(action_counts)} | Survival rate: {survivals}/{total_slots} ({survivals*100.0/max(1,total_slots):.1f}%)")
    for idx, name in enumerate(ACTIONS):
        print(f"  [{idx}] {name:18s}: {action_counts[idx]}")


def main() -> int:
    maps_dir = SCRIPT_DIR / "generated_maps"
    profiles = load_mc_map_profiles(str(maps_dir))
    unique_params = len({(w, r) for _, w, r in profiles})
    print(f"Loaded {len(profiles)} maps from {maps_dir} (unique (size, richness) pairs = {unique_params})")
    for p in (
        REPO_ROOT / "dark_forest_policy_mc.json",
        REPO_ROOT / "relic-ruin" / "src" / "main" / "resources" / "data" / "relic_ruin" / "ai" / "dark_forest_policy.json",
    ):
        if p.is_file():
            eval_policy(p, profiles)
        else:
            print(f"[SKIP] Missing {p}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
