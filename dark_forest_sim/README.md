# 《苍穹与灰烬》黑暗森林 AI 演化模拟器 & 观战工具 (`dark_forest_sim`)

本目录是《苍穹与灰烬》(Aether & Ash) 的配套**离线多世界演化训练器、MC 风格地形生成器与网页观战器**。全部基于 **纯 Python 3 标准库 + 原生 HTML5 Canvas**，零外部依赖（无需安装 PyTorch/TensorFlow，无需 GPU），训练产出的轻量策略网络（`12 → 16(tanh) → 6`，约 3 KB JSON）可直接由 Minecraft 服务端 `DarkForestBrain` 以 `< 0.05ms` 耗时实时推理。

## 目录文件说明

| 文件 | 用途 |
| :--- | :--- |
| `dark_forest_arena.html` | **Xaero 小地图风格 64×64 区块网页观战器**（双击浏览器即开）。支持实时多族斗蛐蛐、自动连打进化、导入真实/生成的 MC 地形 JSON，以及一键导出最优权重 JSON。 |
| `gen_mc_maps.py` | **MC 1.20.1 风格多噪声地形生成器**。模拟大陆性、山脊、河流与温湿度，批量生成与游戏内 `/frontier exportmap` 完全同格式的 64×64 区块地形 JSON（含 `balanced` / `archipelago` / `highlands` / `badlands` 四种地貌）。 |
| `env.py` | **有限资源黑暗森林沙盘引擎**。支持可变的地图大小、矿脉稀缺度、3~6 阵营与 6 类动作（静默藏匿 / 侦察 / 扩张采矿 / 科技爆发 / 外交结盟 / 先发打击）。 |
| `train_es.py` | **离线进化策略（ES）训练器**。支持纯随机多世界泛化训练，或通过 `--mc-map` 读取真实/生成的 MC 地图 JSON（单文件或文件夹）针对性训练并导出权重。 |
| `train_dark_forest_colab.ipynb` | **Google Colab 免费 CPU 一键训练笔记本**。免上传地图、免装依赖，自动生成 20 张 MC 风格地图跑 120 代进化并自动下载权重。 |
| `dark_forest_policy_v1.json` | 预训练策略网络权重示例（与模组 `relic-ruin/src/main/resources/data/relic_ruin/ai/dark_forest_policy.json` 同结构）。 |

## 三种常用玩法

### 1. 浏览器直接看「真实 MC 地形斗蛐蛐」
1. 双击打开 `dark_forest_arena.html`。
2. 可直接点击 **开始** 观战或开启 **自动连打演化**。
3. 点击顶栏 **📂 导入真实MC地图**，即可载入以下任意一种地图 JSON：
   - 游戏内执行 `/frontier exportmap` 导出的 `.minecraft/config/aether-ash-mc-map.json`；
   - 由 `gen_mc_maps.py` 批量生成的任意地形 JSON。
4. 演化出满意策略后，点 **💾 导出最强权重** 即可保存为 JSON。

### 2. 本地电脑或云服务器命令行离线训练
单核 CPU + 约 25~40 MB 内存即可运行，60 代仅需约 4~6 秒。

**方式 A：用多噪声函数自动生成 20 张 MC 风格地图再训练**
```powershell
python .\gen_mc_maps.py --count 20 --out-dir .\generated_maps
python .\train_es.py --mc-map .\generated_maps --generations 100 --out .\dark_forest_policy_mc.json
```

**方式 B：直接针对你 MC 存档导出的真实地图训练**
```powershell
python .\train_es.py --mc-map .\aether-ash-mc-map.json --generations 100 --out .\dark_forest_policy_mc.json
```

**在 Linux 云 MC 服务器低优先级后台运行（不抢 MC 服务端 CPU）**
```bash
nice -n 19 python3 train_es.py --mc-map ./generated_maps --generations 150 --out ./dark_forest_policy_mc.json
```

### 3. Google Colab 免费 CPU 一键跑（免本地环境）
1. 将 `train_dark_forest_colab.ipynb` 上传至 Google Colab。
2. 点击顶部菜单 **代码执行程序 → 全部运行**。
3. 脚本会自动拉取仓库、生成 20 张 4 种地貌的 MC 风格地图、跑完 120 代进化，并在最后自动把 `dark_forest_policy_mc.json` 下载到你本地。

## 地形 JSON 格式约定（与 `/frontier exportmap` 互通）

`gen_mc_maps.py` 与游戏内 `/frontier exportmap` 输出严格统一的 `schema_version = 1` 格式：
- `biomes`：64×64 二维整型数组（`0`=水域/河流、`1`=平原、`2`=森林、`3`=高山富矿、`4`=恶地荒漠、`5`=中央苍穹裂隙高地）。
- `heights`：64×64 地表高度（MC Y 坐标 `52~124`）。
- `ores`：64×64 区块矿脉丰度权重（`0.0~4.2`）。

## 将新权重替换回 Minecraft 模组
将训练或观战器导出的权重 JSON 复制覆盖到：
```text
relic-ruin/src/main/resources/data/relic_ruin/ai/dark_forest_policy.json
```
随后重新执行 `gradle build` 即可将新大脑打包进 `relic-ruin` JAR。
