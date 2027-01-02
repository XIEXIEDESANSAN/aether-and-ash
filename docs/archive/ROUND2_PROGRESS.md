# 第 2 轮开发推进记录（任务 07–12 + 任务池 19/20/21/26）

本轮围绕小G任务单的 **第 2 轮核心目标「铁送给谁」无 OP 可玩前线遭遇切片**，并顺手落地 4 项高价值 Mod 机制与平衡任务（19、20、21、26），全程遵守「零新增注册 ID、NBT `SchemaVersion=1` 向后兼容、不覆盖现有 20 张地图与两份策略权重」红线。

## 1. 已完成改动清单

### 第 2 轮主线：任务 07–12「铁送给谁」完整无 OP 可玩前线遭遇
- **任务 07（灰烬边疆入口线索）**
  - 文件：`relic-ruin/src/main/java/com/aetherash/relic/FrontierEncounterManager.java`、`FrontierDimensionManager.java`
  - 玩家通过【边疆裂隙之钥】进入 `relic_ruin:ashen_frontier` `(0, y, 0)` 后，收到一次清晰、可忽略的求援线索：正南 48 格 `(0, 48)` 有人类边境领与灰烬氏族正在争夺中立旗区，可带 8 铁锭前往西侧蓝旗 `(-16, 48)` 或东侧红旗 `(16, 48)` 交付军需，也可旁观或随时右键裂隙之钥撤离。
  - 同局不重复刷屏；玩家死亡复活或停服切换存档时自动清理会话提示缓存。
- **任务 08 & 09（前线实体军需点交互、预览确认与多人并发锁）**
  - 文件：`FrontierEncounterManager.java`、`FrontierCommands.java`、`RelicRuinMod.java`
  - 无需 OP 权限，生存玩家直接右键西侧蓝旗 `(-16, 48)` 或东侧红旗 `(16, 48)` 即可交互：
    - 首次右键：仅弹出【军需预览】与【代价提示】（目标阵营、当前全服共享声望、预计 `+15`、敌对阵营将失去本次援军机会），不扣任何物品。
    - 5 秒内再次右键（且距上次成功交付 >= 20 ticks 防连点）：调用与 `/frontier supply` 共用的 `consumeIronAndGrantSupply()` 扣除 8 个铁锭（支持背包多组分散铁锭累计，不足 8 个时扣除 0 个）。
    - 服务端主线程原子锁定 `st.encounterSupplyChoice` 与 `st.encounterSupplierName`，双人同刻交付仅首个生效，另一人收到已锁定提示且不扣铁锭。
- **任务 10（方向明确、人数封顶的前线援军）**
  - 文件：`FrontierEncounterManager.java`
  - 交付完成后，从对应侧翼（人类西侧 `-28, 48` 蓝火光柱 / 灰烬东侧 `28, 48` 烈焰光柱）刷出封顶 `2` 名援军，并附带 `isChunkLoaded` 守卫，绝不强行加载未加载区块，确保单局内不无限刷怪。
- **任务 11 & 12（15 秒夺旗胜负、回退/暂停/超时平局与战报回写）**
  - 文件：`FrontierEncounterManager.java`、`FrontierSandboxState.java`、`FrontierItems.java`、`FrontierCommands.java`
  - 接近 `(0, 48)` 时自动搭建 3 座旗帜基座并触发 3v3 基准交战（旁观不交铁即纯 3v3 演进）。
  - 旗区半径 8 格内每秒判定：单方独占 `+1s`（满 15 秒夺旗）；双方交战进度暂停；无人每秒回退 1 秒；180 秒未分胜负自动判超时平局（`资源+0`）。
  - 结算后：中心旗帜切换为胜方蓝/红旗（平局灰旗），胜方资源一次性 `+30`（封顶 120）且领地 `+1`，通过 `encounterRewardApplied` 防止重启重复领奖；结果写入 `FrontierSandboxState` NBT 并在【边疆战局沙盘图】与 `/frontier encounter status` 中可读。
  - 新增调试与三分支试拍指令：`/frontier encounter status`（非 OP 可查）、`/frontier encounter reset`（OP 一键重置遭遇，方便连续录制「旁观 / 助人类 / 助灰烬」三条分支）。

### Mod 机制与平衡任务池（19 / 20 / 21 / 26）
- **任务 19（全服共享声望语义显性化）**
  - 文件：`FrontierItems.java`、`FrontierCommands.java`、`FrontierEncounterManager.java`
  - 战局图、军需点预览、`/frontier supply` 反馈全部统一明确标注 **「全服共享声望」**，消除多人服归属误解。
- **任务 20（T4 玩家战法计数按日近因衰减）**
  - 文件：`FrontierSandboxState.java`、`FrontierItems.java`
  - 在 `runDailyDarkForestTick()` 中对 `rangedKills`、`highGroundKills`、`meleeKills` 执行每日 `Math.floor(x * 0.85)` 衰减（不归零、不跳变），并在战局图直接展示三项实时计数，方便玩家换战法后观察反制标签平滑切换。
- **任务 21（T4 反制标签可见前摇与反制信号）**
  - 文件：`TacticalSquadEntity.java`
  - `破弓`：远距加速附带云雾粒子，弹射物减伤 45% 触发时播放清脆盾牌格挡音与 `SWEEP_ATTACK` 弹反火花（提示切近战/绕侧）。
  - `登城`：加速搭脚手架时产生 `CAMPFIRE_COSY_SMOKE` 烟尘与重步音效（提示击落或打断临时脚手架）。
  - `铁壁`：抗性提升开启时爆发金色 `WAX_ON` 粒子环与轻金属音（提示拉扯 3 秒待护盾结束）。
- **任务 26（`overworldPowerScale` 主世界真实生效）**
  - 文件：`AshenGreatswordItem.java`
  - 将 `AetherConfig.get().overworldPowerScale` 精确接入灰烬重剑的主世界顺劈波伤害（`8.0f * scale`），并在物品 Tooltip 同步提示；严格限定仅在 `World.OVERWORLD` 生效，不影响原版武器与其他维度。

## 2. 验证状态说明（诚实记录）

因当前对话环境本地命令行工具受策略拦截，本轮代码改动 **尚未在本地执行 Gradle 编译或 MC 1.20.1 客户端实机运行**，以下项目均标记为 **待本机验证**：
1. `./gradlew build` 编译与 5 个 Mod JAR 打包（可运行 `powershell -ExecutionPolicy Bypass -File .\docs\round1_verify.ps1` 一键完成）。
2. MC 1.20.1 生存模式（非 OP）实机验证「铁送给谁」完整流程：
   - 入口线索只提示一次 -> 背包放 5+3 分散铁锭 -> 右键蓝旗预览不扣 -> 5 秒内再右键扣 8 铁 -> 西侧 `-28, 48` 刷 2 名蓝旗援军 -> 15 秒夺旗换蓝旗 -> 右键【边疆战局沙盘图】核对结果 -> 重启存档确认不重复加资源。
   - 使用 `/frontier encounter reset` 复测「旁观」与「助灰烬」两条分支，同时可顺手录制抖音/B站宣传视频的「抉择改变战局」对比镜头。
3. T4 词条粒子/音效与主世界灰烬重剑 `overworldPowerScale` 数值实机手感核验。

## 3. 下一轮衔接建议（第 3 轮：任务 13–18）

待本机跑通 `docs/round1_verify.ps1` 确认编译绿灯后，可直接进入 **第 3 轮（AI 离线评估基准、统一输入核对与高价值验证工具）**，优先处理：
- 任务 13：离线策略评估脚本（对比当前权重 / 随机 / 启发式基线，输出多指标报告）。
- 任务 14–16：按第 1 轮《任务 02 观测审计报告》逐项对齐 Java / Python / HTML5 观测归一化口径，并验证权重不崩溃。
