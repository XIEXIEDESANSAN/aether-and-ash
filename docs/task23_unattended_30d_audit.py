"""
Task 23: Read-only 30-day unattended Ash Frontier simulation audit.
Uses frontier_java_v1.py (exact 1:1 mirror of Java FrontierSandboxState)
to measure resource pool depletion, per-faction resources/army/tech trajectories
over 30 simulation days under built-in vs MC candidate policies.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "dark_forest_sim"))

import frontier_java_v1 as fjv


def run_30d(policy_path: Path, label: str, enable_vein_regen: bool = False) -> dict:
    model = fjv.ActionMLP.from_json_file(policy_path)
    policies = [model, model, model, model]
    world = fjv.FrontierJavaWorld(max_world_resources=480.0)
    checkpoints = [0, 5, 10, 12, 15, 20, 24, 30]
    rows = []
    exhaust_day = None

    def snap(day: int) -> dict:
        return {
            "day": day,
            "world_left": round(world.world_resources_left, 2),
            "avg_res": round(sum(f.resources for f in world.factions) / 4.0, 2),
            "min_res": round(min(f.resources for f in world.factions), 2),
            "avg_army": round(sum(f.army for f in world.factions) / 4.0, 2),
            "min_army": round(min(f.army for f in world.factions), 2),
            "avg_tech": round(sum(f.tech for f in world.factions) / 4.0, 2),
        }

    rows.append(snap(0))
    for d in range(1, 31):
        if enable_vein_regen and d % 12 == 0 and world.world_resources_left < 60.0:
            world.world_resources_left = min(world.max_world_resources, world.world_resources_left + 40.0)
        world.step_day(policies=policies, mandates_active=[None, None, None, None])
        if exhaust_day is None and world.world_resources_left <= 0.01:
            exhaust_day = d
        if d in checkpoints:
            rows.append(snap(d))

    return {
        "label": label,
        "policy": str(policy_path.relative_to(ROOT)),
        "vein_regen": enable_vein_regen,
        "exhaust_day": exhaust_day,
        "snapshots": rows,
    }


def main() -> int:
    builtin = ROOT / "relic-ruin/src/main/resources/data/relic_ruin/ai/dark_forest_policy.json"
    mc_cand = ROOT / "dark_forest_policy_mc.json"

    results = [
        run_30d(builtin, "builtin_policy_no_regen", enable_vein_regen=False),
        run_30d(mc_cand, "mc_candidate_no_regen", enable_vein_regen=False),
        run_30d(mc_cand, "mc_candidate_with_12d_vein_regen", enable_vein_regen=True),
    ]
    for r in results:
        print(f"=== {r['label']} (exhaust_day={r['exhaust_day']}) ===")
        print(f"{'Day':>4} | {'WorldLeft':>9} | {'AvgRes':>7} | {'MinRes':>7} | {'AvgArmy':>7} | {'MinArmy':>7} | {'AvgTech':>7}")
        for s in r["snapshots"]:
            print(
                f"{s['day']:>4} | {s['world_left']:>9.2f} | {s['avg_res']:>7.2f} | "
                f"{s['min_res']:>7.2f} | {s['avg_army']:>7.2f} | {s['min_army']:>7.2f} | {s['avg_tech']:>7.2f}"
            )
        print()

    out_path = ROOT / "docs/task23_unattended_30d_report.json"
    out_path.write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Saved JSON report to {out_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
