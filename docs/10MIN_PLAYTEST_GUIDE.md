# 《苍穹与灰烬》本地十分钟试玩与云服模型接入指南（任务 30）

## 1. 所需文件与依赖
- **Minecraft 版本**：`1.20.1` + **Fabric Loader** `0.16.10` + **Java 17**
- **唯一前置**：`fabric-api-0.92.13+1.20.1.jar`
- **五个自研模组 JAR**（编译后位于各子模块 `build/libs/`，取不含 `-sources` 的主 JAR）：
  1. `aether-core/build/libs/aether-core-7.2.0.jar`
  2. `aether-tech/build/libs/aether-tech-7.2.0.jar`
  3. `arcane-forge/build/libs/arcane-forge-7.2.0.jar`
  4. `wilds-peril/build/libs/wilds-peril-7.2.0.jar`
  5. `relic-ruin/build/libs/relic-ruin-7.2.0.jar`

## 2. 普通生存玩家十分钟体验路线（无需 OP）
1. 新建本地 1.20.1 Fabric 测试世界，携带【边疆裂隙之钥】、【边疆战局沙盘图】与 8 个铁锭（可拆成 5+3 两组）。
2. 右键【边疆裂隙之钥】进入灰烬边疆 `(0, y, 0)`，查看前线求援线索。
3. 向正南走 48 格至 `(0, 48)` 触发「铁送给谁」3v3 中立旗区遭遇：
   - 首次右键西侧蓝旗 `(-16, 48)` 或东侧红旗 `(16, 48)` 预览全服共享声望与代价（不扣铁）；
   - 5 秒内再次右键交付 8 铁锭，对应侧翼出现光柱与 2 名援军，独占旗区 15 秒完成夺旗换旗。
4. 右键【边疆战局沙盘图】查看：四族兵力、全服共享声望、当前 12 天任期领袖与动态国策、T4 反制计数、以及本次前线遭遇战报。

## 3. 管理员复现与调试指令（OP）
- `/frontier encounter status` / `/frontier encounter reset`：查看或一键重置「铁送给谁」前线遭遇（可连续体验旁观 / 助人类 / 助灰烬）。
- `/frontier skirmish test 3 all` / `/frontier skirmish clear`：隔离模式四族演习（不污染正式声望、战绩与掉落）。
- `/frontier pack status` / `/frontier pack reload`：查看或热重载云服训练的 6 领袖 + 国策 AI 便携包。
- `/frontier diplomacy human ash trade`：测试外交停战后战团立即停止互殴。

## 4. 接入云服训练的便携包（训练完成后）
1. 将云服生成的 `portable_pack/` 整个复制到客户端/服务端的 `config/aether-ash-pack/`（保证内部有 `manifest.json`、`leaders/*.json`、`mandate/mandate_residual_v1.json`）。
2. 游戏内执行 `/frontier pack reload`（或重启游戏），若 6 份领袖模型与国策指纹全部通过校验，即自动激活；若缺失、损坏或 `use_learned_mandate=false`，自动安全回退内置 `DarkForestBrain` 与规则版国策。
3. **一键回退**：直接删除或重命名 `config/aether-ash-pack/` 后执行 `/frontier pack reload` 即可恢复默认内置权重。
