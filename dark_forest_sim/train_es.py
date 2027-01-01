"""
离线多世界演化训练器 (Evolutionary Strategy / Tournament Neuroevolution)
运行: python train_es.py
随机喂入不同世界尺寸(16~40)、资源稀缺度(0.55x~1.35x)、种族数量(3~6族)，
训练 12 -> 16 (tanh) -> 6 轻量级 MLP 策略网络，导出纯 JSON 供 v7.0.0 Minecraft Java 服务端 <0.05ms 推理。
"""
import json
import math
import os
import random
from typing import List, Dict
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

def evaluate_population(pop: List[TinyMLP], gen: int, rng: random.Random):
    scores = [0.0] * len(pop)
    action_totals = [0] * OUT_DIM
    survivals = 0
    total_slots = 0

    for ep in range(18):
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
    rng = random.Random(20270101)
    pop_size = 16
    generations = 50
    pop = [TinyMLP(rng) for _ in range(pop_size)]

    best_net = pop[0]
    best_score = -1e9

    for gen in range(1, generations + 1):
        scores, act_tot, surv_rate = evaluate_population(pop, gen, rng)
        ranked = sorted(range(pop_size), key=lambda i: scores[i], reverse=True)
        if scores[ranked[0]] > best_score:
            best_score = scores[ranked[0]]
            best_net = pop[ranked[0]]

        if gen in (1, 10, 25, 40, 50):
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

    out_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "dark_forest_policy_v1.json")
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(best_net.to_dict(), f, indent=2)
    print(f"Exported trained policy to {out_path} ({os.path.getsize(out_path)} bytes)")

if __name__ == "__main__":
    main()
