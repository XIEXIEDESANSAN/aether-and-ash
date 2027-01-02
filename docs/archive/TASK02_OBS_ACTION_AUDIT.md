# 任务 02 基线报告：12 维输入特征与 6 动作跨端语义对照表

> 核对源码版本：`dark_forest_sim/env.py`、`dark_forest_sim/train_es.py`、`relic-ruin/.../FrontierSandboxState.java (stepFaction)`、`dark_forest_sim/dark_forest_arena.html (getObs)`。
> 本文件仅记录基线差异，**暂不改写正式权重或旧语义**（留待任务 14 统一输入定义并保留旧权重兼容路径）。

## 一、12 维输入特征对照表

| 索引 | 语义 | `env.py` / `train_es.py` | `FrontierSandboxState.stepFaction` (Java) | `dark_forest_arena.html` (`getObs`) | 核心差异标注 |
|---:|---|---|---|---|---|
| `obs[0]` | 己方领土占比 | `min(1.0, territory / (world_size * 0.5))` | `min(1.0, territory / 12.0)` | `min(1.0, tiles / 180)` | **分母不一致**：随世界尺寸变化 vs 固定 `12.0` vs `180` 格 |
| `obs[1]` | 己方军力 | `min(1.0, army / 120.0)` | `min(1.0, army / 120.0)` | `min(1.0, army / 120)` | 一致（`[0, 1]`） |
| `obs[2]` | 己方资源库存 | `min(1.0, resources / 150.0)` | `min(1.0, resources / 120.0)` | `min(1.0, resources / 120)` | **资源分母 150 vs 120**（Java/HTML 读数偏高 1.25×） |
| `obs[3]` | 己方科技等级 | `min(1.0, tech / 8.0)` | `min(1.0, tech / 8.0)` | `min(1.0, tech / 8)` | 一致（注：`env.py` 上限 10.0 截断到 1.0；Java 上限 8.0） |
| `obs[4]` | 己方暴露度 | `exposure` (`[0.05, 1.0]`) | `exposure` (`[0.05, 1.0]`) | `exposure` (`[0.05, 1.0]`) | 一致 |
| `obs[5]` | 世界剩余矿脉比 | `world_resources_left / max_resources` | `worldResourcesLeft / maxWorldResources` | `totalOreLeft / totalMaxOre` | 语义一致，但总矿脉基数不同（`env` 随尺寸变化，Java 固定 `480`） |
| `obs[6]` | 可见敌人比例 | `len(visible) / (N - 1)`，阈值 `known \|\| exposure > 0.55` | `other.exposure > 0.35 ? 1.0 : 0.3`（仅看单一主要对手） | `vis.length / (N - 1)`，阈值 `known \|\| exposure > 0.50` | **可见敌人集合 vs 单一对手**；Java 无战争迷雾 `known` 集合 |
| `obs[7]` | 敌方最大军力 | `min(1.0, max(visible.army) / 120.0)` | `min(1.0, other.army / 120.0)` | `min(1.0, maxArmy / 120)` | 可见集合最大值 vs 单一主要对手 |
| `obs[8]` | 敌方最高科技 | `min(1.0, max(visible.tech) / 8.0)` | `min(1.0, other.tech / 8.0)` | `min(1.0, maxTech / 8)` | 可见集合最大值 vs 单一主要对手 |
| `obs[9]` | 外交关系值 | `avg(relations[o] for o in visible)` (`[-1, 1]`) | `getRelation(me, other)`（仅单一主要对手） | `avg(relations[o] for o in vis)` (`[-1, 1]`) | 可见集合均值 vs 单一最敌对对手（Java 显著偏负） |
| `obs[10]` | 盟友比例/标记 | `allies / (N - 1)`，阈值 `rel > 0.45` | `rel >= 0.55 ? 1.0 : 0.0`（二值且仅看单一对手） | `allies / (N - 1)`，阈值 `rel > 0.45` | **盟友比例 vs 二值关系**；阈值 `0.45` vs `0.55` |
| `obs[11]` | 战局时间进度 | `day / 80.0` | `min(1.0, simDay / 90.0)` | `day / maxDays`（默认 `90`） | **时间尺度 80 天 vs 90 天** |

## 二、6 动作索引对照表

| 索引 | 英文 Key (`actions`) | 中文名 (`ACTION_NAMES`) | `env.py` 生效规则 | `FrontierSandboxState.java` 生效规则 |
|---:|---|---|---|---|
| `0` | `HIDE_SILENCE` | 静默藏城 | 暴露 `-0.12`，采矿 `4.5+0.8*领土`，小幅征兵 | 暴露 `-0.12`，维护费打 55 折，采矿 `3.5` |
| `1` | `SCOUT_RECON` | 隐蔽斥候 | 暴露 `+0.05`，按概率将未知阵营加入 `known_factions` | 暴露 `+0.04`（无 `known` 集合，**当前为空转**） |
| `2` | `EXPAND_MINE` | 扩张采矿 | 暴露 `+0.14`，采矿+扩地+征兵 | 暴露 `+0.13`，有剩余矿脉才扩地+征兵 |
| `3` | `TECH_EXPLOSION` | 技术爆炸 | 需 `resources >= 14`，不足则补 `+4` 资源 | 需 `resources >= 12`，不足则本回合不突破 |
| `4` | `DIPLOMACY_ALLY` | 外交结盟 | 对已知最弱阵营关系 `+0.25`，`>0.45` 双方 `+3.5` 资源 | 对关系最好阵营 `+0.18*dipMult`，`>=0.55` 广播结盟 |
| `5` | `PREEMPTIVE_STRIKE` | 先发打击 | 对威胁最高已知目标奇袭，结盟方出 25% 兵力协防 | 对主要敌手突袭；Java 规则改判：兵力 `<8` 或同盟且余矿 `>15%` 时改判为动作 3/2 |

## 三、同一局面双端输入基线（4 族固定快照）

**固定局面设定**：`day = 20`，`world_size = 24`（`world_resources_left / max = 0.70`），观察方为人类边境领（`territory = 3.0`, `army = 24.0`, `resources = 60.0`, `tech = 2.0`, `exposure = 0.30`）；其余三族：矮人（`army=26, tech=2.2, exp=0.40, rel=+0.30`, 未 `known`）、精灵（`army=18, tech=2.5, exp=0.60, rel=+0.60`, 已暴露可见）、灰烬（`army=30, tech=1.6, exp=0.70, rel=-0.50`, 已暴露可见）。

- **`env.py`（可见集合 = 精灵 + 灰烬）**：
  `[0.2500, 0.2000, 0.4000, 0.2500, 0.3000, 0.7000, 0.6667, 0.2500, 0.3125, 0.0500, 0.3333, 0.2500]`
- **`FrontierSandboxState.stepFaction`（单一最敌对对手 = 灰烬）**：
  `[0.2500, 0.2000, 0.5000, 0.2500, 0.3000, 0.7000, 1.0000, 0.2500, 0.2000, -0.5000, 0.0000, 0.2222]`

可见同一局面下，**`obs[2]`（0.40 vs 0.50）、`obs[6]`（0.667 vs 1.0）、`obs[8]`（0.3125 vs 0.20）、`obs[9]`（+0.05 vs -0.50）、`obs[10]`（0.333 vs 0.0）、`obs[11]`（0.25 vs 0.222）** 6 项特征出现明显漂移，这就是任务 14 需要统一并保留旧权重兼容路径的根本原因。

复跑脚本：`python .\docs\round1_obs_baseline.py`
