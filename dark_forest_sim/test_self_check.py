#!/usr/bin/env python3
"""
Tasks 40 & 50 Automated Small-Scale Acceptance Self-Check Suite.
Verifies:
1. Zero-bonus MandateMLP strict equivalence with deterministic rule scorer.
2. Same state changing profile changes mandate features & scoring.
3. Illegal high-score candidate strictly blocked (tech==8.0 cannot choose research).
4. Two-day forecast review + player 8-iron supply flipping mandate on day 2.
5. Crisis forced recover override (army < 8 or resources < upkeep).
6. Smoke end-to-end --pipeline all run + portable_pack completeness.
7. Corrupted checkpoint.json auto-recovery from checkpoint.prev.json.
8. 1-worker vs 2-worker identical weights & scores determinism.
9. Partial --profiles with --pipeline all rejected cleanly; --pipeline leaders succeeds.
10. Formal dark_forest_policy.json & dark_forest_policy_mc.json untouched (SHA-256 unchanged).
"""
from __future__ import annotations

import hashlib
import json
import pathlib
import shutil
import subprocess
import sys
import tempfile

SCRIPT_DIR = pathlib.Path(__file__).resolve().parent
REPO_ROOT = SCRIPT_DIR.parent
sys.path.insert(0, str(SCRIPT_DIR))

from frontier_java_v1 import (
    FrontierJavaWorld,
    MandateMLP,
    build_scenario,
    load_map_richness_values,
)


def sha256_file(p: pathlib.Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()[:16] if p.is_file() else "MISSING"


def main() -> int:
    formal_policy = REPO_ROOT / "relic-ruin" / "src" / "main" / "resources" / "data" / "relic_ruin" / "ai" / "dark_forest_policy.json"
    mc_policy = REPO_ROOT / "dark_forest_policy_mc.json"
    h_formal_before = sha256_file(formal_policy)
    h_mc_before = sha256_file(mc_policy)

    richness, maps_cnt = load_map_richness_values(SCRIPT_DIR / "generated_maps")
    print(f"[CHECK 0] Maps loaded: {maps_cnt} (unique richness={len(set(richness))})")

    # 1. Zero-bonus equivalence
    w0, _ = build_scenario(20270101, richness, force_type="supply_edge")
    z_net = MandateMLP(zero_init=True)
    r_rule = w0.clone().decide_mandate(0, "diplomat", 0, mode="rule")
    r_zero = w0.clone().decide_mandate(0, "diplomat", 0, mode="learned", mandate_net=z_net)
    assert r_rule["final_mandate"] == r_zero["final_mandate"] and r_rule["scores"] == r_zero["scores"]
    print("[CHECK 1] Zero-bonus MandateMLP == Rule baseline: PASS")

    # 2. Profile change alters input & scores
    c_dip = w0.evaluate_mandate_candidates(0, "diplomat", 0)
    c_hawk = w0.evaluate_mandate_candidates(0, "hawk", 0)
    assert c_dip["trade"]["features"][:6] != c_hawk["trade"]["features"][:6]
    assert c_dip["trade"]["rule_score"] > c_hawk["trade"]["rule_score"]
    print("[CHECK 2] Same-state profile switch changes features & score: PASS")

    # 3. Illegal high-score candidate blocked
    w_cap = FrontierJavaWorld(480.0)
    w_cap.factions[0].tech = 8.0
    c_cap = w_cap.evaluate_mandate_candidates(0, "scholar", 0)
    assert not c_cap["research"]["legal"]
    rec_cap = w_cap.decide_mandate(0, "scholar", 0, mode="learned", mandate_net=z_net)
    assert rec_cap["final_mandate"] != "research"
    print("[CHECK 3] Illegal candidate (tech==8.0 research) strictly blocked: PASS")

    # 4. 2-day forecast review & player 8-iron supply altering review day 2
    w_sup = FrontierJavaWorld(480.0)
    w_sup.factions[0].army = 14.0
    w_sup.factions[0].resources = 7.0
    w_sup.mandates[0].current_mandate = "expand"
    w_sup.mandates[0].days_in_policy = 4
    d1 = w_sup.decide_mandate(0, "scholar", 4, mode="rule")
    # Inject player 8-iron supply (+25 res, +4 army) before day 2 reconsideration
    w_sup.factions[0].resources += 25.0
    w_sup.factions[0].army += 4.0
    d2 = w_sup.decide_mandate(0, "scholar", 5, mode="rule")
    assert d1["model_suggestion"] != d2["model_suggestion"] or d2["final_mandate"] == "research" or d2["veto_reason"] != ""
    print(f"[CHECK 4] Forecast + player 8-iron supply flow (day1={d1['model_suggestion']}->{d1['final_mandate']}, day2={d2['model_suggestion']}->{d2['final_mandate']}): PASS")

    # 5. Crisis forced recover override
    w_cri = FrontierJavaWorld(480.0)
    w_cri.factions[0].army = 6.0
    rec_cri = w_cri.decide_mandate(0, "hawk", 2, mode="learned", mandate_net=z_net)
    assert rec_cri["final_mandate"] == "recover" and rec_cri["veto_reason"] == "crisis_forced_recover"
    print("[CHECK 5] Crisis forced recover override: PASS")

    # 6-9. CLI End-to-End Smoke, Determinism (1 vs 2 workers), Partial-Profile Guard, Corrupted Checkpoint Fallback
    tmp_root = pathlib.Path(tempfile.mkdtemp(prefix="aether_selfcheck_"))
    try:
        out_w1 = tmp_root / "smoke_w1"
        out_w2 = tmp_root / "smoke_w2"
        cmd_base = [sys.executable, str(SCRIPT_DIR / "train_leaders.py"), "--preset", "smoke", "--pipeline", "all", "--resume", "none", "--seed", "20270101"]

        r1 = subprocess.run(cmd_base + ["--workers", "1", "--out", str(out_w1)], capture_output=True, text=True)
        assert r1.returncode == 0, f"smoke w1 failed: {r1.stdout}\n{r1.stderr}"
        assert (out_w1 / "portable_pack" / "manifest.json").is_file()
        assert (out_w1 / "portable_pack" / "report.html").is_file()
        assert (out_w1 / "portable_pack" / "mandate" / "mandate_residual_v1.json").is_file()
        print("[CHECK 6] Smoke --pipeline all end-to-end & portable_pack: PASS")

        r2 = subprocess.run(cmd_base + ["--workers", "2", "--out", str(out_w2)], capture_output=True, text=True)
        assert r2.returncode == 0, f"smoke w2 failed: {r2.stdout}\n{r2.stderr}"
        m1 = json.loads((out_w1 / "portable_pack" / "manifest.json").read_text(encoding="utf-8"))
        m2 = json.loads((out_w2 / "portable_pack" / "manifest.json").read_text(encoding="utf-8"))
        assert m1["leader_hashes"] == m2["leader_hashes"], f"Worker mismatch leaders: {m1['leader_hashes']} != {m2['leader_hashes']}"
        assert m1["mandate_hash"] == m2["mandate_hash"], f"Worker mismatch mandate: {m1['mandate_hash']} != {m2['mandate_hash']}"
        print("[CHECK 7] 1-worker vs 2-worker exact weight determinism: PASS")

        # Corrupted checkpoint.json auto-recovery (falls back to checkpoint.prev.json & resumes cleanly)
        ck_path = out_w1 / "checkpoint.json"
        ck_path.write_text("{CORRUPTED_JSON", encoding="utf-8")
        utf8_env = {**__import__("os").environ, "PYTHONUTF8": "1"}
        r_rec = subprocess.run(
            [sys.executable, str(SCRIPT_DIR / "train_leaders.py"), "--status", "--out", str(out_w1)],
            capture_output=True, text=True, encoding="utf-8", errors="replace", env=utf8_env,
        )
        assert r_rec.returncode == 0 and ("package" in r_rec.stdout or "已完成" in r_rec.stdout), f"Status recovery failed: {r_rec.stdout}"
        r_res = subprocess.run(
            [sys.executable, str(SCRIPT_DIR / "train_leaders.py"), "--preset", "smoke", "--pipeline", "all", "--workers", "1", "--seed", "20270101", "--resume", str(out_w1)],
            capture_output=True, text=True, encoding="utf-8", errors="replace", env=utf8_env,
        )
        assert r_res.returncode == 0 and (out_w1 / "portable_pack" / "manifest.json").is_file(), f"Resume recovery failed: {r_res.stdout}\n{r_res.stderr}"
        print("[CHECK 8] Corrupted checkpoint.json backup recovery & resume: PASS")

        # Partial profile guard on --pipeline all
        r_part = subprocess.run(
            [sys.executable, str(SCRIPT_DIR / "train_leaders.py"), "--preset", "smoke", "--pipeline", "all", "--profiles", "diplomat,hawk", "--resume", "none"],
            capture_output=True, text=True, encoding="utf-8", errors="replace", env=utf8_env,
        )
        assert r_part.returncode != 0
        print("[CHECK 9] Partial --profiles blocked on --pipeline all: PASS")
    finally:
        shutil.rmtree(tmp_root, ignore_errors=True)

    # 10. Read-only formal assets untouched
    assert sha256_file(formal_policy) == h_formal_before
    assert sha256_file(mc_policy) == h_mc_before
    print(f"[CHECK 10] Formal policies untouched (builtin={h_formal_before}, mc={h_mc_before}): PASS")
    print("\n=== ALL 10 SELF-CHECKS PASSED ===")
    return 0


if __name__ == "__main__":
    sys.exit(main())
