"""
《苍穹与灰烬》v7.0 黑暗森林多智能体沙盘模拟器 (Dark Forest Sandbox Simulator)
支持随机化世界尺寸、资源总量、种族数量(3~6族)、战争迷雾、无线电静默、技术爆炸与合纵连横。
纯 Python 标准库实现，零重型依赖，便于本地或 Colab 快速训练并导出纯 JSON 策略权重给 Minecraft Java 服务端推理。
"""
import math
import random
from dataclasses import dataclass, field
from typing import List, Dict

ACTIONS = [
    "HIDE_SILENCE",      # 0: 无线电静默/藏城发育 (降低暴露度，缓慢攒资源)
    "SCOUT_RECON",       # 1: 派出隐蔽斥候 (揭开战争迷雾，小幅增加暴露度)
    "EXPAND_MINE",       # 2: 扩张据点与采矿 (消耗有限世界资源，大幅增加暴露度)
    "TECH_EXPLOSION",    # 3: 魔导/锻造技术突破 (高概率科技跃迁，极高威慑与暴露)
    "DIPLOMACY_ALLY",    # 4: 外交试探/通商/抗霸结盟 (提升关系，共享防御)
    "PREEMPTIVE_STRIKE", # 5: 黑暗森林先发打击/攻城 (对最危险的已暴露目标发动奇袭)
]

ARCHETYPES = [
    ("HumanFrontier",  1.00, 1.00, 1.00),
    ("DeepforgeDwarf", 0.90, 1.25, 1.10),
    ("StarwoodElf",    1.05, 0.90, 1.25),
    ("AshClan",        1.25, 1.15, 0.85),
    ("VoidNomad",      1.10, 0.95, 1.15),
    ("IronOrder",      0.95, 1.20, 1.05),
]

@dataclass
class Faction:
    fid: int
    name: str
    expand_mult: float
    combat_mult: float
    tech_mult: float
    alive: bool = True
    territory: float = 2.0
    army: float = 15.0
    resources: float = 30.0
    tech: float = 1.0
    exposure: float = 0.15
    known_factions: set = field(default_factory=set)
    relations: Dict[int, float] = field(default_factory=dict)
    action_counts: List[int] = field(default_factory=lambda: [0] * len(ACTIONS))

class DarkForestWorld:
    def __init__(self, world_size: int = 24, resource_richness: float = 1.0, num_factions: int = 4, seed: int = 0):
        self.rng = random.Random(seed)
        self.world_size = world_size
        self.max_resources = world_size * 14.0 * resource_richness
        self.world_resources_left = self.max_resources
        self.num_factions = num_factions
        self.day = 0
        self.max_days = 80
        self.factions: List[Faction] = []
        for i in range(num_factions):
            arch = ARCHETYPES[i % len(ARCHETYPES)]
            f = Faction(i, arch[0], arch[1], arch[2], arch[3])
            for j in range(num_factions):
                if i != j:
                    f.relations[j] = self.rng.uniform(-0.15, 0.15)
            self.factions.append(f)

    def get_observation(self, fid: int) -> List[float]:
        me = self.factions[fid]
        alive_others = [o for o in self.factions if o.fid != fid and o.alive]
        visible = [o for o in alive_others if o.fid in me.known_factions or o.exposure > 0.55]

        max_enemy_army = max((o.army for o in visible), default=0.0)
        max_enemy_tech = max((o.tech for o in visible), default=0.0)
        avg_rel = sum(me.relations.get(o.fid, 0.0) for o in visible) / max(1, len(visible))
        allies = sum(1 for o in visible if me.relations.get(o.fid, 0.0) > 0.45)

        return [
            min(1.0, me.territory / max(1.0, self.world_size * 0.5)),
            min(1.0, me.army / 120.0),
            min(1.0, me.resources / 150.0),
            min(1.0, me.tech / 8.0),
            me.exposure,
            self.world_resources_left / max(1.0, self.max_resources),
            len(visible) / max(1.0, self.num_factions - 1),
            min(1.0, max_enemy_army / 120.0),
            min(1.0, max_enemy_tech / 8.0),
            max(-1.0, min(1.0, avg_rel)),
            allies / max(1.0, self.num_factions - 1),
            self.day / float(self.max_days),
        ]

    def step(self, actions: Dict[int, int]) -> bool:
        self.day += 1
        order = [f.fid for f in self.factions if f.alive]
        self.rng.shuffle(order)

        for fid in order:
            me = self.factions[fid]
            if not me.alive:
                continue
            act = actions.get(fid, 0)
            me.action_counts[act] += 1

            upkeep = me.army * 0.12
            me.resources = max(0.0, me.resources - upkeep)
            if me.resources <= 0.5:
                me.army = max(2.0, me.army * 0.92)

            if act == 0:  # HIDE_SILENCE
                me.exposure = max(0.05, me.exposure - 0.12)
                harvest = min(self.world_resources_left, 4.5 + me.territory * 0.8)
                self.world_resources_left -= harvest
                me.resources += harvest
                me.army += 1.2 * me.expand_mult
            elif act == 1:  # SCOUT_RECON
                me.exposure = min(1.0, me.exposure + 0.05)
                hidden = [o for o in self.factions if o.fid != fid and o.alive and o.fid not in me.known_factions]
                if hidden:
                    target = self.rng.choice(hidden)
                    if self.rng.random() < 0.55 + target.exposure * 0.45:
                        me.known_factions.add(target.fid)
            elif act == 2:  # EXPAND_MINE
                me.exposure = min(1.0, me.exposure + 0.14)
                claim = min(self.world_resources_left, (12.0 + me.territory * 1.4) * me.expand_mult)
                self.world_resources_left -= claim
                me.resources += claim
                me.territory = min(self.world_size * 0.65, me.territory + 0.7 * me.expand_mult)
                me.army += 3.2 * me.expand_mult
            elif act == 3:  # TECH_EXPLOSION
                if me.resources >= 14.0:
                    me.resources -= 14.0
                    me.exposure = min(1.0, me.exposure + 0.18)
                    leap = 0.65 * me.tech_mult * (1.8 if self.rng.random() < 0.25 else 1.0)
                    me.tech = min(10.0, me.tech + leap)
                else:
                    me.resources += 4.0
            elif act == 4:  # DIPLOMACY_ALLY
                me.exposure = min(1.0, me.exposure + 0.04)
                known = [o for o in self.factions if o.fid != fid and o.alive and (o.fid in me.known_factions or o.exposure > 0.5)]
                if known:
                    known.sort(key=lambda o: o.army * o.tech)
                    partner = known[0]
                    me.relations[partner.fid] = min(1.0, me.relations.get(partner.fid, 0.0) + 0.25)
                    partner.relations[fid] = min(1.0, partner.relations.get(fid, 0.0) + 0.20)
                    partner.known_factions.add(fid)
                    if me.relations[partner.fid] > 0.45:
                        me.resources += 3.5
                        partner.resources += 3.5
            elif act == 5:  # PREEMPTIVE_STRIKE
                me.exposure = min(1.0, me.exposure + 0.22)
                targets = [o for o in self.factions if o.fid != fid and o.alive and (o.fid in me.known_factions or o.exposure > 0.5)]
                if targets:
                    targets.sort(key=lambda o: (o.army * o.tech) * (1.2 - max(0.0, me.relations.get(o.fid, 0.0))), reverse=True)
                    tgt = targets[0]
                    tgt.known_factions.add(fid)
                    me.relations[tgt.fid] = -1.0
                    tgt.relations[fid] = -1.0

                    ally_help = sum(o.army * 0.25 for o in self.factions if o.alive and o.fid != tgt.fid and o.fid != fid and tgt.relations.get(o.fid, 0.0) > 0.45)
                    atk_power = me.army * (1.0 + me.tech * 0.45) * me.combat_mult * self.rng.uniform(0.90, 1.15)
                    def_power = (tgt.army + ally_help) * (1.0 + tgt.tech * 0.45) * tgt.combat_mult * (1.15 - tgt.exposure * 0.30)

                    if atk_power > def_power:
                        dmg_ratio = min(0.85, (atk_power - def_power) / max(1.0, atk_power))
                        tgt.army *= (1.0 - dmg_ratio)
                        me.army *= 0.80
                        loot = tgt.resources * 0.45
                        tgt.resources -= loot
                        me.resources += loot
                        stolen_land = min(tgt.territory * 0.4, 2.0)
                        tgt.territory -= stolen_land
                        me.territory += stolen_land
                        if tgt.army < 3.0 or tgt.territory < 0.6:
                            tgt.alive = False
                    else:
                        me.army *= 0.62
                        tgt.army *= 0.85

        alive_cnt = sum(1 for f in self.factions if f.alive)
        return self.day >= self.max_days or alive_cnt <= 1
