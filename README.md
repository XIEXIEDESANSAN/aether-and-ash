# 《苍穹与灰烬》Aether & Ash — Minecraft 1.20.1 Fabric 硬核冒险轻科技轻魔法模组套件 (v6.0.0 跨维度与轻工业开服定型版)

纯自研 5 模组联动套件，**仅依赖 `fabric-api-0.92.13+1.20.1.jar`**（Fabric Loader `>= 0.16.10`，Java 17），零侵入式渲染 Mixin，100% 兼容 **Sodium / Lithium / Indium / Iris / FerriteCore**，客户端与服务端通用。

---

## 一、数据结构定型与开服热升级保障（v6.0.0 Schema Freeze）

为了让你和群友开服后**后续升级小版本绝不丢物品、不坏档、不丢传送点与机器储能**，v6.0.0 已正式锁定以下数据规范：
1. **全量注册表 ID 冻结**：所有 5 个模组的方块、物品、方块实体、实体、附魔、状态效果与进度 ID 已定型，后续 6.x 更新**只增不删、绝不改名**。
2. **全持久化 NBT 带 `SchemaVersion = 1` 与防御式读取**：`BloodMoonState`、`WaystoneState`、`SoulGraveBlockEntity`、`TechMachineBlockEntity`、`AetherHarvesterBlockEntity`、`AetherItemConduitBlockEntity`、`RunicAltarBlockEntity`、`ArcanePedestalBlockEntity` 均写入 `SchemaVersion` 字段，并对所有字段做 `contains` 兼容校验与默认值回退。
3. **配置文件版本锁 (`config/aether-ash.json`, `configVersion = 2`)**：自动合并旧配置与新字段，管理员随时可通过 `/aether reload` 热重载而不覆盖手改项。

---

## 二、v6.0.0 大版本更新内容（克制不超模，完整三维度闭环）

1. **修复《苍穹秘典》翻页重置问题**：关闭攻略书后重新打开，现在会**自动记忆上次阅读的章节页码**，不再回到第一页。
2. **跨维度与地下洞穴地形扩张（主世界 11 种地表 + 2 种地下洞穴 + 下界 1 种 + 末地 1 种 = 15 种地标）**：
   - **地下「苍穹晶洞 (Aether Crystal Cavern)」**：深层地下（Y=-38~9）生成由深板岩、方解石、紫水晶与苍穹矿石包裹的发光晶洞，内置探险补给箱。
   - **地下「灰烬矿道秘窟 (Ashen Mine Vault)」**：中层地下（Y=6~33）生成的废弃石砖木梁矿窟，内含原版铁/铜矿簇、工作台熔炉与前期矿工补给箱。
   - **下界「余烬哨塔」**：安全贴地生成于下界，含余烬钢、烈焰棒、极低概率下界合金碎片与下界护符。
   - **末地「虚空星辉方尖碑」**：生成于末地外岛（避开主岛龙战区），含虚空晶碎、末影珍珠、苍穹合金与末地护符。
   - **2 件机制向跨维度副手遗物（不堆攻击面板）**：
     - `虚空锚定护符 (void_anchor_charm)`：坠入虚空时自动向上传送至安全高度并赋予 10 秒缓降 + 5 秒抗性 II（90 秒冷却）。
     - `余烬踏火护符 (nether_stride_charm)`：在下界或着火时自动赋予防火与速度 I。
3. **轻工业物流与基地自动化（`aether-tech`）**：
   - `魔导物品导管 (aether_item_conduit)`：定向传输管道，错峰低开销每秒从后方容器抽取最多 4 个物品送入前方容器，配合粉碎机/熔炉/箱子轻松搭出矿石翻倍烧炼线。
   - `自动农田收割塔 (aether_harvester)`：接入以太电网（每次收割成熟作物耗 40 AE），每 2 秒巡检 7×7 农田，自动收割并补种，产物直入相邻箱子/漏斗。
4. **血月守夜结算奖励 & NPC 悬赏进阶交易**：
   - 第 7 夜猩红蚀月期间全服累计击杀达标（默认 8 只，可在 `config/aether-ash.json` 调整 `bloodMoonRewardKills`），黎明自动向参与守夜的玩家发放 **2 猩红结晶 + 4 绿宝石**。
   - 边境斥候与秘典学者新增精英掉落物悬赏兑换（可换信号弹、余烬踏火护符、虚空锚定护符）。
5. **联机护航与彩蛋完整保留**：死亡灵魂石碑 (`soul_grave`)、团队集结信号弹 (`rally_flare`)、小氖猫的发光铃铛 (`neon_cat_bell`)、`/aether perf` 与 `/aether reload`、完整 **27 项进度树**。

---

## 三、安装与升级指南
1. 环境：**Minecraft 1.20.1 + Fabric Loader ≥ 0.16.10 + Java 17**。
2. 删除 `mods/` 里旧版 5 个 `.jar`，放入本次压缩包 `mods/` 里的 **5 个 `*-6.0.0.jar`** 与 **`fabric-api-0.92.13+1.20.1.jar`**（客户端服务端通用）。
