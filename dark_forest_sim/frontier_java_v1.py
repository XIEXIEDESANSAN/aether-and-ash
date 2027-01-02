"""
frontier_java_v1: Exact Python mirror of Minecraft Java FrontierSandboxState + DarkForestBrain
+ Task 36 Term Scorer + Tasks 41-44 Deterministic Mandate Engine + Task 46 MandateMLP (24->12->1).

Pure Python standard library only (zero third-party dependencies) for Linux cloud & Windows portability.
"""
from __future__ import annotations

import copy
import hashlib
import json
import math
import pathlib
import random
from dataclasses import dataclass, field
from typing import Any, Dict, List, Optional, Sequence, Tuple

RULE_VERSION = "frontier_java_v1.0"

ACTIONS: List[str] = [
    "HIDE_SILENCE",
    "SCOUT_RECON",
    "EXPAND_MINE",
    "TECH_EXPLOSION",
    "DIPLOMACY_ALLY",
    "PREEMPTIVE_STRIKE",
]

ACTION_CN: List[str] = [
    "静默藏城",
    "隐蔽斥候",
    "扩张采矿",
    "技术爆炸",
    "外交结盟",
    "先发打击",
]

PROFILES: List[str] = ["balanced", "diplomat", "pioneer", "scholar", "hawk", "warden"]
MANDATES: List[str] = ["trade", "expand", "research", "retaliate", "recover"]
MANDATE_CN: Dict[str, str] = {
    "trade": "通商互市",
    "expand": "拓土开矿",
    "research": "秘法研学",
    "retaliate": "强硬反制",
    "recover": "休养生息",
}

MANDATE_FEATURES: List[str] = [
    "balanced", "diplomat", "pioneer", "scholar", "hawk", "warden",
    "trade", "expand", "research", "retaliate", "recover",
    "need", "feasibility", "preference", "progress", "is_current",
    "days_in_policy", "days_remaining", "supply_days", "army_loss",
    "world_stock", "relative_strength", "tech_gap", "trade_share",
]

# Exact Java racial traits: (expMult, techMult)
RACIAL_TRAITS: List[Tuple[str, str, float, float]] = [
    ("human_frontier", "人类边境领", 1.00, 1.00),
    ("deepforge_dwarf", "深炉矮人", 1.15, 1.15),
    ("starwood_elf", "星林精灵", 0.85, 1.25),
    ("ash_clan", "灰烬氏族", 1.25, 0.90),
]

# Profile preference matrix over the 5 mandates (Task 41)
PROFILE_MANDATE_PREF: Dict[str, Dict[str, float]] = {
    "balanced": {"trade": 0.60, "expand": 0.65, "research": 0.60, "retaliate": 0.45, "recover": 0.55},
    "diplomat": {"trade": 0.95, "expand": 0.45, "research": 0.55, "retaliate": 0.15, "recover": 0.60},
    "pioneer":  {"trade": 0.45, "expand": 0.95, "research": 0.50, "retaliate": 0.40, "recover": 0.45},
    "scholar":  {"trade": 0.55, "expand": 0.45, "research": 0.95, "retaliate": 0.20, "recover": 0.55},
    "hawk":     {"trade": 0.15, "expand": 0.55, "research": 0.50, "retaliate": 0.95, "recover": 0.30},
    "warden":   {"trade": 0.55, "expand": 0.40, "research": 0.45, "retaliate": 0.20, "recover": 0.95},
}

# Action logit modifier (±0.2, Task 46): mandate -> (boosted_action_idx, damped_action_idx)
MANDATE_ACTION_MOD: Dict[str, Tuple[int, int]] = {
    "trade":     (4, 5),  # +0.2 DIPLOMACY_ALLY, -0.2 PREEMPTIVE_STRIKE
    "expand":    (2, 0),  # +0.2 EXPAND_MINE, -0.2 HIDE_SILENCE
    "research":  (3, 5),  # +0.2 TECH_EXPLOSION, -0.2 PREEMPTIVE_STRIKE
    "retaliate": (5, 4),  # +0.2 PREEMPTIVE_STRIKE, -0.2 DIPLOMACY_ALLY
    "recover":   (0, 5),  # +0.2 HIDE_SILENCE, -0.2 PREEMPTIVE_STRIKE
}


def clip01(v: float) -> float:
    if not math.isfinite(v):
        return 0.0
    if v < 0.0:
        return 0.0
    if v > 1.0:
        return 1.0
    return v


def stable_hash_int(*parts: Any) -> int:
    h = hashlib.blake2b(digest_size=8)
    for p in parts:
        h.update(str(p).encode("utf-8"))
        h.update(b"|")
    return int.from_bytes(h.digest(), "big")


def stable_rng(*parts: Any) -> random.Random:
    return random.Random(stable_hash_int(*parts))


def compute_rule_hash() -> str:
    payload = {
        "rule_version": RULE_VERSION,
        "actions": ACTIONS,
        "profiles": PROFILES,
        "mandates": MANDATES,
        "features": MANDATE_FEATURES,
        "racial_traits": RACIAL_TRAITS,
        "mandate_action_mod": MANDATE_ACTION_MOD,
    }
    raw = json.dumps(payload, sort_keys=True, ensure_ascii=False).encode("utf-8")
    return hashlib.sha256(raw).hexdigest()[:16]


RULE_HASH = compute_rule_hash()


# ---------------------------------------------------------------------------
# Neural Models: ActionMLP (12->16->6) and MandateMLP (24->12->1)
# ---------------------------------------------------------------------------
class ActionMLP:
    IN_DIM = 12
    HID_DIM = 16
    OUT_DIM = 6

    def __init__(self, rng: Optional[random.Random] = None, weights: Optional[Dict[str, Any]] = None):
        if weights is not None:
            self.w1 = [[float(v) for v in row] for row in weights["w1"]]
            self.b1 = [float(v) for v in weights["b1"]]
            self.w2 = [[float(v) for v in row] for row in weights["w2"]]
            self.b2 = [float(v) for v in weights["b2"]]
        else:
            r = rng or random.Random(0)
            self.w1 = [[r.gauss(0.0, 0.45) for _ in range(self.IN_DIM)] for _ in range(self.HID_DIM)]
            self.b1 = [r.gauss(0.0, 0.10) for _ in range(self.HID_DIM)]
            self.w2 = [[r.gauss(0.0, 0.45) for _ in range(self.HID_DIM)] for _ in range(self.OUT_DIM)]
            self.b2 = [r.gauss(0.0, 0.10) for _ in range(self.OUT_DIM)]

    @classmethod
    def from_json_file(cls, path: pathlib.Path) -> "ActionMLP":
        data = json.loads(path.read_text(encoding="utf-8"))
        if data.get("actions") != ACTIONS:
            raise ValueError(f"Action order mismatch in {path}")
        return cls(weights=data)

    def logits(self, obs: Sequence[float]) -> List[float]:
        h = [
            math.tanh(self.b1[i] + sum(self.w1[i][j] * obs[j] for j in range(self.IN_DIM)))
            for i in range(self.HID_DIM)
        ]
        return [
            self.b2[k] + sum(self.w2[k][i] * h[i] for i in range(self.HID_DIM))
            for k in range(self.OUT_DIM)
        ]

    def act(self, obs: Sequence[float], mandate: Optional[str] = None, action_bonus: float = 0.2) -> Tuple[int, List[float]]:
        sc = self.logits(obs)
        if mandate and mandate in MANDATE_ACTION_MOD and action_bonus > 0.0:
            boost_idx, damp_idx = MANDATE_ACTION_MOD[mandate]
            sc = list(sc)
            sc[boost_idx] += action_bonus
            sc[damp_idx] -= action_bonus
        best = 0
        best_val = sc[0]
        for k in range(1, self.OUT_DIM):
            if sc[k] > best_val:
                best_val = sc[k]
                best = k
        return best, sc

    def mutated(self, rng: random.Random, sigma: float = 0.18) -> "ActionMLP":
        return ActionMLP(weights={
            "w1": [[v + rng.gauss(0.0, sigma) for v in row] for row in self.w1],
            "b1": [v + rng.gauss(0.0, sigma) for v in self.b1],
            "w2": [[v + rng.gauss(0.0, sigma) for v in row] for row in self.w2],
            "b2": [v + rng.gauss(0.0, sigma) for v in self.b2],
        })

    def to_export_dict(self, round_digits: Optional[int] = 5) -> Dict[str, Any]:
        def fmt(v: float) -> float:
            return round(v, round_digits) if round_digits is not None else float(v)

        return {
            "schema_version": 1,
            "architecture": "12->16(tanh)->6",
            "actions": list(ACTIONS),
            "w1": [[fmt(v) for v in row] for row in self.w1],
            "b1": [fmt(v) for v in self.b1],
            "w2": [[fmt(v) for v in row] for row in self.w2],
            "b2": [fmt(v) for v in self.b2],
        }

    def quantized_copy(self, round_digits: int = 5) -> "ActionMLP":
        return ActionMLP(weights=self.to_export_dict(round_digits=round_digits))

    def sha256(self, round_digits: Optional[int] = 5) -> str:
        raw = json.dumps(self.to_export_dict(round_digits=round_digits), sort_keys=True).encode("utf-8")
        return hashlib.sha256(raw).hexdigest()[:16]


class RuleActionOpponent:
    """Exact mirror of Java DarkForestBrain.predictFallback."""

    def logits(self, obs: Sequence[float]) -> List[float]:
        chosen = self.predict_fallback(obs)
        return [1.0 if i == chosen else 0.0 for i in range(6)]

    @staticmethod
    def predict_fallback(obs: Sequence[float]) -> int:
        army = obs[1]
        res = obs[2]
        tech = obs[3]
        exposure = obs[4]
        world_res = obs[5]
        vis = obs[6]
        enemy_army = obs[7]
        enemy_tech = obs[8]
        rel = obs[9]
        if exposure > 0.72 and army < 0.25:
            return 0
        if res < 0.12 and world_res > 0.08:
            return 2
        if army > 0.15 and rel < -0.15 and army > enemy_army * 1.25 + 0.08:
            return 5
        if res >= 0.15 and tech < enemy_tech + 0.05:
            return 3
        if enemy_army > army * 1.20 and rel > -0.50:
            return 4
        if vis < 0.35:
            return 1
        return 2 if world_res > 0.05 else 0

    def act(self, obs: Sequence[float], mandate: Optional[str] = None, action_bonus: float = 0.2) -> Tuple[int, List[float]]:
        sc = self.logits(obs)
        if mandate and mandate in MANDATE_ACTION_MOD and action_bonus > 0.0:
            b, d = MANDATE_ACTION_MOD[mandate]
            sc = list(sc)
            sc[b] += action_bonus
            sc[d] -= action_bonus
        best = max(range(6), key=lambda k: sc[k])
        return best, sc


class MandateMLP:
    """Shared residual mandate scorer: 24 -> 12(tanh) -> 1 -> 20 * tanh(raw)."""
    IN_DIM = 24
    HID_DIM = 12
    OUT_DIM = 1

    def __init__(self, rng: Optional[random.Random] = None, weights: Optional[Dict[str, Any]] = None, zero_init: bool = False):
        if weights is not None:
            self.w1 = [[float(v) for v in row] for row in weights["w1"]]
            self.b1 = [float(v) for v in weights["b1"]]
            self.w2 = [float(v) for v in weights["w2"]]
            self.b2 = float(weights["b2"])
        elif zero_init:
            self.w1 = [[0.0 for _ in range(self.IN_DIM)] for _ in range(self.HID_DIM)]
            self.b1 = [0.0 for _ in range(self.HID_DIM)]
            self.w2 = [0.0 for _ in range(self.HID_DIM)]
            self.b2 = 0.0
        else:
            r = rng or random.Random(0)
            self.w1 = [[r.gauss(0.0, 0.25) for _ in range(self.IN_DIM)] for _ in range(self.HID_DIM)]
            self.b1 = [r.gauss(0.0, 0.05) for _ in range(self.HID_DIM)]
            self.w2 = [r.gauss(0.0, 0.25) for _ in range(self.HID_DIM)]
            self.b2 = r.gauss(0.0, 0.05)

    def raw_output(self, feats: Sequence[float]) -> float:
        h = [
            math.tanh(self.b1[i] + sum(self.w1[i][j] * feats[j] for j in range(self.IN_DIM)))
            for i in range(self.HID_DIM)
        ]
        return self.b2 + sum(self.w2[i] * h[i] for i in range(self.HID_DIM))

    def bonus(self, feats: Sequence[float], max_bonus: float = 20.0) -> float:
        return max_bonus * math.tanh(self.raw_output(feats))

    def mutated(self, rng: random.Random, sigma: float = 0.14) -> "MandateMLP":
        return MandateMLP(weights={
            "w1": [[v + rng.gauss(0.0, sigma) for v in row] for row in self.w1],
            "b1": [v + rng.gauss(0.0, sigma) for v in self.b1],
            "w2": [v + rng.gauss(0.0, sigma) for v in self.w2],
            "b2": self.b2 + rng.gauss(0.0, sigma),
        })

    def to_export_dict(
        self,
        leaders_fingerprint: str = "",
        round_digits: Optional[int] = 5,
    ) -> Dict[str, Any]:
        def fmt(v: float) -> float:
            return round(v, round_digits) if round_digits is not None else float(v)

        return {
            "schema_version": 1,
            "model_kind": "mandate_residual_v1",
            "architecture": [24, 12, 1],
            "activation": "tanh",
            "max_bonus": 20.0,
            "rule_version": RULE_VERSION,
            "rule_hash": RULE_HASH,
            "leaders_fingerprint": leaders_fingerprint,
            "profiles": list(PROFILES),
            "mandates": list(MANDATES),
            "features": list(MANDATE_FEATURES),
            "w1": [[fmt(v) for v in row] for row in self.w1],
            "b1": [fmt(v) for v in self.b1],
            "w2": [fmt(v) for v in self.w2],
            "b2": fmt(self.b2),
        }

    def quantized_copy(self, round_digits: int = 5) -> "MandateMLP":
        return MandateMLP(weights=self.to_export_dict(round_digits=round_digits))

    def sha256(self, leaders_fingerprint: str = "", round_digits: Optional[int] = 5) -> str:
        raw = json.dumps(self.to_export_dict(leaders_fingerprint, round_digits), sort_keys=True).encode("utf-8")
        return hashlib.sha256(raw).hexdigest()[:16]


# ---------------------------------------------------------------------------
# World State & Exact Java FrontierSandboxState Mechanics
# ---------------------------------------------------------------------------
@dataclass
class FactionState:
    index: int
    id: str
    display_name: str
    territory: float = 2.5
    army: float = 20.0
    resources: float = 35.0
    tech: float = 1.0
    exposure: float = 0.20
    last_action: int = 0
    player_reputation: int = 0

    def composite_power(self) -> float:
        return self.army * (1.0 + self.tech * 0.4)


@dataclass
class MandateTracker:
    current_mandate: str = "expand"
    current_target: int = -1
    days_in_policy: int = 0
    pending_candidate: Optional[str] = None
    pending_streak: int = 0
    last_voluntary_mandate: Optional[str] = None
    prev_voluntary_mandate: Optional[str] = None
    avoidable_reversals: int = 0
    autonomous_days: int = 0
    rule_vetoes: int = 0
    crisis_overrides: int = 0
    switches: int = 0
    history: List[Dict[str, Any]] = field(default_factory=list)


class FrontierJavaWorld:
    """Exact mirror of Java FrontierSandboxState with deterministic mandate governance."""

    def __init__(self, max_world_resources: float = 480.0):
        self.sim_day: int = 0
        self.max_world_resources: float = float(max_world_resources)
        self.world_resources_left: float = float(max_world_resources)
        self.evo_mult: float = 1.0
        self.dip_mult: float = 1.0
        init_reps = [10, 5, 5, -20]
        self.factions: List[FactionState] = [
            FactionState(i, RACIAL_TRAITS[i][0], RACIAL_TRAITS[i][1], player_reputation=init_reps[i])
            for i in range(4)
        ]
        self.relations: List[List[float]] = [[1.0 if i == j else 0.0 for j in range(4)] for i in range(4)]
        self.set_relation(0, 1, 0.28)
        self.set_relation(0, 2, 0.10)
        self.set_relation(0, 3, -0.45)
        self.set_relation(1, 2, -0.10)
        self.set_relation(1, 3, -0.58)
        self.set_relation(2, 3, -0.35)
        self.prev_army: List[float] = [f.army for f in self.factions]
        self.mandates: List[MandateTracker] = [MandateTracker() for _ in range(4)]
        self.supply_schedule: Dict[int, List[Tuple[int, float, float]]] = {}  # day -> [(faction_idx, +res, +army)]

    def clone(self) -> "FrontierJavaWorld":
        return copy.deepcopy(self)

    def get_relation(self, a: int, b: int) -> float:
        if a == b:
            return 1.0
        return self.relations[a][b]

    def set_relation(self, a: int, b: int, value: float) -> None:
        if a == b:
            return
        clamped = max(-1.0, min(1.0, float(value)))
        self.relations[a][b] = clamped
        self.relations[b][a] = clamped

    def adjust_relation(self, a: int, b: int, delta: float) -> None:
        self.set_relation(a, b, self.get_relation(a, b) + delta)

    def pick_primary_rival(self, fid: int) -> int:
        worst = (fid + 1) % 4
        lowest = float("inf")
        for f in self.factions:
            if f.index == fid:
                continue
            score = self.get_relation(fid, f.index) - f.exposure * 0.2
            if score < lowest:
                lowest = score
                worst = f.index
        return worst

    def pick_best_diplomatic_partner(self, fid: int) -> int:
        best = (fid + 1) % 4
        best_rel = -2.0
        for f in self.factions:
            if f.index == fid:
                continue
            r = self.get_relation(fid, f.index)
            if r > best_rel:
                best_rel = r
                best = f.index
        return best

    def get_observation(self, fid: int) -> List[float]:
        me = self.factions[fid]
        other = self.factions[self.pick_primary_rival(fid)]
        rel = self.get_relation(fid, other.index)
        return [
            min(1.0, me.territory / 12.0),
            min(1.0, me.army / 120.0),
            min(1.0, me.resources / 120.0),
            min(1.0, me.tech / 8.0),
            me.exposure,
            self.world_resources_left / max(1.0, self.max_world_resources),
            1.0 if other.exposure > 0.35 else 0.3,
            min(1.0, other.army / 120.0),
            min(1.0, other.tech / 8.0),
            rel,
            1.0 if rel >= 0.55 else 0.0,
            min(1.0, self.sim_day / 90.0),
        ]

    @staticmethod
    def regular_upkeep(f: FactionState) -> float:
        return f.army * 0.13 + f.territory * 0.28

    # -----------------------------------------------------------------------
    # Task 41-44 & Task 46: Unified Mandate Rule Engine + 24-dim Features
    # -----------------------------------------------------------------------
    def evaluate_mandate_candidates(
        self,
        fid: int,
        profile: str,
        day_in_term: int,
        term_days: int = 12,
    ) -> Dict[str, Dict[str, Any]]:
        """
        Determines legality, target, (need, feasibility, preference, progress),
        24-dim feature vector, and base rule_score for all 5 mandates.
        """
        me = self.factions[fid]
        rival_idx = self.pick_primary_rival(fid)
        rival = self.factions[rival_idx]
        partner_idx = self.pick_best_diplomatic_partner(fid)
        tracker = self.mandates[fid]

        upkeep = self.regular_upkeep(me)
        supply_days = 1.0 if upkeep <= 1e-6 else clip01((me.resources / upkeep) / 5.0)
        prev_a = self.prev_army[fid]
        army_loss = 0.0 if day_in_term <= 0 or prev_a <= 1e-6 else clip01(max(0.0, prev_a - me.army) / prev_a)
        world_stock = 0.0 if self.max_world_resources <= 0.0 else clip01(self.world_resources_left / self.max_world_resources)

        rival_visible = rival.exposure > 0.35 or self.get_relation(fid, rival_idx) < -0.15
        if rival_visible and (me.army + rival.army) > 1e-6:
            rel_strength = clip01(me.army / (me.army + rival.army))
            tech_gap = clip01((rival.tech - me.tech + 8.0) / 16.0)
        else:
            rel_strength = 0.5
            tech_gap = 0.5

        trade_partners = sum(1 for j in range(4) if j != fid and self.get_relation(fid, j) >= 0.20)
        trade_share = clip01(trade_partners / 3.0)
        days_in_pol = clip01(tracker.days_in_policy / 12.0)
        days_rem = clip01(max(1, term_days - day_in_term) / 12.0)

        results: Dict[str, Dict[str, Any]] = {}
        for m in MANDATES:
            legal = True
            target = -1
            need = 0.0
            feas = 0.0
            prog = 0.0

            if m == "trade":
                # Legal if at least one non-max-relation partner exists
                best_p = -1
                best_r = -2.0
                for j in range(4):
                    if j == fid:
                        continue
                    r = self.get_relation(fid, j)
                    if r < 0.95 and r > best_r:
                        best_r = r
                        best_p = j
                if tracker.current_mandate == "trade" and tracker.current_target in (0, 1, 2, 3) and tracker.current_target != fid:
                    if self.get_relation(fid, tracker.current_target) < 0.95:
                        best_p = tracker.current_target
                        best_r = self.get_relation(fid, best_p)
                if best_p < 0:
                    legal = False
                else:
                    target = best_p
                    need = clip01(1.0 - trade_partners / 3.0)
                    feas = clip01((best_r + 1.0) / 2.0)
                    prog = clip01(max(0.0, best_r + 0.15) / 0.70)

            elif m == "expand":
                if self.world_resources_left <= 1.0 or me.territory >= 14.0 - 1e-4:
                    legal = False
                else:
                    need = clip01((14.0 - me.territory) / 12.0)
                    feas = clip01(world_stock * 0.8 + (1.0 - me.exposure) * 0.2)
                    prog = clip01(me.territory / 14.0)

            elif m == "research":
                if me.tech >= 8.0 - 1e-4:
                    legal = False
                else:
                    need = clip01((8.0 - me.tech) / 7.0 * 0.6 + tech_gap * 0.4)
                    feas = clip01(me.resources / 24.0)
                    prog = clip01((me.tech - 1.0) / 7.0)

            elif m == "retaliate":
                # Legal if army >= 8 and there is a valid non-allied rival (or low world resources)
                rel = self.get_relation(fid, rival_idx)
                can_strike = me.army >= 8.0 and (rel < 0.55 or self.world_resources_left <= self.max_world_resources * 0.15)
                if not can_strike:
                    legal = False
                else:
                    target = tracker.current_target if (tracker.current_mandate == "retaliate" and tracker.current_target >= 0 and tracker.current_target != fid) else rival_idx
                    need = clip01(max(0.0, -rel) * 0.65 + (1.0 - world_stock) * 0.35)
                    feas = clip01(rel_strength)
                    prog = clip01(1.0 - (self.factions[target].army / 120.0))

            elif m == "recover":
                # Always legal fallback
                legal = True
                need = clip01((1.0 - supply_days) * 0.55 + me.exposure * 0.25 + army_loss * 0.20)
                feas = 1.0
                prog = clip01(supply_days * 0.6 + (1.0 - me.exposure) * 0.4)

            pref = PROFILE_MANDATE_PREF.get(profile, PROFILE_MANDATE_PREF["balanced"])[m]
            is_curr = 1.0 if tracker.current_mandate == m else 0.0

            feats: List[float] = (
                [1.0 if p == profile else 0.0 for p in PROFILES]
                + [1.0 if mm == m else 0.0 for mm in MANDATES]
                + [
                    clip01(need),
                    clip01(feas),
                    clip01(pref),
                    clip01(prog),
                    is_curr,
                    days_in_pol,
                    days_rem,
                    supply_days,
                    army_loss,
                    world_stock,
                    rel_strength,
                    tech_gap,
                    trade_share,
                ]
            )
            rule_score = 40.0 * feats[11] + 30.0 * feats[12] + 20.0 * feats[13] + 10.0 * feats[14]
            results[m] = {
                "legal": legal,
                "target": target,
                "features": feats,
                "rule_score": rule_score,
            }
        return results

    def decide_mandate(
        self,
        fid: int,
        profile: str,
        day_in_term: int,
        term_days: int = 12,
        mode: str = "rule",  # "fixed" | "rule" | "learned"
        mandate_net: Optional[MandateMLP] = None,
        min_days: int = 3,
        required_lead: float = 15.0,
        consecutive_reviews: int = 2,
        max_bonus: float = 20.0,
    ) -> Dict[str, Any]:
        """
        Consistent mandate selection shared by training, evaluation, and Java parity fixtures.
        """
        me = self.factions[fid]
        tracker = self.mandates[fid]
        candidates = self.evaluate_mandate_candidates(fid, profile, day_in_term, term_days)
        upkeep = self.regular_upkeep(me)
        crisis = (upkeep > 0.0 and me.resources < upkeep) or (me.army < 8.0)

        # Score legal candidates ONLY (illegal candidates are strictly excluded)
        scored: List[Tuple[str, float, float, float]] = []
        for idx, m in enumerate(MANDATES):
            info = candidates[m]
            if not info["legal"]:
                continue
            r_sc = info["rule_score"]
            bonus = mandate_net.bonus(info["features"], max_bonus=max_bonus) if (mode == "learned" and mandate_net is not None) else 0.0
            total = r_sc + bonus
            scored.append((m, total, r_sc, bonus))

        # Tie-break: higher total -> current mandate -> config order
        def sort_key(item: Tuple[str, float, float, float]) -> Tuple[float, int, int]:
            m_name, tot, _, _ = item
            return (tot, 1 if m_name == tracker.current_mandate else 0, -MANDATES.index(m_name))

        scored.sort(key=sort_key, reverse=True)
        model_best = scored[0][0]
        score_map = {m: tot for m, tot, _, _ in scored}

        final_mandate = tracker.current_mandate
        veto_reason = ""
        autonomous = False
        switched = False

        # 1. Crisis forced recover override (all modes obey emergency protection)
        if crisis:
            final_mandate = "recover"
            veto_reason = "crisis_forced_recover"
            tracker.crisis_overrides += 1
            tracker.pending_candidate = None
            tracker.pending_streak = 0
            if final_mandate != tracker.current_mandate:
                tracker.days_in_policy = 0
                switched = True
        elif mode == "fixed":
            # Keep initial mandate unless invalid -> recover
            if not candidates[tracker.current_mandate]["legal"]:
                final_mandate = "recover"
                veto_reason = "fixed_invalid_fallback"
                tracker.days_in_policy = 0
                switched = True
            else:
                final_mandate = tracker.current_mandate
        else:
            # Rule or Learned mode
            curr_valid = tracker.current_mandate in score_map
            if not curr_valid:
                final_mandate = model_best
                veto_reason = "current_invalid_reselect"
                tracker.days_in_policy = 0
                tracker.pending_candidate = None
                tracker.pending_streak = 0
                switched = True
            else:
                autonomous = True
                tracker.autonomous_days += 1
                if model_best == tracker.current_mandate:
                    final_mandate = tracker.current_mandate
                    tracker.pending_candidate = None
                    tracker.pending_streak = 0
                else:
                    lead = score_map[model_best] - score_map[tracker.current_mandate]
                    if tracker.days_in_policy < min_days:
                        final_mandate = tracker.current_mandate
                        veto_reason = "min_days_lock"
                        tracker.rule_vetoes += 1
                        tracker.pending_candidate = None
                        tracker.pending_streak = 0
                    elif lead < required_lead:
                        final_mandate = tracker.current_mandate
                        veto_reason = "lead_below_threshold"
                        tracker.rule_vetoes += 1
                        tracker.pending_candidate = None
                        tracker.pending_streak = 0
                    else:
                        if tracker.pending_candidate == model_best:
                            tracker.pending_streak += 1
                        else:
                            tracker.pending_candidate = model_best
                            tracker.pending_streak = 1

                        if tracker.pending_streak >= consecutive_reviews:
                            # Voluntary switch confirmed! Check A->B->A avoidable reversal
                            old_m = tracker.current_mandate
                            if tracker.prev_voluntary_mandate == model_best and tracker.last_voluntary_mandate == old_m:
                                tracker.avoidable_reversals += 1
                            tracker.prev_voluntary_mandate = old_m
                            tracker.last_voluntary_mandate = model_best

                            final_mandate = model_best
                            tracker.days_in_policy = 0
                            tracker.pending_candidate = None
                            tracker.pending_streak = 0
                            tracker.switches += 1
                            switched = True
                        else:
                            final_mandate = tracker.current_mandate
                            veto_reason = "forecast_review_pending"
                            tracker.rule_vetoes += 1

        tracker.current_mandate = final_mandate
        tracker.current_target = candidates[final_mandate]["target"]
        tracker.days_in_policy += 1

        rec = {
            "day": self.sim_day + 1,
            "day_in_term": day_in_term,
            "model_suggestion": model_best,
            "final_mandate": final_mandate,
            "veto_reason": veto_reason,
            "target": tracker.current_target,
            "autonomous": autonomous,
            "switched": switched,
            "crisis": crisis,
            "scores": {m: round(t, 3) for m, t, _, _ in scored},
        }
        tracker.history.append(rec)
        return rec

    def step_day(
        self,
        policies: Sequence[Any],
        mandates_active: Sequence[Optional[str]],
        action_bonus: float = 0.2,
    ) -> List[Dict[str, Any]]:
        """
        Executes 1 exact Java daily tick for all 4 factions in order 0..3.
        Returns per-faction settlement telemetry needed for Task 36 scoring & parity checks.
        """
        self.prev_army = [f.army for f in self.factions]
        self.sim_day += 1

        # Apply locked external player supply events scheduled for this day (Task 47)
        if self.sim_day in self.supply_schedule:
            for f_idx, add_res, add_army in self.supply_schedule[self.sim_day]:
                self.factions[f_idx].resources = min(120.0, self.factions[f_idx].resources + add_res)
                self.factions[f_idx].army = min(120.0, self.factions[f_idx].army + add_army)

        # 1. Anti-Snowball Coalition check
        total_pow = sum(f.composite_power() for f in self.factions)
        for hegemon in self.factions:
            avg_others = (total_pow - hegemon.composite_power()) / 3.0
            if avg_others > 10.0 and hegemon.composite_power() > avg_others * 1.45:
                for other in self.factions:
                    if other.index == hegemon.index:
                        continue
                    self.adjust_relation(other.index, hegemon.index, -0.22 * self.dip_mult)
                    for ally in self.factions:
                        if ally.index > other.index and ally.index != hegemon.index:
                            self.adjust_relation(other.index, ally.index, 0.18 * self.dip_mult)
                break

        # 2. Passive Trade Pact dividends
        for i in range(4):
            for j in range(i + 1, 4):
                if self.get_relation(i, j) >= 0.20:
                    self.factions[i].resources += 2.5
                    self.factions[j].resources += 2.5

        day_events: List[Dict[str, Any]] = []
        for fid in range(4):
            me = self.factions[fid]
            other_idx = self.pick_primary_rival(fid)
            other = self.factions[other_idx]
            exp_mult = RACIAL_TRAITS[fid][2]
            tech_mult = RACIAL_TRAITS[fid][3] * self.evo_mult

            obs = self.get_observation(fid)
            rel = self.get_relation(fid, other_idx)
            raw_act, logits = policies[fid].act(obs, mandate=mandates_active[fid], action_bonus=action_bonus)
            act = raw_act
            overridden = False
            if act == 5 and (me.army < 8.0 or (rel >= 0.55 and self.world_resources_left > self.max_world_resources * 0.15)):
                act = 3 if me.resources >= 14.0 else 2
                overridden = True
            me.last_action = act

            reg_upkeep = self.regular_upkeep(me)
            upkeep = reg_upkeep * (0.55 if act == 0 else 1.0)
            res_before_upkeep = me.resources
            me.resources = max(0.0, me.resources - upkeep)

            idle = False
            failed_raid = False
            raid_success_target = -1
            raid_loot = 0.0
            action_target = other_idx

            if act == 0:  # HIDE_SILENCE
                me.exposure = max(0.05, me.exposure - 0.12)
                h = min(self.world_resources_left, 3.5)
                self.world_resources_left -= h
                me.resources += h
                # Silence is effective if it saves upkeep or reduces exposure or harvests
                if reg_upkeep <= 0.01 and h <= 0.01:
                    idle = True
            elif act == 1:  # SCOUT_RECON
                me.exposure = min(1.0, me.exposure + 0.04)
                # In current Java rules, scout reveals no hidden intel -> idle
                idle = True
            elif act == 2:  # EXPAND_MINE
                me.exposure = min(1.0, me.exposure + 0.13)
                c = min(self.world_resources_left, 10.0 * exp_mult)
                self.world_resources_left -= c
                me.resources += c
                if c > 1.0:
                    me.territory = min(14.0, me.territory + 0.55 * exp_mult)
                    me.army = min(120.0, me.army + 2.6 * exp_mult)
                else:
                    idle = True
            elif act == 3:  # TECH_EXPLOSION
                if me.resources >= 12.0 and me.tech < 8.0 - 1e-4:
                    me.resources -= 12.0
                    me.exposure = min(1.0, me.exposure + 0.15)
                    me.tech = min(8.0, me.tech + 0.52 * tech_mult)
                else:
                    idle = True
            elif act == 4:  # DIPLOMACY_ALLY
                partner_idx = self.pick_best_diplomatic_partner(fid)
                action_target = partner_idx
                old_r = self.get_relation(fid, partner_idx)
                self.adjust_relation(fid, partner_idx, 0.18 * self.dip_mult)
                if self.get_relation(fid, partner_idx) <= old_r + 1e-4:
                    idle = True
            elif act == 5:  # PREEMPTIVE_STRIKE
                me.exposure = min(1.0, me.exposure + 0.20)
                self.set_relation(fid, other_idx, min(rel - 0.45, -0.60))
                atk = me.composite_power()
                def_p = other.composite_power() * (1.1 - other.exposure * 0.25)
                if atk > def_p:
                    loot = other.resources * 0.38
                    other.resources -= loot
                    me.resources += loot
                    other.army = max(6.0, other.army * 0.74)
                    me.army = max(6.0, me.army * 0.88)
                    raid_success_target = other_idx
                    raid_loot = loot
                    if loot <= 0.5:
                        idle = True
                else:
                    me.army = max(6.0, me.army * 0.72)
                    failed_raid = True

            next_upkeep = self.regular_upkeep(me)
            supply_crisis = me.resources < next_upkeep
            trade_partners = [j for j in range(4) if j != fid and self.get_relation(fid, j) >= 0.20]

            day_events.append({
                "fid": fid,
                "obs": obs,
                "logits": logits,
                "raw_action": raw_act,
                "final_action": act,
                "overridden": overridden,
                "target": action_target,
                "idle": idle,
                "failed_raid": failed_raid,
                "raid_success_target": raid_success_target,
                "raid_loot": raid_loot,
                "supply_crisis": supply_crisis,
                "army": me.army,
                "resources": me.resources,
                "territory": me.territory,
                "tech": me.tech,
                "exposure": me.exposure,
                "next_upkeep": next_upkeep,
                "trade_partners": trade_partners,
                "res_before_upkeep": res_before_upkeep,
            })
        return day_events


# ---------------------------------------------------------------------------
# Task 36: Term Scorer & Feasible-Subset Analyzer
# ---------------------------------------------------------------------------
def score_term(
    start_world: FrontierJavaWorld,
    fid: int,
    day_events: List[Dict[str, Any]],
    profile_weights: Sequence[float],
    penalties: Dict[str, float],
) -> Dict[str, Any]:
    """
    Computes exact Task 36 7 metrics + 3 penalties + total score for a 12-day term.
    """
    n_days = max(1, len(day_events))
    start_f = start_world.factions[fid]
    init_partners = {j for j in range(4) if j != fid and start_world.get_relation(fid, j) >= 0.20}

    sec_sum = 0.0
    res_sum = 0.0
    exp_sum = 0.0
    trade_partner_days = 0
    partner_streaks = {j: 0 for j in range(4) if j != fid}
    new_sustained_partners = set()
    raid_targets = set()
    total_loot = 0.0

    idle_days = 0
    failed_raid_days = 0
    crisis_days = 0
    override_days = 0

    for ev in day_events:
        sec_sum += clip01(ev["army"] / max(start_f.army, 12.0))
        est_3d_upkeep = max(3.0 * ev["next_upkeep"], 12.0)
        res_sum += clip01(ev["resources"] / est_3d_upkeep)
        exp_sum += ev["exposure"]

        cur_partners = set(ev["trade_partners"])
        trade_partner_days += len(cur_partners)
        for j in range(4):
            if j == fid:
                continue
            if j in cur_partners:
                partner_streaks[j] += 1
                if j not in init_partners and partner_streaks[j] >= 3:
                    new_sustained_partners.add(j)
            else:
                partner_streaks[j] = 0

        if ev["raid_success_target"] >= 0 and ev["raid_loot"] > 0.5:
            raid_targets.add(ev["raid_success_target"])
            total_loot += ev["raid_loot"]

        if ev["idle"]:
            idle_days += 1
        if ev["failed_raid"]:
            failed_raid_days += 1
        if ev["supply_crisis"]:
            crisis_days += 1
        if ev["overridden"]:
            override_days += 1

    end_ev = day_events[-1]
    security = sec_sum / n_days
    reserve = res_sum / n_days
    trade = 0.5 * clip01(len(new_sustained_partners) / 3.0) + 0.5 * clip01(trade_partner_days / 36.0)
    land = clip01(max(0.0, end_ev["territory"] - start_f.territory) / 3.0)
    research = clip01(max(0.0, end_ev["tech"] - start_f.tech) / 2.0)
    raid = 0.5 * clip01(len(raid_targets) / 2.0) + 0.5 * clip01(total_loot / 30.0)
    concealment = clip01(1.0 - (exp_sum / n_days))

    metrics = {
        "security": security,
        "reserve": reserve,
        "trade": trade,
        "land": land,
        "research": research,
        "raid": raid,
        "concealment": concealment,
    }
    metric_vec = [security, reserve, trade, land, research, raid, concealment]
    raw_score = sum(w * m for w, m in zip(profile_weights, metric_vec))

    idle_frac = idle_days / n_days
    fail_raid_frac = failed_raid_days / n_days
    crisis_frac = crisis_days / n_days
    pen_total = (
        penalties["idle_fraction"] * idle_frac
        + penalties["failed_raid_fraction"] * fail_raid_frac
        + penalties["supply_crisis_fraction"] * crisis_frac
    )
    score = raw_score - pen_total

    # Feasible flags for Task 37 specialty evaluation
    feasible = {
        "diplomat": len(init_partners) < 3,
        "pioneer": start_world.world_resources_left > 25.0 and start_f.territory < 13.0,
        "scholar": start_f.tech < 7.2,
        "hawk": any(start_world.get_relation(fid, j) < 0.55 for j in range(4) if j != fid) and start_f.army >= 10.0,
        "warden": True,
        "balanced": True,
    }

    return {
        "score": score,
        "raw_score": raw_score,
        "penalty": pen_total,
        "metrics": metrics,
        "idle_fraction": idle_frac,
        "failed_raid_fraction": fail_raid_frac,
        "supply_crisis_fraction": crisis_frac,
        "override_fraction": override_days / n_days,
        "feasible": feasible,
        "warden_avg": (security + reserve + concealment) / 3.0,
    }


# ---------------------------------------------------------------------------
# Stratified Scenario Generator (Tasks 35 & 47) + Map Richness Extractor
# ---------------------------------------------------------------------------
SCENARIO_TYPES = [
    "normal",
    "supply_edge",
    "post_defeat",
    "tech_cap",
    "diplomacy_break",
    "external_supply",
]


def load_map_richness_values(maps_dir: pathlib.Path, fallback_out_dir: Optional[pathlib.Path] = None) -> Tuple[List[float], int]:
    """Reads generated_maps/*.json resource richness without modifying existing maps."""
    files = sorted(maps_dir.glob("*.json")) if maps_dir.is_dir() else []
    richness_vals: List[float] = []
    for fp in files:
        try:
            data = json.loads(fp.read_text(encoding="utf-8"))
            biomes = data.get("biomes", [])
            ores = data.get("ores", [])
            land = 0
            ore_sum = 0.0
            for r_idx, row in enumerate(biomes):
                for c_idx, bcode in enumerate(row):
                    if bcode != 0:
                        land += 1
                    if r_idx < len(ores) and c_idx < len(ores[r_idx]):
                        ore_sum += float(ores[r_idx][c_idx])
            if land > 0:
                avg_ore = ore_sum / land
                richness_vals.append(max(0.45, min(1.50, round(avg_ore / 1.15, 2))))
        except Exception:
            continue
    if not richness_vals:
        # Deterministic fallback if maps dir is absent (Task 35)
        r = stable_rng("fallback_maps_v1")
        richness_vals = [round(r.uniform(0.55, 1.35), 2) for _ in range(8)]
        if fallback_out_dir is not None:
            fallback_out_dir.mkdir(parents=True, exist_ok=True)
            (fallback_out_dir / "fallback_richness.json").write_text(
                json.dumps({"generated_fallback": True, "richness": richness_vals}, indent=2),
                encoding="utf-8",
            )
    return richness_vals, len(files)


def build_scenario(seed: int, richness_pool: Sequence[float], force_type: Optional[str] = None) -> Tuple[FrontierJavaWorld, str]:
    rng = stable_rng("scenario_v1", seed)
    stype = force_type or SCENARIO_TYPES[seed % len(SCENARIO_TYPES)]
    rich = richness_pool[seed % len(richness_pool)] if richness_pool else 1.0
    max_res = round(480.0 * rich, 1)
    w = FrontierJavaWorld(max_world_resources=max_res)

    if stype == "normal":
        w.sim_day = rng.choice([0, 6, 12, 24])
        w.world_resources_left = max_res * rng.uniform(0.55, 1.0)
        for f in w.factions:
            f.territory = round(rng.uniform(2.0, 5.5), 2)
            f.army = round(rng.uniform(16.0, 38.0), 2)
            f.resources = round(rng.uniform(22.0, 55.0), 2)
            f.tech = round(rng.uniform(1.0, 3.2), 2)
            f.exposure = round(rng.uniform(0.15, 0.55), 2)
    elif stype == "supply_edge":
        w.sim_day = rng.randint(15, 45)
        w.world_resources_left = max_res * rng.uniform(0.15, 0.45)
        for f in w.factions:
            f.territory = round(rng.uniform(4.0, 8.0), 2)
            f.army = round(rng.uniform(28.0, 55.0), 2)
            upk = w.regular_upkeep(f)
            f.resources = round(upk * rng.uniform(1.05, 2.2), 2)
            f.tech = round(rng.uniform(1.5, 4.0), 2)
            f.exposure = round(rng.uniform(0.35, 0.75), 2)
    elif stype == "post_defeat":
        w.sim_day = rng.randint(20, 50)
        w.world_resources_left = max_res * rng.uniform(0.30, 0.70)
        for idx, f in enumerate(w.factions):
            if idx % 2 == 0:
                f.army = round(rng.uniform(6.5, 12.0), 2)
                f.resources = round(rng.uniform(8.0, 18.0), 2)
            else:
                f.army = round(rng.uniform(30.0, 55.0), 2)
                f.resources = round(rng.uniform(35.0, 65.0), 2)
            f.territory = round(rng.uniform(2.5, 7.0), 2)
            f.tech = round(rng.uniform(1.5, 4.5), 2)
            f.exposure = round(rng.uniform(0.30, 0.80), 2)
    elif stype == "tech_cap":
        w.sim_day = rng.randint(35, 70)
        w.world_resources_left = max_res * rng.uniform(0.20, 0.60)
        for f in w.factions:
            f.territory = round(rng.uniform(6.0, 11.5), 2)
            f.army = round(rng.uniform(25.0, 65.0), 2)
            f.resources = round(rng.uniform(25.0, 70.0), 2)
            f.tech = round(rng.uniform(6.8, 8.0), 2)
            f.exposure = round(rng.uniform(0.40, 0.85), 2)
    elif stype == "diplomacy_break":
        w.sim_day = rng.randint(12, 48)
        w.world_resources_left = max_res * rng.uniform(0.25, 0.75)
        for i in range(4):
            for j in range(i + 1, 4):
                w.set_relation(i, j, round(rng.uniform(-0.85, 0.45), 2))
        for f in w.factions:
            f.territory = round(rng.uniform(3.0, 8.5), 2)
            f.army = round(rng.uniform(18.0, 48.0), 2)
            f.resources = round(rng.uniform(18.0, 50.0), 2)
            f.tech = round(rng.uniform(1.4, 4.2), 2)
            f.exposure = round(rng.uniform(0.25, 0.70), 2)
    elif stype == "external_supply":
        w.sim_day = rng.randint(10, 35)
        w.world_resources_left = max_res * rng.uniform(0.35, 0.80)
        for f in w.factions:
            f.territory = round(rng.uniform(2.5, 6.0), 2)
            f.army = round(rng.uniform(14.0, 32.0), 2)
            f.resources = round(rng.uniform(12.0, 26.0), 2)
            f.tech = round(rng.uniform(1.2, 3.5), 2)
            f.exposure = round(rng.uniform(0.20, 0.60), 2)
        # Lock player 8-iron supply injection (+25 res, +4 army) on day +5 of the term
        target_day = w.sim_day + 5
        w.supply_schedule[target_day] = [(seed % 4, 25.0, 4.0)]

    # Set initial mandate for all 4 factions deterministically
    for fid in range(4):
        w.mandates[fid].current_mandate = MANDATES[(seed + fid) % len(MANDATES)]
        w.mandates[fid].days_in_policy = 3
    w.prev_army = [f.army for f in w.factions]
    return w, stype


# ---------------------------------------------------------------------------
# Task 35: 8 Dual-End Alignment Snapshots (Java <-> Python Reference Fixtures)
# ---------------------------------------------------------------------------
def build_alignment_fixtures(policy: ActionMLP) -> List[Dict[str, Any]]:
    cases: List[Tuple[str, FrontierJavaWorld]] = []

    # 1. Standard audit snapshot
    w1 = FrontierJavaWorld(480.0)
    w1.sim_day = 20
    w1.world_resources_left = 336.0
    w1.factions[0].territory, w1.factions[0].army, w1.factions[0].resources, w1.factions[0].tech, w1.factions[0].exposure = 3.0, 24.0, 60.0, 2.0, 0.30
    w1.factions[3].army, w1.factions[3].tech, w1.factions[3].exposure = 30.0, 1.6, 0.60
    w1.set_relation(0, 3, -0.50)
    cases.append(("audit_snapshot", w1))

    # 2. Zero world resources
    w2 = FrontierJavaWorld(480.0)
    w2.world_resources_left = 0.0
    cases.append(("zero_world_resources", w2))

    # 3. Low army (<8 -> strike override)
    w3 = FrontierJavaWorld(480.0)
    w3.factions[0].army = 6.5
    cases.append(("low_army_override", w3))

    # 4. Post-upkeep < 12 resources (tech blocked)
    w4 = FrontierJavaWorld(480.0)
    w4.factions[0].resources = 14.0
    w4.factions[0].army = 30.0
    cases.append(("post_upkeep_low_res", w4))

    # 5. Max tech (8.0)
    w5 = FrontierJavaWorld(480.0)
    w5.factions[0].tech = 8.0
    cases.append(("max_tech", w5))

    # 6. All allied (>=0.70)
    w6 = FrontierJavaWorld(480.0)
    for i in range(4):
        for j in range(i + 1, 4):
            w6.set_relation(i, j, 0.75)
    cases.append(("all_allied", w6))

    # 7. Strong rival threat
    w7 = FrontierJavaWorld(480.0)
    w7.factions[3].army = 85.0
    w7.factions[3].tech = 6.0
    w7.factions[3].exposure = 0.90
    w7.set_relation(0, 3, -0.90)
    cases.append(("strong_rival_threat", w7))

    # 8. Hegemon coalition trigger
    w8 = FrontierJavaWorld(480.0)
    w8.factions[1].army = 95.0
    w8.factions[1].tech = 6.5
    cases.append(("hegemon_trigger", w8))

    out: List[Dict[str, Any]] = []
    policies = [policy, policy, policy, policy]
    for name, w in cases:
        snap = w.clone()
        events = snap.step_day(policies, [None, None, None, None], action_bonus=0.0)
        ev0 = events[0]
        out.append({
            "case": name,
            "obs_f0": [round(x, 6) for x in ev0["obs"]],
            "logits_f0": [round(x, 6) for x in ev0["logits"]],
            "raw_action_f0": ev0["raw_action"],
            "final_action_f0": ev0["final_action"],
            "overridden_f0": ev0["overridden"],
            "target_f0": ev0["target"],
            "post_f0": {
                "territory": round(snap.factions[0].territory, 5),
                "army": round(snap.factions[0].army, 5),
                "resources": round(snap.factions[0].resources, 5),
                "tech": round(snap.factions[0].tech, 5),
                "exposure": round(snap.factions[0].exposure, 5),
                "world_res_left": round(snap.world_resources_left, 5),
            },
        })
    return out
