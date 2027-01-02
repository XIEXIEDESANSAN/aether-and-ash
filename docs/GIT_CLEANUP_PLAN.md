# 当前 Git 工作区整理与本地提交锚点方案（不改版本号、不推送）

> 目标：在 7.2.0 一周测试正式开跑前，把当前已编译验通（`BUILD SUCCESSFUL in 9s` + Java/Python 一致性 `PASS`）的代码与训练工具打一个干净的**本地 commit 锚点**，方便后续测试期间秒查 diff 或回滚。
> **约束**：不修改 `gradle.properties` 中的 `mod_version=7.2.0`，不执行 `git push`，不改动 20 张地图与两份正式策略文件。

## 1. 文件分类清单

### A. 应纳入本地提交的核心代码与构建提速
- `build.gradle`、`gradle.properties`、`relic-ruin/build.gradle`、`.gitignore`
- `aether-core/src/main/java/com/aetherash/core/`（`AetherCoreMod.java`、`AetherConfig.java`、`AetherCodexScreen.java`）
- `arcane-forge/src/main/java/com/aetherash/arcane/`（`ArcaneManaState.java`、`ModularWandItem.java`、`RuneDecipherScreen.java`、`SpellScrollItem.java`）
- `arcane-forge/src/main/resources/data/arcane_forge/recipes/scroll_lumos_orb_overworld.json`
- `relic-ruin/src/main/java/com/aetherash/relic/`（全部已修改项 + 新增 `FrontierEncounterManager.java`、`FrontierLeaderManager.java`、`MandateBrain.java`）
- `relic-ruin/src/test/java/com/aetherash/relic/JavaPythonParityTest.java`

### B. 应纳入本地提交的云端训练与校验套件
- `dark_forest_sim/` 下的代码与文档：`README.md`、`CLOUD_TRAINING_GUIDE.md`、`frontier_java_v1.py`、`train_leaders.py`、`train_leaders.sh`、`test_self_check.py`、`eval_baseline_readonly.py`、`gen_mc_maps.py`、`leader_training.design.json`、`mandate_training.design.json`、`train_dark_forest_colab.ipynb`
- `dark_forest_sim/generated_maps/`（20 张冻结地图）
- `dark_forest_policy_mc.json`（冻结候选基线，只读不改）
- `docs/` 下工具与文档：`WORLD_LORE_CURRENT.md`、`WEEK_TEST_PLAYER_GUIDE.md`、`TASKS_23_24_25_AUDIT.md`、`CLOUD_VERIFY_20270102_SUMMARY.md`、`RELEASE_7.3.0_DRAFT.md`、`analyze_week_test_log.py`、`round1_verify.ps1`、`gen_parity_fixtures.py`、`parity_fixtures_8cases.json`、`parity_test_mandate.json`、`task23_unattended_30d_audit.py`、`task23_unattended_30d_report.json` 等。

### C. 建议保持忽略或暂不提交的本地临时文件
- `cloud_verify_*/`（已在 `.gitignore` 中忽略）
- `dark_forest_sim/runs/`（已在 `.gitignore` 中忽略）
- `docs/round1_local_verify.log`（每次跑校验都会覆盖的本地日志，建议不提交或追加到 `.gitignore`）
- 根目录个人任务单/旧草稿（如 `给小氖猫的任务单.md`、`双击训练领袖.cmd`、`train_leaders.sh` 根目录副本等，按需保留本地即可，不必强塞进主提交）

## 2. 一键本地锚点命令（仅本地提交，不 push）

如果你确认要现在打一个本地锚点，直接在 PowerShell 运行：

```powershell
cd "E:\San_HUB_PLUS\项目\游戏开发\aether-and-ash"; git add build.gradle gradle.properties .gitignore relic-ruin/build.gradle aether-core arcane-forge relic-ruin dark_forest_sim dark_forest_policy_mc.json docs/WORLD_LORE_CURRENT.md docs/WEEK_TEST_PLAYER_GUIDE.md docs/analyze_week_test_log.py docs/round1_verify.ps1 docs/gen_parity_fixtures.py docs/parity_fixtures_8cases.json docs/parity_test_mandate.json docs/TASKS_23_24_25_AUDIT.md docs/CLOUD_VERIFY_20270102_SUMMARY.md docs/task23_unattended_30d_audit.py docs/task23_unattended_30d_report.json; git status -s
```

检查 `git status -s` 无误后，再敲本地提交（不推送）：

```powershell
cd "E:\San_HUB_PLUS\项目\游戏开发\aether-and-ash"; git commit -m "chore(7.2.0): pre-week-test milestone with frontline AI, codex, parity tests, and lore baseline"
```
