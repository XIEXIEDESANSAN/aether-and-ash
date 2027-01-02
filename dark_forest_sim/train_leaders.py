#!/usr/bin/env python3
"""
《苍穹与灰烬》六领袖 + 国策 AI 一键联合训练与评估工具 (Tasks 35-40 & 45-50)
- 纯 Python 3 标准库实现，零第三方依赖，可独立上传 Linux 云服后台长期挂机运行。
- 支持：--pipeline all|leaders|mandate、--preset smoke|standard|long、--workers N、
        --resume auto|<path>、--max-hours H、--status、--evaluate-only、--leaders-manifest。
- 严格不修改正式资源目录 dark_forest_policy.json、根目录 dark_forest_policy_mc.json 及现有 20 张地图。
"""
from __future__ import annotations

import argparse
import concurrent.futures
import csv
import datetime
import hashlib
import json
import math
import os
import pathlib
import platform
import signal
import sys
import time
from typing import Any, Dict, List, Optional, Sequence, Tuple

SCRIPT_DIR = pathlib.Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from frontier_java_v1 import (
    ACTION_CN,
    ACTIONS,
    ActionMLP,
    FrontierJavaWorld,
    MANDATE_CN,
    MANDATE_FEATURES,
    MANDATES,
    MandateMLP,
    PROFILES,
    RACIAL_TRAITS,
    RULE_HASH,
    RULE_VERSION,
    RuleActionOpponent,
    build_alignment_fixtures,
    build_scenario,
    load_map_richness_values,
    score_term,
    stable_hash_int,
    stable_rng,
)

STOP_REQUESTED = False


def _handle_stop_signal(signum: int, _frame: Any) -> None:
    global STOP_REQUESTED
    STOP_REQUESTED = True


# ---------------------------------------------------------------------------
# Helpers: Atomic JSON IO, Lockfile, Signatures & Statistics
# ---------------------------------------------------------------------------
def atomic_write_json(path: pathlib.Path, data: Any, keep_backup: bool = False) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(path.suffix + ".tmp")
    raw = json.dumps(data, ensure_ascii=False, indent=2)
    tmp.write_text(raw, encoding="utf-8")
    if keep_backup and path.exists():
        bak = path.with_suffix(".prev" + path.suffix)
        try:
            bak.write_bytes(path.read_bytes())
        except Exception:
            pass
    os.replace(tmp, path)


def read_json_with_backup(path: pathlib.Path) -> Tuple[Optional[Dict[str, Any]], bool]:
    """Returns (data, recovered_from_backup)."""
    if path.exists():
        try:
            return json.loads(path.read_text(encoding="utf-8")), False
        except Exception:
            pass
    bak = path.with_suffix(".prev" + path.suffix)
    if bak.exists():
        try:
            return json.loads(bak.read_text(encoding="utf-8")), True
        except Exception:
            pass
    return None, False


def file_sha256(path: pathlib.Path) -> str:
    if not path.is_file():
        return "MISSING"
    return hashlib.sha256(path.read_bytes()).hexdigest()[:16]


def is_pid_alive(pid: int) -> bool:
    if pid <= 0:
        return False
    try:
        os.kill(pid, 0)
        return True
    except OSError:
        return False


def acquire_lock(run_dir: pathlib.Path) -> pathlib.Path:
    lock_path = run_dir / "run.lock"
    if lock_path.exists():
        try:
            info = json.loads(lock_path.read_text(encoding="utf-8"))
            old_pid = int(info.get("pid", -1))
            if old_pid != os.getpid() and is_pid_alive(old_pid):
                raise RuntimeError(f"目标批次目录已有运行中进程 (PID={old_pid})，请使用 --status 查看或等待其结束。")
        except RuntimeError:
            raise
        except Exception:
            pass
    atomic_write_json(lock_path, {"pid": os.getpid(), "started_at": now_iso(), "host": platform.node()})
    return lock_path


def release_lock(lock_path: Optional[pathlib.Path]) -> None:
    if lock_path and lock_path.exists():
        try:
            lock_path.unlink()
        except Exception:
            pass


def now_iso() -> str:
    return datetime.datetime.now().strftime("%Y-%m-%d %H:%M:%S")


def mean_and_ci95(values: Sequence[float]) -> Tuple[float, float]:
    n = len(values)
    if n == 0:
        return 0.0, 0.0
    m = sum(values) / n
    if n == 1:
        return m, 0.0
    var = sum((x - m) ** 2 for x in values) / (n - 1)
    se = math.sqrt(max(0.0, var) / n)
    return m, 1.96 * se


# ---------------------------------------------------------------------------
# Pure Picklable Episode Runners (Worker-Count Independent & Deterministic)
# ---------------------------------------------------------------------------
def build_opponent_pool(builtin_weights: Optional[Dict[str, Any]], root_weights: Optional[Dict[str, Any]]) -> List[Any]:
    pool: List[Any] = [RuleActionOpponent()]
    if builtin_weights is not None:
        pool.append(ActionMLP(weights=builtin_weights))
    if root_weights is not None:
        pool.append(ActionMLP(weights=root_weights))
    return pool


def run_term_episode(
    seed: int,
    seat: int,
    profile: str,
    seat_policy: Any,
    opponent_policies: Sequence[Any],
    richness_pool: Sequence[float],
    leader_cfg: Dict[str, Any],
    mandate_cfg: Dict[str, Any],
    mandate_mode: str = "rule",  # "fixed" | "rule" | "learned"
    mandate_net: Optional[MandateMLP] = None,
    all_seats_learned_mandate: bool = False,
    seat_profiles: Optional[Sequence[str]] = None,
) -> Dict[str, Any]:
    """
    Runs one 12-day term from a deterministic scenario seed.
    """
    term_days = int(leader_cfg["term_days"])
    action_bonus = float(mandate_cfg["action_bonus"])
    min_days = int(mandate_cfg["min_days"])
    req_lead = float(mandate_cfg["required_lead"])
    consec = int(mandate_cfg["consecutive_reviews"])
    max_bonus = float(mandate_cfg["max_bonus"])

    world, stype = build_scenario(seed, richness_pool)
    start_world = world.clone()

    policies: List[Any] = []
    opp_idx = 0
    for fid in range(4):
        if fid == seat:
            policies.append(seat_policy)
        else:
            policies.append(opponent_policies[opp_idx % len(opponent_policies)])
            opp_idx += 1

    profiles_4 = list(seat_profiles) if seat_profiles else [profile if fid == seat else PROFILES[(seed + fid) % 6] for fid in range(4)]

    seat_events: List[Dict[str, Any]] = []
    mandate_logs: List[Dict[str, Any]] = []

    for d in range(term_days):
        active_m: List[str] = []
        for fid in range(4):
            use_mode = mandate_mode if (fid == seat or all_seats_learned_mandate) else "rule"
            use_net = mandate_net if use_mode == "learned" else None
            m_rec = world.decide_mandate(
                fid=fid,
                profile=profiles_4[fid],
                day_in_term=d,
                term_days=term_days,
                mode=use_mode,
                mandate_net=use_net,
                min_days=min_days,
                required_lead=req_lead,
                consecutive_reviews=consec,
                max_bonus=max_bonus,
            )
            active_m.append(m_rec["final_mandate"])
            if fid == seat:
                mandate_logs.append(m_rec)

        day_ev = world.step_day(policies, active_m, action_bonus=action_bonus)
        seat_events.append(day_ev[seat])

    prof_weights = leader_cfg["profiles"][profile]["weights"]
    bal_weights = leader_cfg["profiles"]["balanced"]["weights"]
    pen = leader_cfg["penalties"]

    sc_leader = score_term(start_world, seat, seat_events, prof_weights, pen)
    sc_common = score_term(start_world, seat, seat_events, bal_weights, pen)
    tr = world.mandates[seat]

    return {
        "seed": seed,
        "seat": seat,
        "profile": profile,
        "scenario_type": stype,
        "leader_score": sc_leader["score"],
        "common_score": sc_common["score"],
        "metrics": sc_leader["metrics"],
        "warden_avg": sc_leader["warden_avg"],
        "idle_fraction": sc_leader["idle_fraction"],
        "failed_raid_fraction": sc_leader["failed_raid_fraction"],
        "supply_crisis_fraction": sc_leader["supply_crisis_fraction"],
        "override_fraction": sc_leader["override_fraction"],
        "feasible": sc_leader["feasible"],
        "avoidable_reversals": tr.avoidable_reversals,
        "autonomous_days": tr.autonomous_days,
        "rule_vetoes": tr.rule_vetoes,
        "crisis_overrides": tr.crisis_overrides,
        "switches": tr.switches,
        "mandate_logs": mandate_logs,
        "seat_events": seat_events,
    }


def _eval_leader_candidate_worker(task: Dict[str, Any]) -> Tuple[int, float, Dict[str, float]]:
    idx = task["idx"]
    net = ActionMLP(weights=task["weights"])
    opp_pool = build_opponent_pool(task["builtin_w"], task["root_w"])
    profile = task["profile"]
    seeds = task["seeds"]
    richness_pool = task["richness_pool"]
    leader_cfg = task["leader_cfg"]
    mandate_cfg = task["mandate_cfg"]

    total_score = 0.0
    idle_sum = 0.0
    sec_sum = 0.0
    cnt = 0
    for s in seeds:
        # Rotate fixed opponent trio deterministically by seed
        rot = [opp_pool[(s + k) % len(opp_pool)] for k in range(3)]
        for seat in range(4):
            res = run_term_episode(
                seed=s,
                seat=seat,
                profile=profile,
                seat_policy=net,
                opponent_policies=rot,
                richness_pool=richness_pool,
                leader_cfg=leader_cfg,
                mandate_cfg=mandate_cfg,
                mandate_mode="rule",
            )
            total_score += res["leader_score"]
            idle_sum += res["idle_fraction"]
            sec_sum += res["metrics"]["security"]
            cnt += 1
    return idx, total_score / max(1, cnt), {"idle": idle_sum / max(1, cnt), "security": sec_sum / max(1, cnt)}


def _eval_mandate_candidate_worker(task: Dict[str, Any]) -> Tuple[int, float, Dict[str, Any]]:
    idx = task["idx"]
    m_net = MandateMLP(weights=task["weights"])
    frozen_leaders = {p: ActionMLP(weights=w) for p, w in task["frozen_leaders"].items()}
    seeds = task["seeds"]
    richness_pool = task["richness_pool"]
    leader_cfg = task["leader_cfg"]
    mandate_cfg = task["mandate_cfg"]
    baseline_cache = task["baseline_cache"]
    fit_cfg = mandate_cfg["fitness"]

    prof_fits: Dict[str, List[float]] = {p: [] for p in PROFILES}
    prof_dl: Dict[str, List[float]] = {p: [] for p in PROFILES}
    prof_crisis_diff: Dict[str, List[float]] = {p: [] for p in PROFILES}
    rev_total = 0
    changed_decisions = 0

    for p in PROFILES:
        for s in seeds:
            for seat in range(4):
                # Other 3 seats use frozen action models of fixed profiles + rule mandate
                opp_policies = [frozen_leaders[PROFILES[(s + fid) % 6]] for fid in range(4) if fid != seat]
                res = run_term_episode(
                    seed=s,
                    seat=seat,
                    profile=p,
                    seat_policy=frozen_leaders[p],
                    opponent_policies=opp_policies,
                    richness_pool=richness_pool,
                    leader_cfg=leader_cfg,
                    mandate_cfg=mandate_cfg,
                    mandate_mode="learned",
                    mandate_net=m_net,
                )
                b_key = f"{p}|{s}|{seat}"
                base = baseline_cache[b_key]
                dL = res["leader_score"] - base["leader_score"]
                dB = res["common_score"] - base["common_score"]
                rev = res["avoidable_reversals"]
                fit = fit_cfg["leader_delta"] * dL + fit_cfg["common_delta"] * dB - fit_cfg["avoidable_reversal_cost"] * rev
                prof_fits[p].append(fit)
                prof_dl[p].append(dL)
                prof_crisis_diff[p].append(res["supply_crisis_fraction"] - base["supply_crisis_fraction"])
                rev_total += rev
                if any(a["final_mandate"] != b["final_mandate"] for a, b in zip(res["mandate_logs"], base["mandate_logs"])):
                    changed_decisions += 1

    per_prof_mean = {p: sum(v) / max(1, len(v)) for p, v in prof_fits.items()}
    per_prof_dl = {p: sum(v) / max(1, len(v)) for p, v in prof_dl.items()}
    per_prof_crisis = {p: sum(v) / max(1, len(v)) for p, v in prof_crisis_diff.items()}
    overall_fit = sum(per_prof_mean.values()) / len(PROFILES)
    return idx, overall_fit, {
        "per_profile_fit": per_prof_mean,
        "per_profile_dL": per_prof_dl,
        "per_profile_crisis_diff": per_prof_crisis,
        "avoidable_reversals": rev_total,
        "changed_episodes": changed_decisions,
    }


def compute_mandate_rule_baseline(
    frozen_leaders: Dict[str, Dict[str, Any]],
    seeds: Sequence[int],
    richness_pool: Sequence[float],
    leader_cfg: Dict[str, Any],
    mandate_cfg: Dict[str, Any],
) -> Dict[str, Dict[str, Any]]:
    nets = {p: ActionMLP(weights=w) for p, w in frozen_leaders.items()}
    cache: Dict[str, Dict[str, Any]] = {}
    for p in PROFILES:
        for s in seeds:
            for seat in range(4):
                opp_policies = [nets[PROFILES[(s + fid) % 6]] for fid in range(4) if fid != seat]
                res = run_term_episode(
                    seed=s,
                    seat=seat,
                    profile=p,
                    seat_policy=nets[p],
                    opponent_policies=opp_policies,
                    richness_pool=richness_pool,
                    leader_cfg=leader_cfg,
                    mandate_cfg=mandate_cfg,
                    mandate_mode="rule",
                )
                cache[f"{p}|{s}|{seat}"] = {
                    "leader_score": res["leader_score"],
                    "common_score": res["common_score"],
                    "supply_crisis_fraction": res["supply_crisis_fraction"],
                    "mandate_logs": [{"final_mandate": m["final_mandate"], "veto_reason": m["veto_reason"]} for m in res["mandate_logs"]],
                }
    return cache


# ---------------------------------------------------------------------------
# 4-Term Continuous Multi-Leader Handoff & All-Learned Stress Test (Tasks 37 & 48)
# ---------------------------------------------------------------------------
def run_four_term_handoff(
    frozen_leaders: Dict[str, ActionMLP],
    richness_pool: Sequence[float],
    leader_cfg: Dict[str, Any],
    mandate_cfg: Dict[str, Any],
    mandate_mode: str = "rule",
    mandate_net: Optional[MandateMLP] = None,
    seed: int = 99001,
) -> Dict[str, Any]:
    w, _ = build_scenario(seed, richness_pool, force_type="normal")
    term_days = int(leader_cfg["term_days"])
    action_bonus = float(mandate_cfg["action_bonus"])
    terms_report: List[Dict[str, Any]] = []
    total_reversals = 0
    crisis_days_total = 0

    for term_idx in range(4):
        term_profiles = [PROFILES[(term_idx + fid) % 6] for fid in range(4)]
        policies = [frozen_leaders[p] for p in term_profiles]
        start_snap = w.clone()
        f0_events: List[Dict[str, Any]] = []
        raw_hist = [0] * 6
        final_hist = [0] * 6

        for d in range(term_days):
            active_m = []
            for fid in range(4):
                m_rec = w.decide_mandate(
                    fid=fid,
                    profile=term_profiles[fid],
                    day_in_term=d,
                    term_days=term_days,
                    mode=mandate_mode,
                    mandate_net=mandate_net if mandate_mode == "learned" else None,
                    min_days=int(mandate_cfg["min_days"]),
                    required_lead=float(mandate_cfg["required_lead"]),
                    consecutive_reviews=int(mandate_cfg["consecutive_reviews"]),
                    max_bonus=float(mandate_cfg["max_bonus"]),
                )
                active_m.append(m_rec["final_mandate"])
            evs = w.step_day(policies, active_m, action_bonus=action_bonus)
            f0_events.append(evs[0])
            raw_hist[evs[0]["raw_action"]] += 1
            final_hist[evs[0]["final_action"]] += 1
            if evs[0]["supply_crisis"]:
                crisis_days_total += 1

        sc = score_term(start_snap, 0, f0_events, leader_cfg["profiles"][term_profiles[0]]["weights"], leader_cfg["penalties"])
        total_reversals += w.mandates[0].avoidable_reversals
        terms_report.append({
            "term": term_idx + 1,
            "seat0_profile": term_profiles[0],
            "seat0_profile_cn": leader_cfg["profiles"][term_profiles[0]]["name"],
            "score": round(sc["score"], 2),
            "idle_pct": round(sc["idle_fraction"] * 100.0, 1),
            "override_pct": round(sc["override_fraction"] * 100.0, 1),
            "end_army": round(w.factions[0].army, 1),
            "end_tech": round(w.factions[0].tech, 2),
            "end_resources": round(w.factions[0].resources, 1),
            "raw_actions": raw_hist,
            "final_actions": final_hist,
        })

    return {
        "mandate_mode": mandate_mode,
        "terms": terms_report,
        "total_avoidable_reversals": total_reversals,
        "total_crisis_days": crisis_days_total,
        "collapsed": any(f.army <= 6.1 and f.resources <= 1.0 for f in w.factions),
    }


# ---------------------------------------------------------------------------
# Report Generator (Chinese HTML + Markdown + CSV + Representative Stories)
# ---------------------------------------------------------------------------
def build_reports_and_package(
    run_dir: pathlib.Path,
    state: Dict[str, Any],
    leader_cfg: Dict[str, Any],
    mandate_cfg: Dict[str, Any],
    richness_pool: Sequence[float],
    builtin_w: Optional[Dict[str, Any]],
) -> pathlib.Path:
    pack_dir = run_dir / "portable_pack"
    leaders_dir = pack_dir / "leaders"
    mandate_dir = pack_dir / "mandate"
    fixtures_dir = pack_dir / "fixtures"
    for d in (pack_dir, leaders_dir, mandate_dir, fixtures_dir):
        d.mkdir(parents=True, exist_ok=True)

    frozen = state.get("frozen_leaders", {})
    eval_res = state.get("paired_eval", {})
    mandate_gate = eval_res.get("mandate_gate", {})
    use_learned_mandate = bool(mandate_gate.get("promoted", False))

    # 1. Export leaders/ + metadata
    leader_hashes: Dict[str, str] = {}
    for p, w_dict in frozen.items():
        net = ActionMLP(weights=w_dict).quantized_copy(5)
        exp = net.to_export_dict(5)
        h = net.sha256(5)
        leader_hashes[p] = h
        atomic_write_json(leaders_dir / f"{p}.json", exp)
        meta = {
            "profile": p,
            "name_cn": leader_cfg["profiles"][p]["name"],
            "sha256": h,
            "rule_version": RULE_VERSION,
            "rule_hash": RULE_HASH,
            "qualified": bool(eval_res.get("leader_gates", {}).get(p, {}).get("qualified", False)),
            "best_val_score": state.get("leaders_progress", {}).get(p, {}).get("best_val_score", 0.0),
            "best_gen": state.get("leaders_progress", {}).get(p, {}).get("best_gen", 0),
        }
        atomic_write_json(leaders_dir / f"{p}.meta.json", meta)

    leaders_fp = state.get("leaders_fingerprint", hashlib.sha256(json.dumps(leader_hashes, sort_keys=True).encode()).hexdigest()[:16])

    # 2. Export mandate/ + metadata
    m_best_w = state.get("mandate_progress", {}).get("best_weights")
    if m_best_w is None:
        m_net = MandateMLP(zero_init=True)
    else:
        m_net = MandateMLP(weights=m_best_w).quantized_copy(5)
    m_exp = m_net.to_export_dict(leaders_fingerprint=leaders_fp, round_digits=5)
    m_hash = m_net.sha256(leaders_fingerprint=leaders_fp, round_digits=5)
    atomic_write_json(mandate_dir / "mandate_residual_v1.json", m_exp)
    atomic_write_json(mandate_dir / "mandate_residual_v1.meta.json", {
        "model_kind": "mandate_residual_v1",
        "sha256": m_hash,
        "promoted": use_learned_mandate,
        "recommendation": "启用学习版国策" if use_learned_mandate else "保留规则版国策",
        "reason": mandate_gate.get("reason", ""),
        "rule_hash": RULE_HASH,
        "leaders_fingerprint": leaders_fp,
    })

    # 3. Export alignment fixtures
    ref_net = ActionMLP(weights=builtin_w) if builtin_w is not None else ActionMLP(weights=next(iter(frozen.values())))
    fixtures = build_alignment_fixtures(ref_net)
    atomic_write_json(fixtures_dir / "alignment_8cases.json", {
        "rule_version": RULE_VERSION,
        "rule_hash": RULE_HASH,
        "java_reference_verified": False,
        "note": "纯 Python 环境生成，需在本地 Java 端用 DarkForestBrain / MandateBrain 复核对齐。",
        "cases": fixtures,
    })

    # 4. Write paired_eval.csv
    csv_path = run_dir / "paired_eval.csv"
    rows = eval_res.get("paired_rows", [])
    with csv_path.open("w", newline="", encoding="utf-8-sig") as f:
        writer = csv.writer(f)
        writer.writerow(["profile", "seed", "seat", "scenario_type", "fixed_score", "rule_score", "learned_score", "delta_vs_rule", "crisis_diff", "reversals"])
        for r in rows:
            writer.writerow([
                r["profile"], r["seed"], r["seat"], r["scenario_type"],
                round(r["fixed_score"], 3), round(r["rule_score"], 3), round(r["learned_score"], 3),
                round(r["delta_vs_rule"], 3), round(r["crisis_diff"], 4), r["reversals"],
            ])

    # 5. Representative same-crisis battle report (Rule vs Learned) + Diplomat vs Hawk story
    story_html = ""
    story_md = ""
    if frozen:
        frozen_nets = {p: ActionMLP(weights=w) for p, w in frozen.items()}
        demo_seed = int(state["base_seed"]) + 777
        opp3 = [frozen_nets[PROFILES[(demo_seed + i) % 6]] for i in range(1, 4)]
        r_rule = run_term_episode(demo_seed, 0, "diplomat", frozen_nets["diplomat"], opp3, richness_pool, leader_cfg, mandate_cfg, "rule")
        r_lrn = run_term_episode(demo_seed, 0, "diplomat", frozen_nets["diplomat"], opp3, richness_pool, leader_cfg, mandate_cfg, "learned", m_net)
        r_hawk = run_term_episode(demo_seed, 0, "hawk", frozen_nets["hawk"], opp3, richness_pool, leader_cfg, mandate_cfg, "rule")

        def fmt_path(ep: Dict[str, Any]) -> str:
            return " → ".join(MANDATE_CN[m["final_mandate"]] for m in ep["mandate_logs"][:6])

        story_md = (
            f"- **同局危机对照（外交家·种子 {demo_seed}，模拟结果）**：\n"
            f"  - 规则版国策前 6 日：`{fmt_path(r_rule)}` | 整届得分 `{r_rule['leader_score']:.2f}` | 缺粮日 `{r_rule['supply_crisis_fraction']*100:.1f}%`\n"
            f"  - 学习版国策前 6 日：`{fmt_path(r_lrn)}` | 整届得分 `{r_lrn['leader_score']:.2f}` | 缺粮日 `{r_lrn['supply_crisis_fraction']*100:.1f}%`\n"
            f"- **同初态性格分歧（外交家 vs 鹰派·种子 {demo_seed}，模拟结果）**：\n"
            f"  - 外交家：`{ACTION_CN[r_rule['seat_events'][0]['final_action']]}` 开局，贸易指标 `{r_rule['metrics']['trade']:.2f}`，整届 `{r_rule['leader_score']:.2f}`\n"
            f"  - 鹰派：`{ACTION_CN[r_hawk['seat_events'][0]['final_action']]}` 开局，突袭指标 `{r_hawk['metrics']['raid']:.2f}`，整届 `{r_hawk['leader_score']:.2f}`\n"
        )
        story_html = (
            f"<ul><li><b>同局危机对照（外交家·种子 {demo_seed}，模拟结果）</b><br>"
            f"规则版前6日：{fmt_path(r_rule)}（得分 <b>{r_rule['leader_score']:.2f}</b>，缺粮 {r_rule['supply_crisis_fraction']*100:.1f}%）<br>"
            f"学习版前6日：{fmt_path(r_lrn)}（得分 <b>{r_lrn['leader_score']:.2f}</b>，缺粮 {r_lrn['supply_crisis_fraction']*100:.1f}%）</li>"
            f"<li><b>同初态性格分歧（外交家 vs 鹰派·种子 {demo_seed}）</b><br>"
            f"外交家首日「{ACTION_CN[r_rule['seat_events'][0]['final_action']]}」（贸易 {r_rule['metrics']['trade']:.2f}）；"
            f"鹰派首日「{ACTION_CN[r_hawk['seat_events'][0]['final_action']]}」（突袭 {r_hawk['metrics']['raid']:.2f}）。</li></ul>"
        )

    # 6. Build Manifest
    verdict_cn = "启用学习版国策 (mandate_residual_v1)" if use_learned_mandate else "保留规则版国策 (未达晋级门槛或冒烟档)"
    manifest = {
        "schema_version": 1,
        "batch_id": run_dir.name,
        "generated_at": now_iso(),
        "preset": state["preset"],
        "pipeline": state["pipeline"],
        "rule_version": RULE_VERSION,
        "rule_hash": RULE_HASH,
        "leaders_fingerprint": leaders_fp,
        "recommendation": verdict_cn,
        "use_learned_mandate": use_learned_mandate,
        "mandate_gate": mandate_gate,
        "leader_hashes": leader_hashes,
        "qualified_leaders": [p for p, g in eval_res.get("leader_gates", {}).items() if g.get("qualified")],
        "mandate_hash": m_hash,
        "maps_loaded": state.get("maps_count", 0),
        "unique_richness_count": len(set(richness_pool)),
        "java_verified": False,
        "unresolved_note": "云服/纯 Python 训练产物需在本地 Java 端经 DarkForestBrain 与 MandateBrain 复核后再启用。",
    }
    atomic_write_json(pack_dir / "manifest.json", manifest)
    atomic_write_json(run_dir / "manifest.json", manifest)

    # 7. Build Chinese HTML Report + Markdown Report
    leader_rows_html = []
    leader_rows_md = ["| 性格 | 合格 | 最佳代 | 验证均分 | 测试空转率 | 相对均衡专长提升 | 军力差 | 建议 |", "|---|---:|---:|---:|---:|---:|---:|---|"]
    for p in state["target_profiles"]:
        g = eval_res.get("leader_gates", {}).get(p, {})
        lp = state.get("leaders_progress", {}).get(p, {})
        ok_str = "✅ 合格" if g.get("qualified") else "⚠️ 待复核/未达标"
        gain_str = f"{g.get('specialty_gain', 0.0):+.3f}" if p != "balanced" else "公共基线"
        sec_str = f"{g.get('security_diff', 0.0):+.3f}" if p != "balanced" else "0.000"
        reason = g.get("reason", "")
        leader_rows_html.append(
            f"<tr><td>{leader_cfg['profiles'][p]['name']} ({p})</td><td>{ok_str}</td>"
            f"<td>{lp.get('best_gen', 0)}</td><td>{lp.get('best_val_score', 0.0):.2f}</td>"
            f"<td>{g.get('idle_fraction', 0.0)*100:.1f}%</td><td>{gain_str}</td><td>{sec_str}</td><td>{reason}</td></tr>"
        )
        leader_rows_md.append(
            f"| {leader_cfg['profiles'][p]['name']} | {ok_str} | {lp.get('best_gen', 0)} | {lp.get('best_val_score', 0.0):.2f} "
            f"| {g.get('idle_fraction', 0.0)*100:.1f}% | {gain_str} | {sec_str} | {reason} |"
        )

    handoff = eval_res.get("four_term_handoff", {})
    handoff_str = " / ".join(
        f"第{t['term']}届({t['seat0_profile_cn']}): 得分{t['score']} 空转{t['idle_pct']}%"
        for t in handoff.get("terms", [])
    )

    md_text = (
        f"# 《苍穹与灰烬》六领袖 + 国策 AI 联合训练中文战报\n\n"
        f"- **批次目录**：`{run_dir.name}` | **档位**：`{state['preset']}` | **流水线**：`{state['pipeline']}`\n"
        f"- **首页结论**：**{verdict_cn}**（{mandate_gate.get('reason', '未执行国策评估')}）\n"
        f"- **规则指纹**：`{RULE_VERSION}` (`{RULE_HASH}`) | **六领袖指纹**：`{leaders_fp}` | **地图来源**：原始 `{state.get('maps_count', 0)}` 张，去重丰度 `{len(set(richness_pool))}` 档\n\n"
        f"## 1. 六领袖评估总览\n\n"
        + "\n".join(leader_rows_md)
        + f"\n\n## 2. 国策 AI 配对盲测结果\n\n"
        f"- 学习版 vs 规则版平均适应度差：**{mandate_gate.get('mean_fitness_delta', 0.0):+.3f}** (95% CI ±{mandate_gate.get('ci95', 0.0):.3f})\n"
        f"- 最差单性格 ΔL：**{mandate_gate.get('min_profile_dL', 0.0):+.3f}**（门槛 >= -{mandate_cfg['gates']['max_profile_drop']}）\n"
        f"- 最大缺粮日增幅：**{mandate_gate.get('max_crisis_increase', 0.0)*100:+.2f}%**（门槛 <= +{mandate_cfg['gates']['max_crisis_rate_increase']*100:.1f}%）\n"
        f"- 四届连续换届模拟：{handoff_str or '未运行'}（崩盘: `{handoff.get('collapsed', False)}`）\n\n"
        f"## 3. 代表性战报\n\n{story_md}\n"
        f"## 4. 本地复核提醒\n\n"
        f"- 正式资源目录与 `dark_forest_policy_mc.json` 未被修改。\n"
        f"- 便携包位于 `{pack_dir}`，下载到本地后经 Java 端 `DarkForestBrain` / `MandateBrain` 校验通过再接入。\n"
    )
    (run_dir / "report.md").write_text(md_text, encoding="utf-8")

    html_text = f"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<title>苍穹与灰烬 · 领袖与国策联合训练战报 ({run_dir.name})</title>
<style>
body {{ font-family: "Microsoft YaHei", system-ui, sans-serif; background: #0f172a; color: #e2e8f0; max-width: 1080px; margin: 24px auto; padding: 0 18px; line-height: 1.6; }}
.card {{ background: #1e293b; border: 1px solid #334155; border-radius: 10px; padding: 18px 22px; margin-bottom: 18px; }}
.badge {{ display: inline-block; padding: 4px 12px; border-radius: 999px; font-weight: bold; background: {'#15803d' if use_learned_mandate else '#b45309'}; color: #fff; }}
table {{ width: 100%; border-collapse: collapse; margin-top: 10px; font-size: 14px; }}
th, td {{ border: 1px solid #334155; padding: 8px 10px; text-align: left; }}
th {{ background: #0f172a; color: #93c5fd; }}
h1, h2 {{ color: #f8fafc; }}
code {{ background: #0f172a; padding: 2px 6px; border-radius: 4px; color: #38bdf8; }}
</style>
</head>
<body>
<div class="card">
  <h1>《苍穹与灰烬》六领袖 + 国策 AI 联合训练战报</h1>
  <p><b>首页部署建议：</b> <span class="badge">{verdict_cn}</span></p>
  <p>原因：{mandate_gate.get('reason', '未执行国策评估')} | 批次：<code>{run_dir.name}</code> | 档位：<code>{state['preset']}</code> | 规则指纹：<code>{RULE_HASH}</code></p>
</div>
<div class="card">
  <h2>1. 六领袖评估总览（配对盲测）</h2>
  <table>
    <thead><tr><th>性格</th><th>状态</th><th>最佳代</th><th>验证均分</th><th>空转率</th><th>专长提升</th><th>军力差</th><th>说明</th></tr></thead>
    <tbody>{''.join(leader_rows_html)}</tbody>
  </table>
</div>
<div class="card">
  <h2>2. 国策 AI 配对盲测（固定 vs 规则 vs 学习）</h2>
  <p>平均适应度差：<b>{mandate_gate.get('mean_fitness_delta', 0.0):+.3f}</b> (95% CI ±{mandate_gate.get('ci95', 0.0):.3f}) |
     最差单性格 ΔL：<b>{mandate_gate.get('min_profile_dL', 0.0):+.3f}</b> |
     最大缺粮日增幅：<b>{mandate_gate.get('max_crisis_increase', 0.0)*100:+.2f}%</b></p>
  <p>四届连续换届压力测试：{handoff_str or '未运行'}（崩盘：{handoff.get('collapsed', False)}）</p>
</div>
<div class="card">
  <h2>3. 同局代表性战报（模拟结果）</h2>
  {story_html}
</div>
</body>
</html>"""
    report_html = pack_dir / "report.html"
    report_html.write_text(html_text, encoding="utf-8")
    (run_dir / "report.html").write_text(html_text, encoding="utf-8")

    # Update top-level runs/最新结果.txt
    latest_ptr = (SCRIPT_DIR / "runs" / "最新结果.txt")
    latest_ptr.parent.mkdir(parents=True, exist_ok=True)
    latest_ptr.write_text(f"{report_html.resolve()}\n{ (run_dir / 'report.md').resolve() }\n", encoding="utf-8")
    return report_html


# ---------------------------------------------------------------------------
# Main Pipeline Orchestrator
# ---------------------------------------------------------------------------
def load_configs() -> Tuple[Dict[str, Any], Dict[str, Any]]:
    l_path = SCRIPT_DIR / "leader_training.design.json"
    m_path = SCRIPT_DIR / "mandate_training.design.json"
    if not l_path.is_file():
        raise FileNotFoundError(f"缺少配置文件: {l_path}")
    if not m_path.is_file():
        raise FileNotFoundError(f"缺少配置文件: {m_path}")
    return json.loads(l_path.read_text(encoding="utf-8")), json.loads(m_path.read_text(encoding="utf-8"))


def load_optional_weights(path: pathlib.Path) -> Optional[Dict[str, Any]]:
    if not path.is_file():
        return None
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        if data.get("actions") == ACTIONS and len(data.get("w1", [])) == 16:
            return data
    except Exception:
        return None
    return None


def compute_run_signature(
    pipeline: str,
    preset: str,
    target_profiles: Sequence[str],
    base_seed: int,
    leader_cfg: Dict[str, Any],
    mandate_cfg: Dict[str, Any],
    richness_pool: Sequence[float],
    leaders_manifest_hash: str,
) -> str:
    payload = {
        "pipeline": pipeline,
        "preset": preset,
        "profiles": list(target_profiles),
        "base_seed": base_seed,
        "rule_hash": RULE_HASH,
        "leader_cfg": leader_cfg,
        "mandate_cfg": mandate_cfg,
        "richness_pool": list(richness_pool),
        "leaders_manifest_hash": leaders_manifest_hash,
    }
    return hashlib.sha256(json.dumps(payload, sort_keys=True).encode("utf-8")).hexdigest()[:16]


def print_status(runs_root: pathlib.Path, out_arg: str) -> int:
    candidates: List[pathlib.Path] = []
    if out_arg:
        candidates = [pathlib.Path(out_arg)]
    elif runs_root.is_dir():
        candidates = sorted([p for p in runs_root.iterdir() if p.is_dir()], key=lambda p: p.stat().st_mtime, reverse=True)
    if not candidates:
        print("[STATUS] 尚未找到任何训练批次目录。")
        return 0
    for d in candidates[:5]:
        ck, rec = read_json_with_backup(d / "checkpoint.json")
        if not ck:
            print(f"- {d.name}: 无检查点")
            continue
        lock_alive = False
        lp = d / "run.lock"
        if lp.exists():
            try:
                lock_alive = is_pid_alive(int(json.loads(lp.read_text(encoding="utf-8")).get("pid", -1)))
            except Exception:
                pass
        stage = ck.get("stage", "unknown")
        status_str = "运行中" if lock_alive else ("已完成" if ck.get("completed") else "已暂停/中断")
        print(
            f"- 批次 {d.name} | 状态: {status_str} | 阶段: {stage} | 档位: {ck.get('preset')} | "
            f"最后保存: {ck.get('updated_at', '-')} | 预计剩余: {ck.get('eta_str', '-')}"
        )
        rep = d / "portable_pack" / "report.html"
        if rep.exists():
            print(f"  报告路径: {rep.resolve()}")
    return 0


def run_preflight_checks(
    leader_cfg: Dict[str, Any],
    mandate_cfg: Dict[str, Any],
    richness_pool: Sequence[float],
) -> None:
    # 1. Verify zero-bonus MandateMLP is strictly equivalent to rule baseline (Task 46/50)
    w, _ = build_scenario(12345, richness_pool, force_type="supply_edge")
    z_net = MandateMLP(zero_init=True)
    w_rule = w.clone()
    w_zero = w.clone()
    r1 = w_rule.decide_mandate(0, "diplomat", 0, mode="rule")
    r2 = w_zero.decide_mandate(0, "diplomat", 0, mode="learned", mandate_net=z_net)
    assert r1["final_mandate"] == r2["final_mandate"] and r1["scores"] == r2["scores"], "零修正国策未与规则基线等价！"

    # 2. Verify illegal high-score candidate is strictly blocked (e.g. tech==8.0 cannot choose research)
    w_cap = FrontierJavaWorld(480.0)
    w_cap.factions[0].tech = 8.0
    cands = w_cap.evaluate_mandate_candidates(0, "scholar", 0)
    assert not cands["research"]["legal"], "满级科技仍被判为合法！"

    # 3. Verify crisis forced recover override
    w_cri = FrontierJavaWorld(480.0)
    w_cri.factions[0].army = 5.0
    rec_cri = w_cri.decide_mandate(0, "hawk", 0, mode="learned", mandate_net=z_net)
    assert rec_cri["final_mandate"] == "recover" and rec_cri["veto_reason"] == "crisis_forced_recover", "危机强制休养未生效！"


def main() -> int:
    signal.signal(signal.SIGINT, _handle_stop_signal)
    if hasattr(signal, "SIGTERM"):
        signal.signal(signal.SIGTERM, _handle_stop_signal)

    parser = argparse.ArgumentParser(description="《苍穹与灰烬》六领袖 + 国策 AI 联合批训工具")
    parser.add_argument("--pipeline", choices=["all", "leaders", "mandate"], default="all")
    parser.add_argument("--preset", choices=["smoke", "standard", "long"], default="standard")
    parser.add_argument("--profiles", type=str, default="", help="逗号分隔性格名，如 diplomat,hawk")
    parser.add_argument("--leaders-manifest", type=str, default="", help="复用已冻结领袖包的 manifest.json")
    parser.add_argument("--workers", type=int, default=1)
    parser.add_argument("--seed", type=int, default=0)
    parser.add_argument("--out", type=str, default="")
    parser.add_argument("--resume", type=str, default="auto", help="auto | none | 批次目录路径")
    parser.add_argument("--max-hours", type=float, default=0.0, help="最长运行小时数（0=不限）")
    parser.add_argument("--status", action="store_true", help="只读查看最近批次进度")
    parser.add_argument("--evaluate-only", action="store_true", help="仅重跑评估与报告导出")
    args = parser.parse_args()

    runs_root = SCRIPT_DIR / "runs"
    if args.status:
        return print_status(runs_root, args.out)

    leader_cfg, mandate_cfg = load_configs()
    base_seed = args.seed if args.seed > 0 else int(leader_cfg["base_seed"])
    workers = max(1, int(args.workers))
    start_time = time.time()
    deadline = (start_time + args.max_hours * 3600.0) if args.max_hours > 0.0 else None

    # Resolve target profiles (Task 45: partial profile run must not silently clone missing leaders into mandate)
    if args.profiles.strip():
        req_profs = [p.strip() for p in args.profiles.split(",") if p.strip()]
        for p in req_profs:
            if p not in PROFILES:
                print(f"[ERROR] 未知性格: {p}，可选: {', '.join(PROFILES)}")
                return 1
        if "balanced" not in req_profs:
            req_profs.insert(0, "balanced")
        if args.pipeline == "all" and len(req_profs) < len(PROFILES):
            print("[ERROR] 仅训练部分性格时请显式使用 --pipeline leaders（国策联合训练需要完整 6 领袖模型，禁止悄悄补齐）。")
            return 1
        target_profiles = req_profs
    else:
        target_profiles = list(PROFILES)

    # Locate optional read-only opponent policies (never modified)
    repo_root = SCRIPT_DIR.parent
    builtin_path = repo_root / "relic-ruin" / "src" / "main" / "resources" / "data" / "relic_ruin" / "ai" / "dark_forest_policy.json"
    if not builtin_path.is_file():
        builtin_path = SCRIPT_DIR / "dark_forest_policy_v1.json"
    root_cand_path = repo_root / "dark_forest_policy_mc.json"
    builtin_w = load_optional_weights(builtin_path)
    root_w = load_optional_weights(root_cand_path)

    # Load resource richness from generated_maps/ (read-only)
    maps_dir = SCRIPT_DIR / "generated_maps"
    richness_pool, maps_count = load_map_richness_values(maps_dir)

    leaders_manifest_hash = ""
    external_frozen_leaders: Dict[str, Dict[str, Any]] = {}
    if args.pipeline == "mandate":
        if not args.leaders_manifest:
            print("[ERROR] --pipeline mandate 必须提供 --leaders-manifest <冻结清单路径>")
            return 1
        lm_path = pathlib.Path(args.leaders_manifest)
        if not lm_path.is_file():
            print(f"[ERROR] 找不到领袖冻结清单: {lm_path}")
            return 1
        lm_data = json.loads(lm_path.read_text(encoding="utf-8"))
        if lm_data.get("rule_hash") != RULE_HASH:
            print(f"[ERROR] 冻结包规则哈希不匹配: {lm_data.get('rule_hash')} != {RULE_HASH}")
            return 1
        leaders_manifest_hash = file_sha256(lm_path)
        for p in PROFILES:
            p_file = lm_path.parent / "leaders" / f"{p}.json"
            if not p_file.is_file():
                print(f"[ERROR] 冻结包缺少领袖模型: {p_file}")
                return 1
            external_frozen_leaders[p] = json.loads(p_file.read_text(encoding="utf-8"))

    sig = compute_run_signature(
        args.pipeline, args.preset, target_profiles, base_seed,
        leader_cfg, mandate_cfg, richness_pool, leaders_manifest_hash,
    )

    # Resolve run directory & resume logic (Tasks 38 & 49)
    run_dir: Optional[pathlib.Path] = None
    state: Optional[Dict[str, Any]] = None
    if args.resume != "none":
        if args.resume == "auto":
            if runs_root.is_dir():
                for cand in sorted([p for p in runs_root.iterdir() if p.is_dir()], key=lambda p: p.stat().st_mtime, reverse=True):
                    ck, rec = read_json_with_backup(cand / "checkpoint.json")
                    if ck and ck.get("signature") == sig:
                        if ck.get("completed") and not args.evaluate_only:
                            rep = cand / "portable_pack" / "report.html"
                            print(f"[RESUME] 匹配到已完成同配置批次: {cand.name}")
                            print(f"[REPORT] {rep.resolve()}")
                            return 0
                        run_dir = cand
                        state = ck
                        if rec:
                            print(f"[WARN] 检测到最新检查点损坏，已自动回退到上一份完好备份 ({cand.name})。")
                        break
        else:
            cand = pathlib.Path(args.resume)
            ck, rec = read_json_with_backup(cand / "checkpoint.json")
            if not ck:
                print(f"[ERROR] 指定续跑目录无有效检查点: {cand}")
                return 1
            if ck.get("signature") != sig:
                print(f"[ERROR] 拒绝混跑：指定目录配置签名 ({ck.get('signature')}) 与当前参数 ({sig}) 不一致！")
                return 1
            run_dir = cand
            state = ck
            if rec:
                print(f"[WARN] 指定目录最新检查点损坏，已自动从备份恢复。")

    if run_dir is None:
        if args.out:
            run_dir = pathlib.Path(args.out)
        else:
            ts = datetime.datetime.now().strftime("%Y%m%d_%H%M%S")
            run_dir = runs_root / f"batch_{args.preset}_{args.pipeline}_{ts}_{sig[:6]}"
        run_dir.mkdir(parents=True, exist_ok=True)
        state = {
            "signature": sig,
            "pipeline": args.pipeline,
            "preset": args.preset,
            "base_seed": base_seed,
            "target_profiles": target_profiles,
            "maps_count": maps_count,
            "stage": "preflight",
            "completed": False,
            "updated_at": now_iso(),
            "eta_str": "计算中...",
            "leaders_progress": {},
            "frozen_leaders": external_frozen_leaders if args.pipeline == "mandate" else {},
            "leaders_fingerprint": "",
            "mandate_progress": {},
            "paired_eval": {},
        }
        atomic_write_json(run_dir / "resolved_config.json", {
            "leader_cfg": leader_cfg,
            "mandate_cfg": mandate_cfg,
            "runtime_args": vars(args),
            "rule_version": RULE_VERSION,
            "rule_hash": RULE_HASH,
            "maps_count": maps_count,
            "richness_pool": richness_pool,
        })

    lock_path = acquire_lock(run_dir)
    try:
        def save_ck(eta_str: str = "") -> None:
            assert state is not None
            state["updated_at"] = now_iso()
            if eta_str:
                state["eta_str"] = eta_str
            atomic_write_json(run_dir / "checkpoint.json", state, keep_backup=True)

        def check_budget_or_stop() -> bool:
            if STOP_REQUESTED:
                print("[PAUSE] 收到中断信号，已安全保存检查点退出。")
                save_ck("已暂停(信号)")
                return True
            if deadline is not None and time.time() >= deadline:
                print(f"[PAUSE] 已达 --max-hours ({args.max_hours}h) 时间预算，已保存检查点退出。")
                save_ck("已暂停(达时限)")
                return True
            return False

        # ----------------- STAGE 1: PREFLIGHT -----------------
        if state["stage"] == "preflight":
            print(f"[PREFLIGHT] 批次={run_dir.name} | 档位={args.preset} | 流水线={args.pipeline} | 进程={workers} | 地图={maps_count}张")
            run_preflight_checks(leader_cfg, mandate_cfg, richness_pool)
            state["stage"] = "mandate" if args.pipeline == "mandate" else "leaders"
            save_ck()

        l_pre = leader_cfg["presets"][args.preset]
        m_pre = mandate_cfg["presets"][args.preset]

        # ----------------- STAGE 2: LEADERS -----------------
        if state["stage"] == "leaders" and not args.evaluate_only:
            gens = int(l_pre["generations"])
            pop_sz = int(l_pre["population"])
            spg = int(l_pre["seeds_per_generation"])
            val_n = int(l_pre["validation_seeds"])
            restarts = int(l_pre["restarts"])
            ck_every = int(leader_cfg["checkpoint_every"])
            val_every = int(leader_cfg["validation_every"])

            val_seeds = [base_seed + 100000 + i for i in range(val_n)]

            # Initialize per-profile state if missing
            for p in target_profiles:
                if p not in state["leaders_progress"]:
                    init_rng = stable_rng("leader_init", base_seed, p, 0)
                    init_pop = [ActionMLP(init_rng).to_export_dict(None) for _ in range(pop_sz)]
                    state["leaders_progress"][p] = {
                        "restart": 0,
                        "gen": 0,
                        "population": init_pop,
                        "best_val_score": -1e9,
                        "best_gen": 0,
                        "best_weights": init_pop[0],
                        "done": False,
                    }

            total_steps = len(target_profiles) * restarts * gens
            done_steps = sum(
                (lp["restart"] * gens + lp["gen"]) if not lp["done"] else (restarts * gens)
                for lp in state["leaders_progress"].values()
            )
            t_stage = time.time()
            steps_this_run = 0

            with concurrent.futures.ProcessPoolExecutor(max_workers=workers) as ex:
                while True:
                    unfinished = [p for p in target_profiles if not state["leaders_progress"][p]["done"]]
                    if not unfinished:
                        break
                    for p in unfinished:
                        if check_budget_or_stop():
                            return 2
                        lp = state["leaders_progress"][p]
                        r_idx = lp["restart"]
                        g_idx = lp["gen"] + 1
                        train_seeds = [
                            int(stable_hash_int("train_seed", base_seed, r_idx, g_idx, k) % 90000) + 1000
                            for k in range(spg)
                        ]
                        tasks = [
                            {
                                "idx": i,
                                "weights": w,
                                "builtin_w": builtin_w,
                                "root_w": root_w,
                                "profile": p,
                                "seeds": train_seeds,
                                "richness_pool": richness_pool,
                                "leader_cfg": leader_cfg,
                                "mandate_cfg": mandate_cfg,
                            }
                            for i, w in enumerate(lp["population"])
                        ]
                        if workers == 1:
                            results = [_eval_leader_candidate_worker(t) for t in tasks]
                        else:
                            results = list(ex.map(_eval_leader_candidate_worker, tasks))
                        results.sort(key=lambda x: (-x[1], x[0]))

                        # Periodic or final validation tournament on top-2
                        new_champ = False
                        if g_idx == gens or g_idx % val_every == 0:
                            top2 = results[: min(2, len(results))]
                            val_tasks = [
                                {
                                    "idx": idx,
                                    "weights": lp["population"][idx],
                                    "builtin_w": builtin_w,
                                    "root_w": root_w,
                                    "profile": p,
                                    "seeds": val_seeds,
                                    "richness_pool": richness_pool,
                                    "leader_cfg": leader_cfg,
                                    "mandate_cfg": mandate_cfg,
                                }
                                for idx, _, _ in top2
                            ]
                            v_res = [_eval_leader_candidate_worker(t) for t in val_tasks] if workers == 1 else list(ex.map(_eval_leader_candidate_worker, val_tasks))
                            v_res.sort(key=lambda x: (-x[1], x[0]))
                            if v_res[0][1] > lp["best_val_score"]:
                                lp["best_val_score"] = v_res[0][1]
                                lp["best_gen"] = r_idx * gens + g_idx
                                lp["best_weights"] = lp["population"][v_res[0][0]]
                                new_champ = True

                        # Generate next population (top 1/4 elites + Gaussian mutation sigma 0.22 -> 0.06)
                        elite_n = max(1, pop_sz // 4)
                        elites = [ActionMLP(weights=lp["population"][idx]) for idx, _, _ in results[:elite_n]]
                        sigma = max(0.06, 0.22 - 0.16 * (g_idx / max(1, gens)))
                        mut_rng = stable_rng("leader_mut", base_seed, p, r_idx, g_idx)
                        next_pop = [e.to_export_dict(None) for e in elites]
                        while len(next_pop) < pop_sz:
                            parent = elites[mut_rng.randrange(len(elites))]
                            next_pop.append(parent.mutated(mut_rng, sigma=sigma).to_export_dict(None))
                        lp["population"] = next_pop
                        lp["gen"] = g_idx

                        if g_idx >= gens:
                            if r_idx + 1 < restarts:
                                lp["restart"] = r_idx + 1
                                lp["gen"] = 0
                                r_rng = stable_rng("leader_init", base_seed, p, lp["restart"])
                                lp["population"] = [ActionMLP(r_rng).to_export_dict(None) for _ in range(pop_sz)]
                            else:
                                lp["done"] = True

                        done_steps += 1
                        steps_this_run += 1
                        elapsed = max(0.001, time.time() - t_stage)
                        rate = steps_this_run / elapsed
                        rem_s = (total_steps - done_steps) / max(1e-6, rate)
                        eta_s = f"{rem_s/60.0:.1f} 分钟" if rem_s >= 60 else f"{rem_s:.0f} 秒"
                        if g_idx == 1 or g_idx == gens or g_idx % max(1, ck_every) == 0 or new_champ:
                            print(f"[LEADERS] {p:8s} R{r_idx+1}/{restarts} Gen {g_idx:3d}/{gens} | TrainTop={results[0][1]:6.2f} | BestVal={lp['best_val_score']:6.2f} | ETA={eta_s}")
                            save_ck(eta_s)

            state["stage"] = "freeze"
            save_ck()

        # ----------------- STAGE 3: FREEZE -----------------
        if state["stage"] == "freeze":
            frozen_dict: Dict[str, Dict[str, Any]] = {}
            hashes: Dict[str, str] = {}
            for p in target_profiles:
                raw_w = state["leaders_progress"][p]["best_weights"]
                q_net = ActionMLP(weights=raw_w).quantized_copy(5)
                frozen_dict[p] = q_net.to_export_dict(5)
                hashes[p] = q_net.sha256(5)
            state["frozen_leaders"] = frozen_dict
            state["leaders_fingerprint"] = hashlib.sha256(json.dumps(hashes, sort_keys=True).encode()).hexdigest()[:16]
            atomic_write_json(run_dir / "frozen_leaders_manifest.json", {
                "rule_version": RULE_VERSION,
                "rule_hash": RULE_HASH,
                "leaders_fingerprint": state["leaders_fingerprint"],
                "leader_hashes": hashes,
            })
            print(f"[FREEZE] 已冻结 {len(frozen_dict)} 份领袖模型（5位导出精度），指纹={state['leaders_fingerprint']}")
            state["stage"] = "mandate" if args.pipeline == "all" else "paired_eval"
            save_ck()

        # ----------------- STAGE 4: MANDATE -----------------
        if state["stage"] == "mandate" and not args.evaluate_only:
            m_gens = int(m_pre["generations"])
            m_pop = int(m_pre["population"])
            m_spg = int(m_pre["seeds_per_generation"])
            m_restarts = int(m_pre["restarts"])
            val_seeds = [base_seed + 200000 + i for i in range(int(l_pre["validation_seeds"]))]

            mp = state["mandate_progress"]
            if not mp:
                m_rng = stable_rng("mandate_init", base_seed, 0)
                # Gen 0 includes exact zero-bonus rule baseline at index 0 (Task 47)
                init_pop = [MandateMLP(zero_init=True).to_export_dict("", None)] + [
                    MandateMLP(m_rng).to_export_dict("", None) for _ in range(m_pop - 1)
                ]
                mp.update({
                    "restart": 0,
                    "gen": 0,
                    "population": init_pop,
                    "best_val_fit": 0.0,  # Zero-bonus baseline = 0.0 (rule baseline allowed to win!)
                    "best_gen": 0,
                    "best_weights": init_pop[0],
                    "done": False,
                })

            val_baseline = compute_mandate_rule_baseline(state["frozen_leaders"], val_seeds, richness_pool, leader_cfg, mandate_cfg)
            t_m = time.time()
            done_m = 0
            total_m = m_restarts * m_gens

            with concurrent.futures.ProcessPoolExecutor(max_workers=workers) as ex:
                while not mp["done"]:
                    if check_budget_or_stop():
                        return 2
                    r_idx = mp["restart"]
                    g_idx = mp["gen"] + 1
                    t_seeds = [int(stable_hash_int("mandate_seed", base_seed, r_idx, g_idx, k) % 90000) + 100000 for k in range(m_spg)]
                    t_base = compute_mandate_rule_baseline(state["frozen_leaders"], t_seeds, richness_pool, leader_cfg, mandate_cfg)

                    tasks = [
                        {
                            "idx": i,
                            "weights": w,
                            "frozen_leaders": state["frozen_leaders"],
                            "seeds": t_seeds,
                            "richness_pool": richness_pool,
                            "leader_cfg": leader_cfg,
                            "mandate_cfg": mandate_cfg,
                            "baseline_cache": t_base,
                        }
                        for i, w in enumerate(mp["population"])
                    ]
                    results = [_eval_mandate_candidate_worker(t) for t in tasks] if workers == 1 else list(ex.map(_eval_mandate_candidate_worker, tasks))
                    results.sort(key=lambda x: (-x[1], x[0]))

                    # Validate top-2 periodically & final gen
                    if g_idx == m_gens or g_idx % max(1, int(leader_cfg["validation_every"]) // 2) == 0:
                        top2 = results[: min(2, len(results))]
                        v_tasks = [
                            {
                                "idx": idx,
                                "weights": mp["population"][idx],
                                "frozen_leaders": state["frozen_leaders"],
                                "seeds": val_seeds,
                                "richness_pool": richness_pool,
                                "leader_cfg": leader_cfg,
                                "mandate_cfg": mandate_cfg,
                                "baseline_cache": val_baseline,
                            }
                            for idx, _, _ in top2
                        ]
                        v_res = [_eval_mandate_candidate_worker(t) for t in v_tasks] if workers == 1 else list(ex.map(_eval_mandate_candidate_worker, v_tasks))
                        v_res.sort(key=lambda x: (-x[1], x[0]))
                        if v_res[0][1] > mp["best_val_fit"]:
                            mp["best_val_fit"] = v_res[0][1]
                            mp["best_gen"] = r_idx * m_gens + g_idx
                            mp["best_weights"] = mp["population"][v_res[0][0]]

                    elite_n = max(1, m_pop // 4)
                    elites = [MandateMLP(weights=mp["population"][idx]) for idx, _, _ in results[:elite_n]]
                    sigma = max(0.04, 0.16 - 0.12 * (g_idx / max(1, m_gens)))
                    m_mut_rng = stable_rng("mandate_mut", base_seed, r_idx, g_idx)
                    next_pop = [e.to_export_dict("", None) for e in elites]
                    # Always preserve zero-bonus anchor in slot if needed
                    while len(next_pop) < m_pop:
                        parent = elites[m_mut_rng.randrange(len(elites))]
                        next_pop.append(parent.mutated(m_mut_rng, sigma=sigma).to_export_dict("", None))
                    mp["population"] = next_pop
                    mp["gen"] = g_idx
                    done_m += 1

                    if g_idx >= m_gens:
                        if r_idx + 1 < m_restarts:
                            mp["restart"] = r_idx + 1
                            mp["gen"] = 0
                            r_rng = stable_rng("mandate_init", base_seed, mp["restart"])
                            mp["population"] = [MandateMLP(zero_init=True).to_export_dict("", None)] + [
                                MandateMLP(r_rng).to_export_dict("", None) for _ in range(m_pop - 1)
                            ]
                        else:
                            mp["done"] = True

                    rem_s = (total_m - (r_idx * m_gens + g_idx)) / max(1e-6, done_m / max(0.001, time.time() - t_m))
                    eta_s = f"{rem_s/60.0:.1f} 分钟" if rem_s >= 60 else f"{rem_s:.0f} 秒"
                    print(f"[MANDATE] R{r_idx+1}/{m_restarts} Gen {g_idx:3d}/{m_gens} | TrainTopΔ={results[0][1]:+.3f} | BestValΔ={mp['best_val_fit']:+.3f} | ETA={eta_s}")
                    save_ck(eta_s)

            state["stage"] = "paired_eval"
            save_ck()

        # ----------------- STAGE 5: PAIRED BLIND EVAL -----------------
        if state["stage"] == "paired_eval" or args.evaluate_only:
            test_n = int(l_pre["test_seeds"])
            test_seeds = [base_seed + 500000 + i for i in range(test_n)]
            frozen_nets = {p: ActionMLP(weights=w) for p, w in state["frozen_leaders"].items()}
            opp_pool = build_opponent_pool(builtin_w, root_w)

            # 5A. Leader blind test vs Balanced (Task 37)
            bal_net = frozen_nets["balanced"]
            leader_gates: Dict[str, Any] = {}
            l_gates_cfg = leader_cfg["gates"]
            for p in target_profiles:
                p_net = frozen_nets[p]
                idles: List[float] = []
                sec_diffs: List[float] = []
                spec_gains: List[float] = []
                feasible_seeds = 0
                for s in test_seeds:
                    rot = [opp_pool[(s + k) % len(opp_pool)] for k in range(3)]
                    seed_feas = False
                    for seat in range(4):
                        ep_p = run_term_episode(s, seat, p, p_net, rot, richness_pool, leader_cfg, mandate_cfg, "rule")
                        ep_b = run_term_episode(s, seat, p, bal_net, rot, richness_pool, leader_cfg, mandate_cfg, "rule")
                        idles.append(ep_p["idle_fraction"])
                        sec_diffs.append(ep_p["metrics"]["security"] - ep_b["metrics"]["security"])
                        if ep_p["feasible"].get(p, True):
                            seed_feas = True
                            if p == "diplomat":
                                spec_gains.append(ep_p["metrics"]["trade"] - ep_b["metrics"]["trade"])
                            elif p == "pioneer":
                                spec_gains.append(ep_p["metrics"]["land"] - ep_b["metrics"]["land"])
                            elif p == "scholar":
                                spec_gains.append(ep_p["metrics"]["research"] - ep_b["metrics"]["research"])
                            elif p == "hawk":
                                spec_gains.append(ep_p["metrics"]["raid"] - ep_b["metrics"]["raid"])
                            elif p == "warden":
                                spec_gains.append(ep_p["warden_avg"] - ep_b["warden_avg"])
                    if seed_feas:
                        feasible_seeds += 1

                avg_idle = sum(idles) / max(1, len(idles))
                avg_sec_diff = sum(sec_diffs) / max(1, len(sec_diffs))
                avg_spec = sum(spec_gains) / max(1, len(spec_gains)) if spec_gains else 0.0

                if not l_pre["eligible_for_export"]:
                    qual, reason = False, "冒烟档仅验证流程"
                elif avg_idle > l_gates_cfg["max_idle_fraction"]:
                    qual, reason = False, f"空转率过高({avg_idle*100:.1f}%)"
                elif p != "balanced" and avg_sec_diff < -l_gates_cfg["max_security_drop_vs_balanced"]:
                    qual, reason = False, f"军力保障下降超限({avg_sec_diff:+.3f})"
                elif p != "balanced" and feasible_seeds < 10:
                    qual, reason = False, f"可行种子不足({feasible_seeds}<10)"
                elif p != "balanced" and avg_spec < l_gates_cfg["min_specialty_gain_vs_balanced"]:
                    qual, reason = False, f"专长提升不足({avg_spec:+.3f}<+0.05)"
                else:
                    qual, reason = True, "达标(待本地Java复核)"

                leader_gates[p] = {
                    "qualified": qual,
                    "idle_fraction": avg_idle,
                    "security_diff": avg_sec_diff,
                    "specialty_gain": avg_spec,
                    "feasible_seeds": feasible_seeds,
                    "reason": reason,
                }

            # 5B. Mandate blind test (Fixed vs Rule vs Learned) if all 6 leaders present
            mandate_gate: Dict[str, Any] = {"promoted": False, "reason": "未运行国策阶段"}
            paired_rows: List[Dict[str, Any]] = []
            handoff_res: Dict[str, Any] = {}

            if len(frozen_nets) == len(PROFILES) and args.pipeline in ("all", "mandate"):
                m_w = state.get("mandate_progress", {}).get("best_weights")
                m_net = MandateMLP(weights=m_w).quantized_copy(5) if m_w is not None else MandateMLP(zero_init=True)
                fit_cfg = mandate_cfg["fitness"]
                m_gates = mandate_cfg["gates"]

                seed_deltas: List[float] = []
                prof_dls: Dict[str, List[float]] = {p: [] for p in PROFILES}
                prof_cr: Dict[str, List[float]] = {p: [] for p in PROFILES}
                changed_cnt = 0

                for s in test_seeds:
                    s_fits: List[float] = []
                    for p in PROFILES:
                        for seat in range(4):
                            opp3 = [frozen_nets[PROFILES[(s + fid) % 6]] for fid in range(4) if fid != seat]
                            ep_fix = run_term_episode(s, seat, p, frozen_nets[p], opp3, richness_pool, leader_cfg, mandate_cfg, "fixed")
                            ep_rul = run_term_episode(s, seat, p, frozen_nets[p], opp3, richness_pool, leader_cfg, mandate_cfg, "rule")
                            ep_lrn = run_term_episode(s, seat, p, frozen_nets[p], opp3, richness_pool, leader_cfg, mandate_cfg, "learned", m_net)

                            dL = ep_lrn["leader_score"] - ep_rul["leader_score"]
                            dB = ep_lrn["common_score"] - ep_rul["common_score"]
                            fit_d = fit_cfg["leader_delta"] * dL + fit_cfg["common_delta"] * dB - fit_cfg["avoidable_reversal_cost"] * ep_lrn["avoidable_reversals"]
                            cr_d = ep_lrn["supply_crisis_fraction"] - ep_rul["supply_crisis_fraction"]
                            s_fits.append(fit_d)
                            prof_dls[p].append(dL)
                            prof_cr[p].append(cr_d)
                            if any(a["final_mandate"] != b["final_mandate"] for a, b in zip(ep_lrn["mandate_logs"], ep_rul["mandate_logs"])):
                                changed_cnt += 1
                            paired_rows.append({
                                "profile": p,
                                "seed": s,
                                "seat": seat,
                                "scenario_type": ep_rul["scenario_type"],
                                "fixed_score": ep_fix["leader_score"],
                                "rule_score": ep_rul["leader_score"],
                                "learned_score": ep_lrn["leader_score"],
                                "delta_vs_rule": fit_d,
                                "crisis_diff": cr_d,
                                "reversals": ep_lrn["avoidable_reversals"],
                            })
                    seed_deltas.append(sum(s_fits) / max(1, len(s_fits)))

                mean_fit, ci95 = mean_and_ci95(seed_deltas)
                min_dl = min(sum(v) / max(1, len(v)) for v in prof_dls.values())
                max_cr = max(sum(v) / max(1, len(v)) for v in prof_cr.values())

                if not l_pre["eligible_for_export"]:
                    prom, reason = False, "冒烟档仅验证流程，不自动晋级"
                elif changed_cnt == 0:
                    prom, reason = False, "学习版未改变任何国策决策，保留规则版"
                elif mean_fit <= m_gates["min_mean_delta"]:
                    prom, reason = False, f"平均适应度未优于规则版 ({mean_fit:+.3f} <= 0)"
                elif min_dl < -m_gates["max_profile_drop"]:
                    prom, reason = False, f"存在性格退步超限 ({min_dl:+.3f} < -{m_gates['max_profile_drop']})"
                elif max_cr > m_gates["max_crisis_rate_increase"]:
                    prom, reason = False, f"缺粮日增幅超限 ({max_cr*100:+.2f}%)"
                else:
                    prom, reason = True, f"通过全部晋级门槛 (Δ={mean_fit:+.3f} ± {ci95:.3f}，待本地Java复核)"

                mandate_gate = {
                    "promoted": prom,
                    "mean_fitness_delta": mean_fit,
                    "ci95": ci95,
                    "min_profile_dL": min_dl,
                    "max_crisis_increase": max_cr,
                    "changed_episodes": changed_cnt,
                    "reason": reason,
                }
                handoff_res = run_four_term_handoff(
                    frozen_nets, richness_pool, leader_cfg, mandate_cfg,
                    mandate_mode="learned" if prom else "rule",
                    mandate_net=m_net,
                    seed=base_seed + 99001,
                )

            state["paired_eval"] = {
                "leader_gates": leader_gates,
                "mandate_gate": mandate_gate,
                "paired_rows": paired_rows,
                "four_term_handoff": handoff_res,
            }
            state["stage"] = "package"
            save_ck()

        # ----------------- STAGE 6: PACKAGE -----------------
        if state["stage"] == "package" or args.evaluate_only:
            report_path = build_reports_and_package(run_dir, state, leader_cfg, mandate_cfg, richness_pool, builtin_w)
            state["completed"] = True
            state["stage"] = "done"
            save_ck("已完成")
            print(f"\n=== 联合训练流程完成 ({time.time() - start_time:.1f}s) ===")
            print(f"中文战报: {report_path.resolve()}")
            print(f"便携包目录: {(run_dir / 'portable_pack').resolve()}")
            any_qual = any(g.get("qualified") for g in state["paired_eval"].get("leader_gates", {}).values())
            if l_pre["eligible_for_export"] and not any_qual:
                return 3
            return 0
        return 0
    finally:
        release_lock(lock_path)


if __name__ == "__main__":
    sys.exit(main())
