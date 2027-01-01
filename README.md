# 《苍穹与灰烬》Aether & Ash — Minecraft 1.20.1 Fabric 硬核冒险 · 轻工坊 · 魔导法术 · 黑暗森林四族沙盘套件 (v7.2.0)

纯自研 5 模组联动套件（`aether-core` / `aether-tech` / `arcane-forge` / `relic-ruin` / `wilds-peril`），**仅硬依赖 `fabric-api-0.92.13+1.20.1.jar`**（Fabric Loader `>= 0.16.10`，Java 17），零侵入式渲染 Mixin，100% 兼容 **Sodium / Lithium / Indium / Iris / FerriteCore**，客户端与服务端通用。

---

## v7.1.0 ~ v7.2.0 四大种族外交沙盘、分帧据点建造与群服收口

- **四大西幻种族与差异化战术 AI（T1 → T4 可演化小队）**：
  - **人类边境领 (`frontier_vanguard`)**：均衡阵线，T2 共享仇恨黑板与残血撤退回血，T3 遇高台/沟壑搭 45 秒自动风化临时脚手架（`temp_scaffold`）强渡登城，T4 根据玩家近期击杀习惯挂载反制词条（`破弓`/`登城`/`铁壁`）。
  - **深炉矮人 (`deepforge_vanguard`)**：高血高护甲，工兵搭桥/登城冷却大幅缩短，半血自动触发抗性壁垒。
  - **星林精灵 (`starwood_ranger`)**：高移速中距离魔导游击弹幕（附带星辉粒子与缓慢减速），T3+ 触发符文加速。
  - **灰烬氏族 (`ash_raider`)**：高压扩张与激进突袭阵营。
- **五档动态外交 & 抗霸同盟**：
  - 6 组阵营两两维护 **全面开战 ↔ 边境摩擦 ↔ 中立观望 ↔ 通商贸易 ↔ 同盟协防**；小队严格按外交立场协同或互殴（同盟不内讧）。
  - 某阵营综合实力超过其余三族均值 `1.45×` 时自动触发**抗霸同盟**防滚雪球。
  - 玩家可通过 `/frontier supply <human|dwarf|elf|ash>` 运送军需刷声望（声望 `≥ 30` 免遭该族主动攻击并获阵营庇护）或通过 `/frontier diplomacy` 斡旋。
- **据点分帧实体化队列 (`StrongholdBuildQueue`)**：
  - 玩家靠近四族象限据点（`±240, ±240`）或运行 `/frontier buildstronghold <faction>` 时，以每 tick `≤ 16` 格的速度分帧构筑四种种族风格前线哨堡，零 TPS 抖动。
- **11 章图文《苍穹秘典》与服务端细粒度配置**：
  - `AetherCodexScreen` 扩充至 11 章，收录魔导法杖、轻工坊/Create 软适配、四族外交与「苍穹裂隙大灾变」世界观残页（完整设定见 `LORE.md`）。
  - `config/aether-ash.json` 支持 `/aether reload` 热重载，新增 `overworldPowerScale`、`aiEvolutionSpeed`、`frontierSimIntervalDays`、`diplomacyFrequency`、`enableStrongholdBuildQueue`。

---

## v7.0.x 「灰烬边疆」固定维度与黑暗森林 AI 真实地形闭环

- **固定边界沙盘维度 (`relic_ruin:ashen_frontier`)**：沿用 MC 原生噪声与生物群系生成器，外围由灰烬迷雾锁死在 `±640`（1280×1280 格），持**边疆裂隙之钥 (`frontier_rift_key`)**往返主世界，持**边疆战局沙盘图 (`frontier_war_map`)**查看实时态势。
- **超轻量内置神经网络 (`DarkForestBrain`)**：纯 Java 推理 `12 → 16 (tanh) → 6` 策略网络，单次决策 `< 0.05ms`，内存占用 `< 1MB`。
- **真实 MC 地图导出 & 离线演化训练 / 网页观战**：
  - 游戏内输入 `/frontier exportmap` 导出当前周围 64×64 区块真实地形至 `config/aether-ash-mc-map.json`。
  - 双击打开 `dark_forest_sim/dark_forest_arena.html`（Xaero 小地图风格 64×64 区块观战器）可直接导入该 JSON 观战与演化。
  - 也可通过 `dark_forest_sim/train_es.py --mc-map` 或 Google Colab 笔记本 `dark_forest_sim/train_dark_forest_colab.ipynb` 离线批量训练权重。
  - 游戏内输入 `/frontier skirmish [1-4] [all]` 可在当前真实 3D 地形一键开打阵营斗蛐蛐演习。

---

## v6.4.0 ~ v6.5.0 主世界战力重调、魔导法术与中世纪轻工坊

- **主世界战力梯度重梳理**：下调主世界过早超模的远程/近战/闪现遗物，将高阶法杖、铭文与终局装备后移至下界、末地与「灰烬边疆」。
- **双轨魔导法术与 Noita 式法杖编排 (`arcane-forge`)**：
  - 轻量法力池与 ActionBar HUD，6 大法术 + 3 类修饰符（双重施法 / 加速 / 余烬触发，限 1 层嵌套防卡服），铁木杖（2 槽）→ 灰铁杖（3 槽）→ 苍穹大杖（4 槽）。
  - 双轨学习：右键未学卷轴打开 **5×5 符文连线解密界面**（+35% 领悟度），或直接插入法杖实战**借杖顿悟**（+5%/次）。
- **中世纪轻工坊与 Create 软适配 (`aether-tech`)**：
  - 新增中世纪水车（自动给附近淬火槽补水+加速熔炉）、高空风车帆（`Y≥72` 露天加速）、边境邮箱、路标与掉落物自动淬火。
  - 通过 `fabric:load_conditions` 提供 **Create Fabric 机械动力软适配**（装有 Create 自动启用鼓风机/注液器/辊压联动配方，未装零报错）。

---

## 核心基础与开服热升级保障（v6.0 ~ v6.3 延续特性）

- **数据结构冻结**：全量注册表 ID 只增不删、绝不改名；所有持久化 NBT 锁定 `SchemaVersion = 1` 与防御式读取，好友服老存档可安全热升级。
- **中世纪真实两步淬火 + 武器铭文 + 磨刀石**：矿锭烧成炽热坯料后入淬火水槽锻造；铁砧/锻造台潜行右键刻录唯一铭文。
- **三大防逃课 Boss & 15 种三维度地标**：荒野焦炎骑士、余烬典狱长、灰烬苍穹主宰均配领域结界、反搭高跃击、石柱过载破防与战利品雕像。
- **联机护航基建**：死亡灵魂石碑 (`soul_grave`)、团队集结信号弹、公用悬赏板、营地战旗、以太传送碑与原版村庄边防重制。

---

## 安装与开服指南

1. **运行环境**：Minecraft **1.20.1** + Fabric Loader `>= 0.16.10` + Java 17。
2. **下载成品**：前往本仓库右侧 **Releases** 页面下载最新 `v7.2.0` 的 **5 个 `.jar`**（`aether-core`、`aether-tech`、`arcane-forge`、`relic-ruin`、`wilds-peril`）。
3. **放入 `mods/`**：连同 `fabric-api-0.92.13+1.20.1.jar` 一起放进客户端与服务端的 `mods/` 目录（替换旧版 5 个 JAR 即可安全热升级）。
4. **常用指令**：
   - `/aether reload`（热重载配置） | `/aether perf`（查看 TPS/MSPT/内存） | `/aether status`（血月倒计时）
   - `/frontier status` | `/frontier supply <human|dwarf|elf|ash>` | `/frontier skirmish [1-4] [all]` | `/frontier exportmap`
