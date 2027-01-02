# 第一轮开发与自测进度表（任务 01–06 + 27）

> 原则：严禁以「写完代码」冒充「编译/实机验收」；凡本轮受环境策略限制未实跑的构建与客户端录屏，均明确标为**待本机验证**，并附一键复现命令。

## 进度总表

| 编号 | 实际改动 | 复现命令 | 预期与实测 | 证据路径 | 未测项 / 风险 |
|---:|---|---|---|---|---|
| **01** | 梳理五模块 Gradle 结构（`gradle.properties` 已为 `7.2.0`），编写本机一键验证脚本 `docs/round1_verify.ps1` | `powershell -ExecutionPolicy Bypass -File .\docs\round1_verify.ps1` | **本轮阻塞**：当前会话本地命令行工具与云端沙箱均触发系统/同步报错，无法直接跑本机 `java -version` / `gradle build` | `docs/round1_verify.ps1` | 本机 JDK 17、Gradle 8.8 路径与五模块实编结果**待本机跑脚本落盘** |
| **02** | 对照 `env.py`、`train_es.py`、`FrontierSandboxState.stepFaction`、`dark_forest_arena.html` 完成 12 维输入与 6 动作全量对照表及同一局面数值基线 | `python .\docs\round1_obs_baseline.py` | 已标明资源分母 150/120、可见集合 vs 单对手、盟友比例 vs 二值、80/90 天尺度 6 项漂移；保留现有权重未改动 | `docs/TASK02_OBS_ACTION_AUDIT.md`<br>`docs/round1_obs_baseline.py` | `round1_obs_baseline.py` 控制台实跑输出**待本机执行确认** |
| **03** | 重写 `DarkForestBrain.java`：先解析进临时数组并逐项校验 `actions` 顺序、16×12/6×16 维度、`Double.isFinite` 有限值，全部通过才原子启用；失败仅记一次明确日志并切换可解释规则保底 `predictFallback`，杜绝全零/半份参数 | 随 `gradle build` 编译，并用缺失/截断/NaN/乱序 JSON 调 `DarkForestBrain.loadFromReader` | 正常内置权重前向计算公式与原版完全等价；异常权重回退确定性规则 | `relic-ruin/src/main/java/com/aetherash/relic/DarkForestBrain.java` | Java 单元测试与实编运行**待本机验证** |
| **04** | 重构 `StrongholdBuildQueue.java` 与 `FrontierDimensionManager.java`：按 `(维度, 阵营)` 去重并发请求；**完成最后一块才写 `builtStrongholdMask`**；停服 `SERVER_STOPPING` 清空队列防切档串写；保留每 tick ≤16 格总预算 | 游戏内触发据点建造至一半退出重进 / 两人同时靠近 / 切换测试存档 | 中断重进可安全续建（已一致方块跳过），双人只建一份，既有完成标记不重建 | `relic-ruin/src/main/java/com/aetherash/relic/StrongholdBuildQueue.java`<br>`relic-ruin/src/main/java/com/aetherash/relic/FrontierDimensionManager.java` | 中途强退重进与切存档实机复测**待实机验证** |
| **05** | 在 `StrongholdBuildQueue.validateSite` 加入 9×9 水面/流体占比（>25%拒）、悬崖高差（>4格拒）、11×9×11 容器/BlockEntity 扫描与人工建筑方块保护；放块前二次检查 `getBlockEntity == null`；自动选址失败记 `REJECTED_AUTO_KEYS` 防无限重试 | 平地/悬崖/水面/放箱子/玩家木屋旁执行 `/frontier buildstronghold human` | 冲突时取消并明确报错，不覆盖箱子与已有房屋，不无限刷屏重试 | `relic-ruin/src/main/java/com/aetherash/relic/StrongholdBuildQueue.java`<br>`relic-ruin/src/main/java/com/aetherash/relic/FrontierCommands.java` | 五类地形点实机逐一触发验证**待实机验证** |
| **06** | `TacticalSquadEntity` 新增持久化字段 `IsSkirmishMock` 与 `StudioForceTargetPlayer`（`SchemaVersion=1` 兼容）；`FrontierDimensionManager` 死亡监听跳过 mock 实体（零声望/战绩污染）且 mock 实体不掉物品/经验；新增 `/frontier skirmish test [tier] [all\|2v2]` 与 `/frontier skirmish clear`，保留原指令 | `/frontier skirmish test 3 all` → 观察战况 → `/frontier skirmish clear` | 隔离演习不影响正式声望与 T4 统计，清场仅删本场 mock 实体 | `relic-ruin/src/main/java/com/aetherash/relic/TacticalSquadEntity.java`<br>`relic-ruin/src/main/java/com/aetherash/relic/FrontierCommands.java` | 实机核对四族出生/仇恨与清场范围**待实机验证** |
| **27** | 在 `FrontierCommands` 实装 `/frontier studio highground <1\|3>`、`/frontier studio gap <1\|3>`、`/frontier studio skirmish [tier]`、`/frontier studio clear`，并交付一页抖音/B站复现拍摄操作单 | 见 `docs/TASK27_FILMING_STUDIO.md` | 一键搭 4 格柱+5 格单兵（忽略声望强制锁玩家）与 3 格断沟，重拍一键清场 | `docs/TASK27_FILMING_STUDIO.md`<br>`relic-ruin/src/main/java/com/aetherash/relic/FrontierCommands.java` | 所有实拍镜头均标为**待拍**，需本机构建并进客户端实录 |

## 下一轮可直接执行的指令

在本机项目根目录先跑一次一键验证与构建脚本（落盘 `docs/round1_local_verify.log`），确认零编译错误后即可直接进测试存档验收 04/05/06/27，然后对小氖猫说：

> 「第一轮本地验证日志已生成，继续推进第二轮（任务 07–12：第一段可玩故事『铁送给谁』）。」
