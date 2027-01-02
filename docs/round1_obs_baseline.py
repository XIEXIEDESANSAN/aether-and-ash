"""
第一轮任务 02 & 03 辅助复现脚本：
1. 用同一 4 族固定局面打印 env.py 与 FrontierSandboxState.stepFaction 的 12 维输入对比；
2. 只读校验内置权重与根目录候选权重的 SHA-256、维度、动作顺序与有限值（绝不修改任何权重文件）。
"""
import hashlib
import json
import math
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "dark_forest_sim"))
from env import DarkForestWorld, ACTIONS

EXPECTED_ACTIONS = [
    "HIDE_SILENCE", "SCOUT_RECON", "EXPAND_MINE",
    "TECH_EXPLOSION", "DIPLOMACY_ALLY", "PREEMPTIVE_STRIKE",
]

def print_same_state_baseline():
    w = DarkForestWorld(world_size=24, resource_richness=1.0, num_factions=4, seed=1)
    w.day = 20
    w.world_resources_left = w.max_resources * 0.70
    # 0=Human, 1=Dwarf, 2=Elf, 3=Ash
    vals = [
        (3.0, 24.0, 60.0, 2.0, 0.30),
        (2.5, 26.0, 40.0, 2.2, 0.40),
        (2.5, 18.0, 45.0, 2.5, 0.60),
        (3.0, 30.0, 50.0, 1.6, 0.70),
    ]
    for i, (ter, arm, res, tec, exp) in enumerate(vals):
        f = w.factions[i]
        f.territory, f.army, f.resources, f.tech, f.exposure = ter, arm, res, tec, exp
        f.known_factions.clear()
    w.factions[0].relations = {1: 0.30, 2: 0.60, 3: -0.50}

    py_obs = w.get_observation(0)
    # Mirror FrontierSandboxState.stepFaction against primary rival (Ash = index 3)
    me, other = w.factions[0], w.factions[3]
    rel = w.factions[0].relations[3]
    java_obs = [
        min(1.0, me.territory / 12.0),
        min(1.0, me.army / 120.0),
        min(1.0, me.resources / 120.0),
        min(1.0, me.tech / 8.0),
        me.exposure,
        0.70,
        1.0 if other.exposure > 0.35 else 0.3,
        min(1.0, other.army / 120.0),
        min(1.0, other.tech / 8.0),
        rel,
        1.0 if rel >= 0.55 else 0.0,
        min(1.0, w.day / 90.0),
    ]
    print("=== SAME-STATE 12-DIM OBSERVATION BASELINE ===")
    for i in range(12):
        diff = java_obs[i] - py_obs[i]
        flag = "  <-- DIFF" if abs(diff) > 1e-6 else ""
        print(f"obs[{i:2d}] | env.py={py_obs[i]:7.4f} | Java={java_obs[i]:7.4f} | delta={diff:+7.4f}{flag}")

def validate_policy(path: pathlib.Path):
    if not path.exists():
        print(f"[MISSING] {path}")
        return
    raw = path.read_bytes()
    sha = hashlib.sha256(raw).hexdigest()[:16]
    data = json.loads(raw.decode("utf-8"))
    ok_actions = data.get("actions") == EXPECTED_ACTIONS
    w1, b1, w2, b2 = data.get("w1"), data.get("b1"), data.get("w2"), data.get("b2")
    ok_shape = (
        isinstance(w1, list) and len(w1) == 16 and all(len(r) == 12 for r in w1)
        and isinstance(b1, list) and len(b1) == 16
        and isinstance(w2, list) and len(w2) == 6 and all(len(r) == 16 for r in w2)
        and isinstance(b2, list) and len(b2) == 6
    )
    all_nums = []
    if ok_shape:
        all_nums = [v for r in w1 for v in r] + b1 + [v for r in w2 for v in r] + b2
    ok_finite = ok_shape and all(isinstance(v, (int, float)) and math.isfinite(v) for v in all_nums)
    print(f"[POLICY] {path.relative_to(ROOT)} | bytes={len(raw)} | sha256={sha} | actions={ok_actions} | shape={ok_shape} | finite={ok_finite}")

if __name__ == "__main__":
    print_same_state_baseline()
    print("\n=== READ-ONLY POLICY INTEGRITY CHECK ===")
    validate_policy(ROOT / "relic-ruin/src/main/resources/data/relic_ruin/ai/dark_forest_policy.json")
    validate_policy(ROOT / "dark_forest_policy_mc.json")
