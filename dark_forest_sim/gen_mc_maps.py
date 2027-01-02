"""
MC 1.20.1 风格多噪声地形生成器 (Pure Python, Zero Dependencies)
模拟 Minecraft 原版多噪声参数（大陆性 Continentalness + 侵蚀/山脊 Ridged Mountain + 河流 River + 温度/湿度 Biome），
批量生成与游戏内 `/frontier exportmap` 100% 同格式的 64x64 区块真实感地图 JSON。
生成结果可直接：
1. 喂给 `train_es.py --mc-map ./generated_maps` 批量离线/Colab 训练；
2. 拖进 `dark_forest_arena.html` 的「📂 导入真实MC地图」实时观战！
"""
import argparse
import json
import math
import pathlib
import random


def _hash2(ix: int, iz: int, seed: int) -> float:
    n = (ix * 374761393 + iz * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    n = n ^ (n >> 16)
    return (n & 0xFFFFFF) / float(0x1000000)


def _fade(t: float) -> float:
    return t * t * t * (t * (t * 6.0 - 15.0) + 10.0)


def _lerp(a: float, b: float, t: float) -> float:
    return a + (b - a) * t


def value_noise_2d(x: float, z: float, seed: int) -> float:
    ix = math.floor(x)
    iz = math.floor(z)
    fx = _fade(x - ix)
    fz = _fade(z - iz)
    v00 = _hash2(ix, iz, seed)
    v10 = _hash2(ix + 1, iz, seed)
    v01 = _hash2(ix, iz + 1, seed)
    v11 = _hash2(ix + 1, iz + 1, seed)
    return _lerp(_lerp(v00, v10, fx), _lerp(v01, v11, fx), fz)


def fbm(x: float, z: float, seed: int, octaves: int = 4) -> float:
    val = 0.0
    amp = 0.5
    freq = 1.0
    norm = 0.0
    for o in range(octaves):
        val += amp * value_noise_2d(x * freq, z * freq, seed + o * 1013)
        norm += amp
        amp *= 0.5
        freq *= 2.02
    return val / norm


def generate_mc_map(seed: int, grid: int = 64, archetype: str = "balanced") -> dict:
    """
    archetype:
      - balanced: 标准主世界/灰烬边疆（平原+森林+山脉+蜿蜒河流）
      - archipelago: 群岛河网（水域多，强迫工兵搭桥）
      - highlands: 高原群山（高海拔富矿脉，高地攻防密集）
      - badlands: 恶地荒漠（稀缺矿脉，极端黑暗森林博弈）
    """
    biomes = []
    heights = []
    ores = []

    sea_level = 62
    water_bias = {"balanced": 0.0, "archipelago": 0.14, "highlands": -0.10, "badlands": -0.06}.get(archetype, 0.0)
    mtn_bias = {"balanced": 0.0, "archipelago": -0.08, "highlands": 0.16, "badlands": 0.04}.get(archetype, 0.0)
    arid_bias = {"balanced": 0.0, "archipelago": -0.12, "highlands": -0.04, "badlands": 0.28}.get(archetype, 0.0)

    half = grid // 2
    for r in range(grid):
        b_row, h_row, o_row = [], [], []
        for c in range(grid):
            nx = c / 14.0
            nz = r / 14.0

            cont = fbm(nx, nz, seed + 11, 4) - water_bias
            ridge = 1.0 - abs(2.0 * fbm(nx * 1.15, nz * 1.15, seed + 29, 3) - 1.0)
            river_n = abs(2.0 * fbm(nx * 0.85, nz * 0.85, seed + 53, 3) - 1.0)
            temp = fbm(nx * 0.7, nz * 0.7, seed + 79, 3) + arid_bias
            humid = fbm(nx * 0.9, nz * 0.9, seed + 107, 3)

            dist_c = abs(r - half) + abs(c - half)
            raw_h = 60.0 + (cont - 0.36) * 48.0 + max(0.0, ridge - 0.52 + mtn_bias) * 52.0
            if river_n < 0.055 and dist_c > 7:
                raw_h = min(raw_h, 59.0)
            wy = max(52, min(124, int(round(raw_h))))

            if dist_c <= 5:
                code = 5  # Central Rift Highland
                wy = max(wy, 86)
                ore = 4.2
            elif wy <= sea_level:
                code = 0  # Water / River
                ore = 0.0
            elif wy >= 92 or (ridge + mtn_bias > 0.76 and wy >= 80):
                code = 3  # Mountain / Rich Ores
                ore = 2.6
            elif temp > 0.66 and humid < 0.48:
                code = 4  # Badlands / Desert
                ore = 1.1
            elif humid > 0.50:
                code = 2  # Forest / Taiga
                ore = 0.85
            else:
                code = 1  # Plains
                ore = 0.8

            b_row.append(code)
            h_row.append(wy)
            o_row.append(ore)
        biomes.append(b_row)
        heights.append(h_row)
        ores.append(o_row)

    return {
        "schema_version": 1,
        "dimension": f"relic_ruin:synthetic_{archetype}",
        "seed": seed,
        "archetype": archetype,
        "center_x": 0,
        "center_z": 0,
        "biomes": biomes,
        "heights": heights,
        "ores": ores,
    }


def main():
    parser = argparse.ArgumentParser(description="批量生成 MC 1.20.1 风格 64x64 区块地形 JSON（与 /frontier exportmap 同格式）")
    parser.add_argument("--count", type=int, default=12, help="生成地图数量 (默认 12)")
    parser.add_argument("--seed", type=int, default=20270101, help="起始随机种子")
    parser.add_argument("--out-dir", type=str, default="generated_maps", help="输出目录")
    args = parser.parse_args()

    out_dir = pathlib.Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    archetypes = ["balanced", "archipelago", "highlands", "badlands"]
    rng = random.Random(args.seed)

    for i in range(args.count):
        s = rng.randint(1000, 9999999)
        arch = archetypes[i % len(archetypes)]
        m = generate_mc_map(seed=s, archetype=arch)
        fp = out_dir / f"mc_map_{i+1:02d}_{arch}_{s}.json"
        fp.write_text(json.dumps(m), encoding="utf-8")

    print(f"已生成 {args.count} 张 MC 风格 64x64 区块地形 JSON 到 {out_dir.resolve()}")


if __name__ == "__main__":
    main()
