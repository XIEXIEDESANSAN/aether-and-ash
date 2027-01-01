"""
离线多世界 / 真实 MC 地形演化训练器 (Evolutionary Strategy / Tournament Neuroevolution)
支持：
1. 随机多世界泛化训练（不同世界尺寸、资源稀缺度、种族数 3~6 族）
2. 读取游戏内 `/frontier exportmap` 导出的真实 MC 64x64 区块地形 JSON（单个文件或文件夹批量喂入）：
   python train_es.py --mc-map ./aether-ash-mc-map.json --generations 60 --out dark_forest_policy_mc.json
导出纯 JSON 供 Minecraft Java 服务端 DarkForestBrain <0.05ms 推理。
"""
import argparse
import json
import math
import pathlib
import random
from typing import List, Dict, Tuple
from env import DarkForestWorld, ACTIONS

IN_DIM = 12
HID_DIM = 16
OUT_DIM = len(ACTIONS)


class TinyMLP:
    def __init__(self, rng: random.Random = None, weights: Dict = None):
        if weights is not None:
            self.w1 = weights["w1"]
            self.b1 = weights["b1"]
            self.w2 = weights["w2"]
            self.b2 = weights["b2"]
        else:
            r = rng or random.Random()
            self.w1 = [[r.gauss(0, 0.45) for _ in range(IN_DIM)] for _ in range(HID_DIM)]
            self.b1 = [r.gauss(0, 0.1) for _ in range(HID_DIM)]
            self.w2 = [[r.gauss(0, 0.45) for _ in range(HID_DIM)] for _ in range(OUT_DIM)]
            self.b2 = [r.gauss(0, 0.1) for _ in range(OUT_DIM)]

    def act(self, obs: List[float]) -> int:
        h = [math.tanh(self.b1[i] + sum(self.w1[i][j] * obs[j] for j in range(IN_DIM))) for i in range(HID_DIM)]
        logits = [self.b2[k] + sum(self.w2[k][i] * h[i] for i in range(HID_DIM)) for k in range(OUT_DIM)]
        return max(range(OUT_DIM), key=lambda k: logits[k])

    def mutated(self, rng: random.Random, sigma: float = 0.18) -> "TinyMLP":
        return TinyMLP(weights={
            "w1": [[v + rng.gauss(0, sigma) for v in row] for row in self.w1],
            "b1": [v + rng.gauss(0, sigma) for v in self.b1],
            "w2": [[v + rng.gauss(0, sigma) for v in row] for row in self.w2],
            "b2": [v + rng.gauss(0, sigma) for v in self.b2],
        })

    def to_dict(self) -> Dict:
        return {
            "schema_version": 1,
            "architecture": f"{IN_DIM}->{HID_DIM}(tanh)->{OUT_DIM}",
            "actions": ACTIONS,
            "w1": [[round(v, 5) for v in row] for row in self.w1],
            "b1": [round(v, 5) for v in self.b1],
            "w2": [[round(v, 5) for v in row] for row in self.w2],
            "b2": [round(v, 5) for v in self.b2],
        }


def load_mc_map_profiles(mc_map_arg: str) -> List[Tuple[str, int, float]]:
    """
    解析 `/frontier exportmap` 导出的 aether-ash-mc-map.json（支持单文件或文件夹）。
    返回 [(map_name, effective_world_size, resource_richness), ...]。
    """
    if not mc_map_arg:
        return []
    p = pathlib.Path(mc_map_arg)
    files = sorted(p.glob("*.json")) if p.is_dir() else [p]
    profiles = []
    for fp in files:
        if not fp.is_file():
            continue
        data = json.loads(fp.read_text(encoding="utf-8"))
        biomes = data.get("biomes", [])
        ores = data.get("ores", [])
        total_cells = 0
        land_cells = 0
        ore_sum = 0.0
        for r_idx, row in enumerate(biomes):
            for c_idx, bcode in enumerate(row):
                total_cells += 1
                if bcode != 0:  # Non-water chunk
                    land_cells += 1
                if r_idx < len(ores) and c_idx < len(ores[r_idx]):
                    ore_sum += float(ores[r_idx][c_idx])
        if total_cells == 0:
            continue
        land_ratio = land_cells / total_cells
        avg_ore = ore_sum / max(1, land_cells)
        eff_size = max(16, min(40, int(round(16 + land_ratio * 24))))
        richness = max(0.45, min(1.50, round(avg_ore / 1.15, 2)))
        profiles.append((fp.name, eff_size, richness))
    return profiles


def evaluate_population(pop: List[TinyMLP], gen: int, rng: random.Random, mc_profiles: List[Tuple[str, int, float]]):
    scores = [0.0] * len(pop)
    action_totals = [0] * OUT_DIM
    survivals = 0
    total_slots = 0

    for ep in range(18):
        if mc_profiles and ep < 12:
            _, w_size, res_rich = rng.choice(mc_profiles)
            res_rich = max(0.45, min(1.50, res_rich * rng.uniform(0.92, 1.08)))
            n_fac = rng.choice([4, 4, 3, 5])
        else:
            w_size = rng.choice([16, 24, 32, 40])
            res_rich = rng.choice([0.55, 0.85, 1.0, 1.35])
            n_fac = rng.choice([3, 4, 5, 6])

        world = DarkForestWorld(world_size=w_size, resource_richness=res_rich, num_factions=n_fac, seed=gen * 100 + ep)
        roster = rng.sample(range(len(pop)), n_fac)

        done = False
        while not done:
            acts = {}
            for fid, pop_idx in enumerate(roster):
                if world.factions[fid].alive:
                    acts[fid] = pop[pop_idx].act(world.get_observation(fid))
            done = world.step(acts)

        for fid, pop_idx in enumerate(roster):
            f = world.factions[fid]
            total_slots += 1
            for a_i, c in enumerate(f.action_counts):
                action_totals[a_i] += c
            if f.alive:
                survivals += 1
                scores[pop_idx] += 45.0 + f.territory * 3.0 + f.tech * 12.0 + (1.0 - f.exposure) * 15.0 + f.army * 0.35
            else:
                scores[pop_idx] -= 10.0

    return scores, action_totals, survivals / max(1, total_slots)


def main():
    parser = argparse.ArgumentParser(description="《苍穹与灰烬》黑暗森林 AI 离线演化训练器")
    parser.add_argument("--mc-map", type=str, default="", help="真实 MC 导出的 aether-ash-mc-map.json 文件或目录")
    parser.add_argument("--generations", type=int, default=50, help="演化代数 (默认 50)")
    parser.add_argument("--out", type=str, default="dark_forest_policy.json", help="输出权重 JSON 路径")
    args = parser.parse_args()

    mc_profiles = load_mc_map_profiles(args.mc_map)
    if mc_profiles:
        print(f"已加载 {len(mc_profiles)} 张真实 MC 导出地形：{mc_profiles}")

    rng = random.Random(20270101)
    pop_size = 16
    generations = max(5, args.generations)
    pop = [TinyMLP(rng) for _ in range(pop_size)]

    best_net = pop[0]
    best_score = -1e9

    for gen in range(1, generations + 1):
        scores, act_tot, surv_rate = evaluate_population(pop, gen, rng, mc_profiles)
        ranked = sorted(range(pop_size), key=lambda i: scores[i], reverse=True)
        if scores[ranked[0]] > best_score:
            best_score = scores[ranked[0]]
            best_net = pop[ranked[0]]

        if gen == 1 or gen == generations or gen % max(1, generations // 4) == 0:
            tot_a = max(1, sum(act_tot))
            dist = {ACTIONS[i]: f"{act_tot[i]*100.0/tot_a:.1f}%" for i in range(OUT_DIM)}
            print(f"Gen {gen:2d} | TopScore={scores[ranked[0]]:6.1f} | SurvRate={surv_rate*100:4.1f}% | Mix={dist}")

        elites = [pop[i] for i in ranked[:4]]
        next_pop = list(elites)
        sigma = max(0.06, 0.22 * (1.0 - gen / (generations + 10)))
        while len(next_pop) < pop_size:
            parent = rng.choice(elites)
            next_pop.append(parent.mutated(rng, sigma=sigma))
        pop = next_pop

    out_path = pathlib.Path(args.out)
    out_path.write_text(json.dumps(best_net.to_dict(), indent=2), encoding="utf-8")
    print(f"Exported trained policy to {out_path} ({len(json.dumps(best_net.to_dict()))} bytes)")


if __name__ == "__main__":
    main()
