# 《苍穹与灰烬》六领袖 + 国策 AI 联合训练与云服挂机一页通

本目录（`dark_forest_sim/`）是**100% 自包含、纯 Python 3 标准库**的训练工具包，无需 GPU、无需安装第三方包、无需 MC 服务端、无需联网，可直接打包上传任意 Linux 云服后台长期挂机。

## 1. 本机快速验收（Windows）

- **小规模 10 项全自动自检**（零修正等价、非法项屏蔽、危机覆盖、1 vs 2 进程一致、损坏检查点回退、正式权重零污染）：
  ```powershell
  cd "E:\San_HUB_PLUS\项目\游戏开发\aether-and-ash"
  python .\dark_forest_sim\test_self_check.py
  ```
- **双击启动标准档联合训练**：直接双击仓库根目录的 `双击训练领袖.cmd`（默认 `--preset standard --pipeline all --workers 1 --resume auto`）。

## 2. 上传到 Linux 云服（独立运行）

只需把整个 `dark_forest_sim/` 文件夹上传到云服（如 `/root/dark_forest_sim/`），内含全部所需文件：
- `train_leaders.py` / `frontier_java_v1.py` / `train_leaders.sh`
- `leader_training.design.json` / `mandate_training.design.json`
- `generated_maps/`（20 张地形丰度图）与 `dark_forest_policy_v1.json`（对手基线）

### 常用命令（进入 `dark_forest_sim/` 后执行）

1. **先跑冒烟档确认流程正常**（约数秒）：
   ```bash
   bash train_leaders.sh --preset smoke --pipeline all
   ```
2. **后台长期挂机跑长跑档（SSH 断开后继续运行，共用 MC 云服推荐 `--workers 1`）**：
   ```bash
   nohup nice -n 15 bash train_leaders.sh --preset long --pipeline all --workers 1 --resume auto > leaders.log 2>&1 < /dev/null &
   ```
   - `nohup ... < /dev/null &` 保证**关闭 SSH 后进程继续运行**；若云服**整机重启**，重新登录执行同一条命令即可自动从最近检查点续跑（`--resume auto` 会跳过已完成阶段，只补跑剩余代数）。
3. **随时查看进度、ETA 与报告路径**（只读，不干扰训练）：
   ```bash
   bash train_leaders.sh --status
   tail -f leaders.log
   ```
4. **设置单次时长预算 / 安全暂停与续跑**：
   - 加 `--max-hours 8` 会在 8 小时到期时保存检查点并以退出码 `2` 干净退出；
   - 或手动 `kill -INT <PID>` 优雅保存检查点；下次执行同样命令带 `--resume auto` 自动接着跑。
5. **只重训国策（复用已冻结的 6 份领袖模型）**：
   ```bash
   bash train_leaders.sh --preset standard --pipeline mandate --leaders-manifest runs/<批次目录>/portable_pack/manifest.json --workers 1 --resume auto
   ```

## 3. 取回结果与接入 MC

训练完成后，查看 `runs/最新结果.txt` 即可找到最新批次路径，把整个 `runs/<批次目录>/portable_pack/` 下载回本地：
- `report.html`：中文战报首页直接写明 **「启用学习版国策」还是「保留规则版国策」**。
- `leaders/*.json`：6 份 12→16→6 领袖行动权重（5 位精度）。
- `mandate/mandate_residual_v1.json`：共享 24→12→1 国策残差权重，由游戏内独立 `MandateBrain.java` 加载与校验，模型缺失或哈希不符时自动回退规则评分。
- `manifest.json` & `fixtures/alignment_8cases.json`：模型哈希指纹与双端对齐样本。
