# 任务 23 / 24 / 25 推进与代码审计记录

基于 v7.2.0 源码核查，覆盖任务单中 **23（边疆长期无人变化）**、**24（主世界开荒前三步）** 与 **25（法杖双轨学习路径）**。

## 任务 23：边疆长期无人时的变化与耗尽后玩法建议

### 1. 源码机制核查（`FrontierDimensionManager.java` & `FrontierSandboxState.java`）
- **无人 vs 有人**：宏观日结由 `END_SERVER_TICK` 每 200 tick 检查 `frontier.getTimeOfDay() / 24000L >= st.lastSimWorldDay + intervalDays` 触发，**不要求边疆维度内有玩家**。只要服务器运行且主世界时间推进，边疆四族就会继续每日推演；而微观实体刷怪与哨堡实体化（第 88–145 行）仅在 `frontier.getPlayers()` 非空时触发，无人时零实体开销。
- **睡觉跳日 / `/time add`**：睡觉将 `timeOfDay` 推进至次日清晨时，`curDay` 加 1，会正常触发 1 次日结；若通过指令一次性跳过多天，代码直接执行 `st.lastSimWorldDay = curDay`，只结算 1 次，不会一次性补跑多天造成卡顿。
- **重启持久化**：`simDay`、`worldResourcesLeft`、`lastSimWorldDay` 与四族状态全部存入主世界 `PersistentState` (`relic_frontier_sandbox`, `SchemaVersion=1`)，重启不重置、不重复扣日。
- **30 天数值走势复现脚本**：已提供只读脚本 `docs/task23_unattended_30d_audit.py`（基于与 Java 1:1 对齐的 `frontier_java_v1.py`），运行后输出内置权重与 MC 候选权重 30 天资源池/资源/军力/科技走势并保存至 `docs/task23_unattended_30d_report.json`。

### 2. 公共资源池耗尽后的玩法机制（已实现，可热重载配置）
1. **12 日换届地脉再生（`enableTermVeinRegen`，默认 `true`）**：在 `FrontierLeaderManager.ensureLeadersAndTransitions` 中，每当任期换届且 `worldResourcesLeft < 60.0` 时，公共资源池自动涌出 `+40.0`（不超过上限 `maxWorldResources`）并播报战报，避免长期无人后全员锁死在零库存状态。
2. **无人休眠开关（`pauseFrontierWhenEmpty`，默认 `false`）**：在 `AetherConfig` 与 `FrontierDimensionManager` 中新增开关，开启后当边疆维度内无玩家时暂停宏观日结，同时同步 `lastSimWorldDay` 防止玩家重新进入时突发补跑多天。

## 任务 24：主世界新玩家前三步串联与生存卡点

### 1. 已完成的秘典串联与卡点修复
- `AetherCodexScreen.java`：新增 **第十二章《主世界开荒前三步路线》**（填满目录 2×6 网格第 12 格，不改动 1–11 章原有编号），一页串联 **首次淬火 → 首次装杖 → 边疆裂隙之钥**；并修正第二章 `虚空晶碎` 描述，补全主世界 `4 黑曜石 + 1 末影珍珠 → 2 虚空晶碎` 配方。
- `arcane-forge/src/main/resources/data/arcane_forge/recipes/scroll_lumos_orb_overworld.json`：新增纯主世界配方（`1 纸 + 1 秘法琥珀 + 2 火把 → 流光照明卷轴`），保留原有萤石粉配方不变，彻底打通纯主世界前期首次装杖卡点（卡点 A）。

### 2. 按生存配方逐步走查与实际卡点
| 步骤 | 核心物品与配方 | 前置材料来源 | 实际卡点 |
|---|---|---|---|
| ① 首次淬火 | `aether_core:quenching_trough`（6石砖+1铁桶+1铁锭）+ 水桶；熔炉烧铜/铁得炽热坯料，右键水槽淬火 | 纯主世界石/铁/铜即可 | 无卡点，走通顺畅 |
| ② 首次装杖 | `arcane_forge:ironwood_wand`（1秘法琥珀+1淬火铜锭+1木棍）；`arcane_forge:scroll_lumos_orb`（1纸+1秘法琥珀+1萤石粉） | 秘法琥珀挖煤/铜矿 9% 伴生；淬火铜锭来自① | **卡点 A**：首张可合成卷轴 `scroll_lumos_orb` 需要**萤石粉**，主世界前期若未遇女巫或牧师村民，必须进下界才能拿到第一张卷轴 |
| ③ 边疆裂隙之钥 | `relic_ruin:frontier_rift_key`（3苍穹碎晶+1虚空晶碎+1余烬钢锭） | 苍穹碎晶铁矿 11% 伴生；虚空晶碎 = 4黑曜石+1末影珍珠；余烬钢锭 = 4铁+1煤+**1烈焰粉** | **卡点 B**：`余烬钢锭`强制依赖**烈焰粉**（必须下界要塞打烈焰人），意味着进灰烬边疆的前置门槛天然绑在下界中后期 |

## 任务 25：法杖双轨学习路径核验与进度可视化改造

### 1. 双轨路径代码核验（`SpellScrollItem.java`, `RuneDecipherScreen.java`, `ArcaneNetworking.java`, `ModularWandItem.java`, `ArcaneManaState.java`）
- **路径 1（符文连线解密）**：右键未满级卷轴打开 5×5 非交叉三色连线，服务端校验一次性 `PENDING_SEEDS` 防重放，完成后调用 `addMastery(player, spellId, 35, false)`（每次 `+35%`，3 次即满 `100%`）。
- **路径 2（法杖实战借杖顿悟）**：副手持卷轴、主手持法杖潜行+右键写入槽位；有效施法（`castSpell` 返回 `true`）且距上次实战顿悟满 30 tick（1.5 秒）时调用 `addMastery(sp, id, 5, true)`（每次 `+5%`，20 次满 `100%`），未领悟期间承受 `+20%` 耗蓝与 `+2.5°` 散射惩罚。
- **满值、死亡与重连持久化**：`addMastery` 内做 `Math.min(100, prev + delta)` 封顶且 `prev >= 100` 直接返回；数据存储在主世界 `PersistentState`（`aether_arcane_mana`）按玩家 `UUID` 映射，每次增量调用 `markDirty()`，死亡重生与断线重连均完整保留领悟度。

### 2. 本轮可视化改造（让玩家明确看见下次操作进度）
- `RuneDecipherScreen.java`：标题下方直接显示 `领悟进度: X% / 100% · 本次完成 +35% → Y%`，并在进度条上叠加蓝色预览段。
- `SpellScrollItem.java` & `ModularWandItem.java`：物品 Tooltip 写明两条途径的精确单次增量（`+35%/次` 与 `+5%/次`，含 1.5s 冷却与未领悟惩罚说明）。
- `ArcaneManaState.java`：解密与实战顿悟提示均显示本次实际 `+delta%`、当前进度以及距满级还需的近似次数。

## 待实机验证项
- 本地五模块编译验证（`docs/round1_verify.ps1`）与 30 天无人仿真脚本（`docs/task23_unattended_30d_audit.py`）待本机执行。
- 客户端实机体验待测：打开《苍穹秘典》第 12 章检查排版不越界；同一卷轴实测解密与实战顿悟界面/提示显示及死亡重连保留；主世界睡觉跳日与无人挂机实测边疆日结。
