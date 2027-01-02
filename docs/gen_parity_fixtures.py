"""
Generates 8 deterministic alignment cases (Task 14 & Task 50) with exact Python
ActionMLP (builtin + MC candidate) and MandateMLP (rule + residual + total)
reference outputs for Java-vs-Python numeric parity verification (< 1e-6).
"""
from __future__ import annotations

import json
import random
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "dark_forest_sim"))

import frontier_java_v1 as fjv


def build_cases() -> list[dict]:
    # 8 representative 12-dim obs + 24-dim mandate feature inputs
    raw_cases = [
        ("rich_mine_opening", 0, 1, [0.21, 0.17, 0.29, 0.13, 0.20, 0.95, 0.30, 0.17, 0.13, -0.45, 0.0, 0.02],
         dict(need=0.82, feas=0.90, pref=0.65, prog=0.18, is_cur=True, dip=1, rem=11, sup=0.80, loss=0.00, ws=0.95, rs=0.50, tg=0.50, ts=0.33)),
        ("depleted_pool_crisis", 3, 4, [0.58, 0.41, 0.03, 0.39, 0.78, 0.00, 1.00, 0.45, 0.40, -0.75, 0.0, 0.65],
         dict(need=0.92, feas=1.00, pref=0.30, prog=0.22, is_cur=False, dip=5, rem=4, sup=0.08, loss=0.32, ws=0.00, rs=0.47, tg=0.51, ts=0.00)),
        ("hidden_rival_scout", 1, 2, [0.35, 0.30, 0.55, 0.28, 0.15, 0.60, 0.30, 0.25, 0.30, 0.10, 0.0, 0.25],
         dict(need=0.68, feas=0.75, pref=0.55, prog=0.35, is_cur=False, dip=3, rem=9, sup=0.70, loss=0.00, ws=0.60, rs=0.50, tg=0.50, ts=0.33)),
        ("ally_border_pressure", 2, 0, [0.40, 0.28, 0.42, 0.45, 0.38, 0.45, 1.00, 0.52, 0.44, 0.60, 1.0, 0.40],
         dict(need=0.55, feas=0.80, pref=0.95, prog=0.65, is_cur=True, dip=4, rem=7, sup=0.65, loss=0.05, ws=0.45, rs=0.35, tg=0.49, ts=0.67)),
        ("tech_cap_edge", 3, 2, [0.70, 0.60, 0.85, 1.00, 0.50, 0.30, 1.00, 0.55, 0.88, -0.30, 0.0, 0.85],
         dict(need=0.00, feas=1.00, pref=0.95, prog=1.00, is_cur=False, dip=6, rem=3, sup=1.00, loss=0.00, ws=0.30, rs=0.52, tg=0.44, ts=0.33)),
        ("hawk_retaliate_ready", 4, 3, [0.45, 0.72, 0.48, 0.50, 0.62, 0.22, 1.00, 0.35, 0.40, -0.82, 0.0, 0.50],
         dict(need=0.84, feas=0.67, pref=0.95, prog=0.71, is_cur=True, dip=2, rem=8, sup=0.55, loss=0.04, ws=0.22, rs=0.67, tg=0.45, ts=0.00)),
        ("warden_midterm_hold", 5, 4, [0.50, 0.55, 0.60, 0.48, 0.12, 0.50, 0.30, 0.48, 0.50, 0.25, 0.0, 0.55],
         dict(need=0.20, feas=1.00, pref=0.95, prog=0.88, is_cur=True, dip=7, rem=5, sup=0.92, loss=0.00, ws=0.50, rs=0.50, tg=0.50, ts=0.67)),
        ("lategame_all_neutral", 0, 1, [0.80, 0.65, 0.50, 0.75, 0.40, 0.10, 1.00, 0.65, 0.75, 0.00, 0.0, 1.00],
         dict(need=0.35, feas=0.20, pref=0.65, prog=0.80, is_cur=False, dip=9, rem=1, sup=0.45, loss=0.10, ws=0.10, rs=0.50, tg=0.50, ts=0.33)),
    ]

    builtin = fjv.ActionMLP.from_json_file(
        ROOT / "relic-ruin/src/main/resources/data/relic_ruin/ai/dark_forest_policy.json"
    )
    mc_cand = fjv.ActionMLP.from_json_file(ROOT / "dark_forest_policy_mc.json")

    rng = random.Random(20270101)
    mandate_mlp = fjv.MandateMLP(rng=rng)
    # Use a deterministic non-zero test model exported in exact mandate_residual_v1 schema
    mandate_export = mandate_mlp.to_export_dict(
        leaders_fingerprint="parity_test_fp_01",
        round_digits=6,
    )
    mandate_quant = fjv.MandateMLP(weights=mandate_export)

    out_cases = []
    for name, pidx, midx, obs, mf in raw_cases:
        feats = [0.0] * 24
        feats[pidx] = 1.0
        feats[6 + midx] = 1.0
        feats[11] = fjv.clip01(mf["need"])
        feats[12] = fjv.clip01(mf["feas"])
        feats[13] = fjv.clip01(mf["pref"])
        feats[14] = fjv.clip01(mf["prog"])
        feats[15] = 1.0 if mf["is_cur"] else 0.0
        feats[16] = fjv.clip01(mf["dip"] / 12.0)
        feats[17] = fjv.clip01(max(1, mf["rem"]) / 12.0)
        feats[18] = fjv.clip01(mf["sup"])
        feats[19] = fjv.clip01(mf["loss"])
        feats[20] = fjv.clip01(mf["ws"])
        feats[21] = fjv.clip01(mf["rs"])
        feats[22] = fjv.clip01(mf["tg"])
        feats[23] = fjv.clip01(mf["ts"])

        rule_score = 40.0 * feats[11] + 30.0 * feats[12] + 20.0 * feats[13] + 10.0 * feats[14]
        res_bonus = mandate_quant.bonus(feats, max_bonus=20.0)
        out_cases.append({
            "name": name,
            "profile_idx": pidx,
            "mandate_idx": midx,
            "obs": obs,
            "mandate_params": mf,
            "expected_features": feats,
            "expected_builtin_logits": builtin.logits(obs),
            "expected_mc_logits": mc_cand.logits(obs),
            "expected_rule_score": rule_score,
            "expected_residual_bonus": res_bonus,
            "expected_total_score": rule_score + res_bonus,
        })

    (ROOT / "docs/parity_test_mandate.json").write_text(
        json.dumps(mandate_export, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    (ROOT / "docs/parity_fixtures_8cases.json").write_text(
        json.dumps({
            "rule_hash": fjv.RULE_HASH,
            "leaders_fingerprint": "parity_test_fp_01",
            "cases": out_cases,
        }, ensure_ascii=False, indent=2),
        encoding="utf-8",
    )
    return out_cases


def main() -> int:
    cases = build_cases()
    print(f"[PARITY FIXTURES] Generated {len(cases)} alignment cases -> docs/parity_fixtures_8cases.json")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
