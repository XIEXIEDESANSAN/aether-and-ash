package com.aetherash.relic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Blocks;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class FrontierCommands {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("frontier")
                    .then(CommandManager.literal("status")
                            .executes(ctx -> showStatus(ctx.getSource())))
                    .then(CommandManager.literal("supply")
                            .then(CommandManager.argument("faction", StringArgumentType.word())
                                    .executes(ctx -> supplyFaction(ctx.getSource(), StringArgumentType.getString(ctx, "faction")))))
                    .then(CommandManager.literal("encounter")
                            .then(CommandManager.literal("status")
                                    .executes(ctx -> showEncounterStatus(ctx.getSource())))
                            .then(CommandManager.literal("reset")
                                    .requires(src -> src.hasPermissionLevel(2))
                                    .executes(ctx -> resetEncounterCmd(ctx.getSource()))))
                    .then(CommandManager.literal("pack")
                            .then(CommandManager.literal("status")
                                    .executes(ctx -> {
                                        ctx.getSource().sendFeedback(() -> Text.literal("§6[AI便携包] §f" + FrontierLeaderManager.getPackStatusSummary()), false);
                                        return 1;
                                    }))
                            .then(CommandManager.literal("reload")
                                    .requires(src -> src.hasPermissionLevel(2))
                                    .executes(ctx -> {
                                        String res = FrontierLeaderManager.reloadPortablePack();
                                        ctx.getSource().sendFeedback(() -> Text.literal("§a[AI便携包重载完成] §f" + res), false);
                                        return 1;
                                    })))
                    .then(CommandManager.literal("exportmap")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> exportRealMcMap(ctx.getSource())))
                    .then(CommandManager.literal("skirmish")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> spawnSkirmish(ctx.getSource(), 3, false, false))
                            .then(CommandManager.literal("clear")
                                    .executes(ctx -> clearMockEntities(ctx.getSource(), 128.0, false)))
                            .then(CommandManager.literal("test")
                                    .executes(ctx -> spawnSkirmish(ctx.getSource(), 3, true, true))
                                    .then(CommandManager.argument("tier", IntegerArgumentType.integer(1, 4))
                                            .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"), true, true))
                                            .then(CommandManager.literal("all")
                                                    .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"), true, true)))
                                            .then(CommandManager.literal("2v2")
                                                    .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"), false, true)))))
                            .then(CommandManager.argument("tier", IntegerArgumentType.integer(1, 4))
                                    .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"), false, false))
                                    .then(CommandManager.literal("all")
                                            .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"), true, false)))))
                    .then(CommandManager.literal("studio")
                            .requires(src -> src.hasPermissionLevel(2))
                            .then(CommandManager.literal("clear")
                                    .executes(ctx -> clearMockEntities(ctx.getSource(), 64.0, true)))
                            .then(CommandManager.literal("highground")
                                    .executes(ctx -> studioHighground(ctx.getSource(), 3))
                                    .then(CommandManager.argument("tier", IntegerArgumentType.integer(1, 4))
                                            .executes(ctx -> studioHighground(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier")))))
                            .then(CommandManager.literal("gap")
                                    .executes(ctx -> studioGap(ctx.getSource(), 3))
                                    .then(CommandManager.argument("tier", IntegerArgumentType.integer(1, 4))
                                            .executes(ctx -> studioGap(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier")))))
                            .then(CommandManager.literal("skirmish")
                                    .executes(ctx -> spawnSkirmish(ctx.getSource(), 3, true, true))
                                    .then(CommandManager.argument("tier", IntegerArgumentType.integer(1, 4))
                                            .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"), true, true)))))
                    .then(CommandManager.literal("diplomacy")
                            .requires(src -> src.hasPermissionLevel(2))
                            .then(CommandManager.argument("f1", StringArgumentType.word())
                                    .then(CommandManager.argument("f2", StringArgumentType.word())
                                            .then(CommandManager.argument("stance", StringArgumentType.word())
                                                    .executes(ctx -> setDiplomacy(
                                                            ctx.getSource(),
                                                            StringArgumentType.getString(ctx, "f1"),
                                                            StringArgumentType.getString(ctx, "f2"),
                                                            StringArgumentType.getString(ctx, "stance")))))))
                    .then(CommandManager.literal("buildstronghold")
                            .requires(src -> src.hasPermissionLevel(2))
                            .then(CommandManager.argument("faction", StringArgumentType.word())
                                    .executes(ctx -> buildStrongholdHere(ctx.getSource(), StringArgumentType.getString(ctx, "faction"))))));
        });
    }

    private static int showStatus(ServerCommandSource src) {
        if (src.getEntity() instanceof ServerPlayerEntity sp) {
            FrontierItems.FrontierWarMapItem.sendWarMapReport(sp, FrontierSandboxState.get(src.getWorld()));
        } else {
            FrontierSandboxState st = FrontierSandboxState.get(src.getWorld());
            src.sendFeedback(() -> Text.literal("Ashen Frontier Day " + st.simDay + " | ResLeft=" + Math.round(st.worldResourcesLeft)), false);
        }
        return 1;
    }

    private static int supplyFaction(ServerCommandSource src, String factionKey) {
        if (!(src.getEntity() instanceof ServerPlayerEntity sp)) return 0;
        ServerWorld sw = src.getWorld();
        FrontierSandboxState st = FrontierSandboxState.get(sw);
        FrontierSandboxState.FactionData f = st.getByKey(factionKey);
        if (f == null) {
            src.sendError(Text.literal("未知阵营！请使用 human / dwarf / elf / ash"));
            return 0;
        }
        int owned = sp.getInventory().count(Items.IRON_INGOT);
        if (!FrontierEncounterManager.consumeIronAndGrantSupply(sw, sp, f.index)) {
            src.sendError(Text.literal("背包铁锭不足（需 " + FrontierEncounterManager.SUPPLY_IRON_COST
                    + " 个铁锭作为军需补给，支持多组累计，当前 " + owned + " 个，未扣除）。"));
            return 0;
        }
        src.sendFeedback(() -> Text.literal("§a[军需补给送达] §f已向 " + f.colorCode + f.displayName
                + " §f运送 8 铁锭！§e全服共享声望 +15 (当前 " + f.playerReputation
                + ")§f，并获得阵营战术庇护（全服共享声望>=30后该族小队不再主动攻击玩家）。"), false);
        return 1;
    }

    private static int showEncounterStatus(ServerCommandSource src) {
        ServerWorld frontier = src.getServer().getWorld(FrontierDimensionManager.ASHEN_FRONTIER_KEY);
        ServerWorld target = frontier != null ? frontier : src.getWorld();
        FrontierSandboxState st = FrontierSandboxState.get(target);
        String phaseStr = switch (st.encounterPhase) {
            case 1 -> "争夺中(进度 " + st.encounterCaptureProgress + "/±15s, 剩余 "
                    + Math.max(0, FrontierEncounterManager.MAX_ENCOUNTER_SECONDS - st.encounterElapsedSeconds) + "s)";
            case 2 -> "已结算";
            default -> "待触发(前往灰烬边疆 0, 48)";
        };
        src.sendFeedback(() -> Text.literal("§6[前线遭遇·铁送给谁] §f第 " + st.encounterId + " 次 | 状态: §e" + phaseStr
                + (st.lastEncounterSummary.isEmpty() ? "" : (" §7| 上次战报: §f" + st.lastEncounterSummary))), false);
        return 1;
    }

    private static int resetEncounterCmd(ServerCommandSource src) {
        ServerWorld frontier = src.getServer().getWorld(FrontierDimensionManager.ASHEN_FRONTIER_KEY);
        if (frontier == null) {
            src.sendError(Text.literal("灰烬边疆维度未加载，无法重置前线遭遇。"));
            return 0;
        }
        FrontierEncounterManager.resetEncounter(frontier);
        src.sendFeedback(() -> Text.literal("§a[前线遭遇已重置] §f可前往灰烬边疆 (0, 48) 重新体验或三分支试拍（旁观 / 助人类 / 助灰烬）。"), false);
        return 1;
    }

    private static int setDiplomacy(ServerCommandSource src, String k1, String k2, String stance) {
        FrontierSandboxState st = FrontierSandboxState.get(src.getWorld());
        FrontierSandboxState.FactionData f1 = st.getByKey(k1);
        FrontierSandboxState.FactionData f2 = st.getByKey(k2);
        if (f1 == null || f2 == null || f1.index == f2.index) {
            src.sendError(Text.literal("请填写两个不同的阵营名：human / dwarf / elf / ash"));
            return 0;
        }
        float val = switch (stance.toLowerCase()) {
            case "ally" -> 0.80f;
            case "trade" -> 0.35f;
            case "neutral" -> 0.0f;
            case "skirmish" -> -0.35f;
            case "war" -> -0.85f;
            default -> Float.NaN;
        };
        if (Float.isNaN(val)) {
            src.sendError(Text.literal("无效外交档位！可选：ally / trade / neutral / skirmish / war"));
            return 0;
        }
        st.setRelation(f1.index, f2.index, val);
        src.sendFeedback(() -> Text.literal("§d[外交斡旋] §f" + f1.colorCode + f1.displayName + " §f与 "
                + f2.colorCode + f2.displayName + " §f的外交关系已变更为：" + FrontierSandboxState.formatDiplomaticTier(val)), false);
        return 1;
    }

    private static int buildStrongholdHere(ServerCommandSource src, String factionKey) {
        ServerWorld sw = src.getWorld();
        FrontierSandboxState st = FrontierSandboxState.get(sw);
        FrontierSandboxState.FactionData f = st.getByKey(factionKey);
        if (f == null) {
            src.sendError(Text.literal("未知阵营！请使用 human / dwarf / elf / ash"));
            return 0;
        }
        BlockPos p = BlockPos.ofFloored(src.getPosition()).add(10, 0, 0);
        int y = Math.max(sw.getBottomY() + 5, sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ()));
        StrongholdBuildQueue.SiteCheckResult res = StrongholdBuildQueue.queueStronghold(sw, new BlockPos(p.getX(), y, p.getZ()), f.index, false);
        if (res.ok) {
            src.sendFeedback(() -> Text.literal("§6[分帧建造已入队] §f正在前方 (" + p.getX() + "," + y + "," + p.getZ()
                    + ") 构筑 " + f.colorCode + f.displayName + " §f前线哨堡！§7" + res.reason), false);
            return 1;
        } else {
            src.sendError(Text.literal("§e[选址保护取消] §f(" + p.getX() + "," + y + "," + p.getZ() + ") " + res.reason));
            return 0;
        }
    }

    private static int exportRealMcMap(ServerCommandSource src) {
        ServerWorld sw = src.getWorld();
        BlockPos origin = BlockPos.ofFloored(src.getPosition());
        int grid = 64;
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", 1);
        root.addProperty("dimension", sw.getRegistryKey().getValue().toString());
        root.addProperty("center_x", origin.getX());
        root.addProperty("center_z", origin.getZ());

        JsonArray biomes = new JsonArray();
        JsonArray heights = new JsonArray();
        JsonArray ores = new JsonArray();

        for (int r = 0; r < grid; r++) {
            JsonArray bRow = new JsonArray();
            JsonArray hRow = new JsonArray();
            JsonArray oRow = new JsonArray();
            for (int c = 0; c < grid; c++) {
                int wx = origin.getX() + (c - grid / 2) * 16;
                int wz = origin.getZ() + (r - grid / 2) * 16;
                int wy = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, wx, wz);
                if (wy < sw.getBottomY() + 2) wy = 64;
                RegistryEntry<Biome> bio = sw.getBiome(new BlockPos(wx, wy, wz));
                String key = bio.getKey().map(k -> k.getValue().getPath()).orElse("plains");

                int distC = Math.abs(r - grid / 2) + Math.abs(c - grid / 2);
                int code = 1;
                double ore = 0.8;
                if (distC <= 5) { code = 5; ore = 4.2; }
                else if (key.contains("ocean") || key.contains("river") || key.contains("beach") || wy <= 62) { code = 0; ore = 0.0; }
                else if (key.contains("mountain") || key.contains("peak") || key.contains("hill") || key.contains("stony") || wy >= 92) { code = 3; ore = 2.6; }
                else if (key.contains("forest") || key.contains("taiga") || key.contains("jungle") || key.contains("grove")) { code = 2; ore = 0.85; }
                else if (key.contains("badlands") || key.contains("desert") || key.contains("savanna")) { code = 4; ore = 1.1; }

                bRow.add(code);
                hRow.add(wy);
                oRow.add(ore);
            }
            biomes.add(bRow);
            heights.add(hRow);
            ores.add(oRow);
        }
        root.add("biomes", biomes);
        root.add("heights", heights);
        root.add("ores", ores);

        try {
            Path out = FabricLoader.getInstance().getConfigDir().resolve("aether-ash-mc-map.json");
            Files.writeString(out, root.toString(), StandardCharsets.UTF_8);
            src.sendFeedback(() -> Text.literal("§a[边疆导出成功] §f已将当前真实 MC 64×64 区块地形导出至：§e" + out.toAbsolutePath()), false);
            return 1;
        } catch (Exception e) {
            src.sendError(Text.literal("导出失败: " + e.getMessage()));
            return 0;
        }
    }

    private static int clearMockEntities(ServerCommandSource src, double radius, boolean clearScaffolds) {
        ServerWorld sw = src.getWorld();
        BlockPos center = BlockPos.ofFloored(src.getPosition());
        List<TacticalSquadEntity> mocks = sw.getEntitiesByClass(
                TacticalSquadEntity.class, new Box(center).expand(radius), TacticalSquadEntity::isSkirmishMock);
        for (TacticalSquadEntity e : mocks) {
            e.discard();
        }
        int clearedBlocks = 0;
        if (clearScaffolds) {
            for (int dx = -24; dx <= 24; dx++) {
                for (int dy = -6; dy <= 14; dy++) {
                    for (int dz = -24; dz <= 24; dz++) {
                        BlockPos bp = center.add(dx, dy, dz);
                        if (sw.getBlockState(bp).isOf(RelicRuinMod.TEMP_SCAFFOLD)) {
                            sw.setBlockState(bp, Blocks.AIR.getDefaultState(), 3);
                            clearedBlocks++;
                        }
                    }
                }
            }
        }
        int removedCount = mocks.size();
        int removedScaff = clearedBlocks;
        src.sendFeedback(() -> Text.literal("§a[演习清场完成] §f仅清除了 §e" + removedCount + " §f名演习测试实体"
                + (clearScaffolds ? (" 与 §e" + removedScaff + " §f个临时脚手架") : "") + "（不影响正式战局实体）。"), false);
        return removedCount;
    }

    /**
     * Task 27 Filming Studio Shot 1: 4-block-high pillar + 1 isolated T1/T3 Human Vanguard at 5 blocks horizontal gap.
     */
    private static int studioHighground(ServerCommandSource src, int tier) {
        ServerWorld sw = src.getWorld();
        BlockPos origin = BlockPos.ofFloored(src.getPosition());
        clearMockEntities(src, 48.0, true);

        int groundY = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, origin.getX(), origin.getZ());
        // Build clean 4-block stone brick pillar at origin
        for (int dy = 0; dy < 4; dy++) {
            sw.setBlockState(new BlockPos(origin.getX(), groundY + dy, origin.getZ()), Blocks.STONE_BRICKS.getDefaultState(), 3);
        }
        // Clear air above pillar and along 5-block sightline to enemy
        for (int dx = 0; dx <= 6; dx++) {
            for (int dy = 0; dy <= 6; dy++) {
                if (dx == 0 && dy < 4) continue;
                BlockPos bp = new BlockPos(origin.getX() + dx, groundY + dy, origin.getZ());
                if (sw.getBlockEntity(bp) == null) {
                    sw.setBlockState(bp, Blocks.AIR.getDefaultState(), 3);
                }
            }
        }

        if (src.getEntity() instanceof ServerPlayerEntity sp) {
            sp.teleport(sw, origin.getX() + 0.5, groundY + 4.0, origin.getZ() + 0.5, -90.0f, 22.0f);
        }

        int ex = origin.getX() + 5;
        int ez = origin.getZ();
        int ey = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, ex, ez);
        TacticalSquadEntity unit = RelicRuinMod.FRONTIER_VANGUARD.create(sw);
        if (unit != null) {
            unit.setSkirmishMock(true, true);
            unit.refreshPositionAndAngles(ex + 0.5, ey, ez + 0.5, 90.0f, 0.0f);
            unit.configureFactionTier(tier, "常规");
            if (src.getEntity() instanceof ServerPlayerEntity sp) {
                unit.setTarget(sp);
            }
            sw.spawnEntity(unit);
        }
        src.sendFeedback(() -> Text.literal("§6[试拍场·四格高台] §f已就位：4格石砖柱 + 水平5格单名 §b人类战团(T" + tier
                + ")§f（演习隔离模式，无声望/掉落污染）。重拍直接输入 §e/frontier studio clear§f。"), false);
        return 1;
    }

    /**
     * Task 27 Filming Studio Shot 2: 3-block-wide trench + 1 isolated T1/T3 Human Vanguard across the gap.
     */
    private static int studioGap(ServerCommandSource src, int tier) {
        ServerWorld sw = src.getWorld();
        BlockPos origin = BlockPos.ofFloored(src.getPosition());
        clearMockEntities(src, 48.0, true);

        int groundY = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, origin.getX(), origin.getZ());
        // Carve 3-block-wide, 3-block-deep trench at dx=2..4, dz=-3..3
        for (int dx = 2; dx <= 4; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int dy = -3; dy <= 3; dy++) {
                    BlockPos bp = new BlockPos(origin.getX() + dx, groundY + dy, origin.getZ() + dz);
                    if (sw.getBlockEntity(bp) == null) {
                        sw.setBlockState(bp, Blocks.AIR.getDefaultState(), 3);
                    }
                }
            }
        }
        if (src.getEntity() instanceof ServerPlayerEntity sp) {
            sp.teleport(sw, origin.getX() + 0.5, groundY, origin.getZ() + 0.5, -90.0f, 15.0f);
        }

        int ex = origin.getX() + 7;
        int ez = origin.getZ();
        int ey = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, ex, ez);
        TacticalSquadEntity unit = RelicRuinMod.FRONTIER_VANGUARD.create(sw);
        if (unit != null) {
            unit.setSkirmishMock(true, true);
            unit.refreshPositionAndAngles(ex + 0.5, ey, ez + 0.5, 90.0f, 0.0f);
            unit.configureFactionTier(tier, "常规");
            if (src.getEntity() instanceof ServerPlayerEntity sp) {
                unit.setTarget(sp);
            }
            sw.spawnEntity(unit);
        }
        src.sendFeedback(() -> Text.literal("§6[试拍场·三格断沟] §f已就位：3格宽断沟 + 对岸单名 §b人类战团(T" + tier
                + ")§f（演习隔离模式）。重拍输入 §e/frontier studio clear§f。"), false);
        return 1;
    }

    private static int spawnSkirmish(ServerCommandSource src, int tier, boolean fourWay, boolean isolatedMock) {
        ServerWorld sw = src.getWorld();
        BlockPos center = BlockPos.ofFloored(src.getPosition());
        FrontierSandboxState st = FrontierSandboxState.get(sw);
        String tag = isolatedMock ? "常规" : st.getDominantCounterTag();

        if (isolatedMock) {
            clearMockEntities(src, 64.0, false);
        }

        if (!fourWay) {
            if (!isolatedMock && !st.areHostile(FrontierSandboxState.IDX_HUMAN, FrontierSandboxState.IDX_ASH)) {
                st.setRelation(FrontierSandboxState.IDX_HUMAN, FrontierSandboxState.IDX_ASH, -0.75f);
            }
            for (int i = 0; i < 4; i++) {
                spawnUnit(sw, FrontierSandboxState.IDX_HUMAN, center.getX() - 10 + (i % 2) * 2, center.getZ() - 3 + i * 2, tier, tag, isolatedMock);
                spawnUnit(sw, FrontierSandboxState.IDX_ASH, center.getX() + 10 - (i % 2) * 2, center.getZ() - 3 + i * 2, tier, tag, isolatedMock);
            }
            src.sendFeedback(() -> Text.literal((isolatedMock ? "§a[隔离测试演习] " : "§6[边疆实景斗蛐蛐] ")
                    + "§f已刷出 §b4 人类战团(T" + tier + ") §fvs §c4 灰烬战帮(T" + tier + ")§f！"), false);
        } else {
            int[][] offsets = {{-11, -11}, {11, -11}, {-11, 11}, {11, 11}};
            for (int f = 0; f < 4; f++) {
                for (int i = 0; i < 3; i++) {
                    spawnUnit(sw, f, center.getX() + offsets[f][0] + i, center.getZ() + offsets[f][1], tier, tag, isolatedMock);
                }
            }
            String dipSummary = "人-矮:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(0, 1))
                    + " §7| 人-灰:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(0, 3))
                    + " §7| 矮-灰:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(1, 3))
                    + " §7| 精-灰:" + FrontierSandboxState.formatDiplomaticTier(st.getRelation(2, 3));
            src.sendFeedback(() -> Text.literal((isolatedMock ? "§a[隔离四族演习] " : "§6[四族实景混战] ")
                    + "§f已刷出四族各 3 名(T" + tier + ")！当前外交：" + dipSummary
                    + (isolatedMock ? " §7(不计声望/战绩/掉落，清场: /frontier skirmish clear)" : "")), false);
        }
        return 1;
    }

    private static void spawnUnit(ServerWorld sw, int fIdx, int x, int z, int tier, String tag, boolean isolatedMock) {
        int y = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        TacticalSquadEntity unit = FrontierDimensionManager.createSquadForFaction(sw, fIdx);
        if (unit != null) {
            unit.setSkirmishMock(isolatedMock, false);
            unit.refreshPositionAndAngles(x + 0.5, y, z + 0.5, 0, 0);
            unit.configureFactionTier(tier, tag);
            sw.spawnEntity(unit);
        }
    }
}
