# `docs/` 文档与工具目录索引

## 1. v8.0 核心设计与开工蓝图（当前主方向）
- `WORLD_LORE_V2_DIRECTION.md` — v8.0 世界观定稿（双位面空间裂隙、四大魔法学派、生命周期与粮仓战术、五大智慧文明、魔物生态与霸主巢穴）
- `V8_BUILD_ROADMAP.md` — v8.0 五大里程碑（M1~M5）代码落点、云端训练规划与开工清单

## 2. v7.2.0 一周测试与运维工具
- `WEEK_TEST_PLAYER_GUIDE.md` — 给群服测试玩家的 1 页游玩与反馈指南
- `10MIN_PLAYTEST_GUIDE.md` — 10 分钟快速验收清单
- `analyze_week_test_log.py` — 零依赖 Python 3 测试服日志一键体检脚本
- `WORLD_LORE_CURRENT.md` — v7.2.0 代码库现有世界观与设定底稿
- `GIT_CLEANUP_PLAN.md` — 7.2.0 本地 Git 锚点方案
- `organize_and_sync.ps1` — 项目目录整理与本地 Git 同步辅助脚本（零删除、只归档）

## 3. 构建、校验与一致性脚本（保留在 `docs/` 根目录供脚本调用）
- `round1_verify.ps1` — 本地离线并行编译 + Java/Python 一致性一键验证脚本
- `gen_parity_fixtures.py` / `parity_fixtures_8cases.json` / `parity_test_mandate.json` — Java-Python 312 项数值一致性夹具
- `task23_unattended_30d_audit.py` / `task23_unattended_30d_report.json` — 30 天无人值守资源枯竭审计
- `round1_obs_baseline.py` — 早期观测向量基线脚本
- `领袖模型一键训练任务书.md` / `国策AI联合批训接入.md` — 云端联合训练规范

## 4. 历史进度与归档（运行 `organize_and_sync.ps1` 后收纳至 `docs/archive/`）
- `ROUND1_PROGRESS.md`、`ROUND2_PROGRESS.md`、`TASK02_OBS_ACTION_AUDIT.md`、`TASKS_23_24_25_AUDIT.md`、`CLOUD_VERIFY_20270102_SUMMARY.md`、`RELEASE_7.3.0_DRAFT.md`、`给小氖猫的任务单.md` 等阶段性记录
