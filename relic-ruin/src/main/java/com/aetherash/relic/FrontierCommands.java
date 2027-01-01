package com.aetherash.relic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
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
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class FrontierCommands {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("frontier")
                    .then(CommandManager.literal("status")
                            .executes(ctx -> showStatus(ctx.getSource())))
                    .then(CommandManager.literal("supply")
                            .then(CommandManager.argument("faction", StringArgumentType.word())
                                    .executes(ctx -> supplyFaction(ctx.getSource(), StringArgumentType.getString(ctx, "faction")))))
                    .then(CommandManager.literal("exportmap")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> exportRealMcMap(ctx.getSource())))
                    .then(CommandManager.literal("skirmish")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> spawnSkirmish(ctx.getSource(), 3, false))
                            .then(CommandManager.argument("tier", IntegerArgumentType.integer(1, 4))
                                    .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"), false))
                                    .then(CommandManager.literal("all")
                                            .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"), true)))))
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
        FrontierSandboxState st = FrontierSandboxState.get(src.getWorld());
        FrontierSandboxState.FactionData f = st.getByKey(factionKey);
        if (f == null) {
            src.sendError(Text.literal("未知阵营！请使用 human / dwarf / elf / ash"));
            return 0;
        }
        // Consume 8 iron ingots as supply shipment
        int needed = 8;
        int owned = sp.getInventory().count(Items.IRON_INGOT);
        if (owned < needed) {
            src.sendError(Text.literal("背包铁锭不足（需 8 个铁锭作为军需补给，当前 " + owned + " 个）。"));
            return 0;
        }
        int rem = needed;
        for (int i = 0; i < sp.getInventory().size() && rem > 0; i++) {
            ItemStack stck = sp.getInventory().getStack(i);
            if (stck.isOf(Items.IRON_INGOT)) {
                int take = Math.min(rem, stck.getCount());
                stck.decrement(take);
                rem -= take;
            }
        }
        f.resources += 25.0f;
        f.army = Math.min(120.0f, f.army + 4.0f);
        f.playerReputation = Math.min(100, f.playerReputation + 15);
        st.markDirty();

        // Grant racial tactical boon
        switch (f.index) {
            case FrontierSandboxState.IDX_DWARF -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 2400, 0));
            case FrontierSandboxState.IDX_ELF -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 2400, 0));
            case FrontierSandboxState.IDX_ASH -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 2400, 0));
            default -> sp.addStatusEffect(new StatusEffectInstance(StatusEffects.HERO_OF_THE_VILLAGE, 2400, 0));
        }
        src.sendFeedback(() -> Text.literal("§a[军需补给送达] §f已向 " + f.colorCode + f.displayName
                + " §f运送 8 铁锭！声望 §e+15 (当前 " + f.playerReputation + ")§f，并获得阵营战术庇护（声望>=30后该族小队不再主动攻击你）。"), false);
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
        StrongholdBuildQueue.queueStronghold(sw, new BlockPos(p.getX(), y, p.getZ()), f.index);
        src.sendFeedback(() -> Text.literal("§6[分帧建造已入队] §f正在前方 (" + p.getX() + "," + y + "," + p.getZ()
                + ") 分帧构筑 " + f.colorCode + f.displayName + " §f前线哨堡！"), false);
        return 1;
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
                int code = 1; // Plains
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
            src.sendFeedback(() -> Text.literal("§a[边疆导出成功] §f已将当前真实 MC 64×64 区块地形导出至：§e" + out.toAbsolutePath()
                    + " §7（可直接在 dark_forest_arena.html 导入或喂给 train_es.py 离线训练！）"), false);
            return 1;
        } catch (Exception e) {
            src.sendError(Text.literal("导出失败: " + e.getMessage()));
            return 0;
        }
    }

    private static int spawnSkirmish(ServerCommandSource src, int tier, boolean fourWay) {
        ServerWorld sw = src.getWorld();
        BlockPos center = BlockPos.ofFloored(src.getPosition());
        FrontierSandboxState st = FrontierSandboxState.get(sw);
        String tag = st.getDominantCounterTag();

        if (!fourWay) {
            // Ensure Human & Ash are hostile for the skirmish
            if (!st.areHostile(FrontierSandboxState.IDX_HUMAN, FrontierSandboxState.IDX_ASH)) {
                st.setRelation(FrontierSandboxState.IDX_HUMAN, FrontierSandboxState.IDX_ASH, -0.75f);
            }
            for (int i = 0; i < 4; i++) {
                spawnUnit(sw, FrontierSandboxState.IDX_HUMAN, center.getX() - 10 + (i % 2) * 2, center.getZ() - 3 + i * 2, tier, tag);
                spawnUnit(sw, FrontierSandboxState.IDX_ASH, center.getX() + 10 - (i % 2) * 2, center.getZ() - 3 + i * 2, tier, tag);
            }
            src.sendFeedback(() -> Text.literal("§6[边疆实景斗蛐蛐] §f已刷出 §b4 人类战团(T" + tier + ") §fvs §c4 灰烬战帮(T" + tier + ")§f！"), false);
        } else {
            // Four-way free-for-all: 3 units per faction at 4 corners
            int[][] offsets = {{-11, -11}, {11, -11}, {-11, 11}, {11, 11}};
            for (int f = 0; f < 4; f++) {
                for (int i = 0; i < 3; i++) {
                    spawnUnit(sw, f, center.getX() + offsets[f][0] + i, center.getZ() + offsets[f][1], tier, tag);
                }
            }
            src.sendFeedback(() -> Text.literal("§6[四族实景混战] §f已刷出 §b人类§f/§6深炉矮人§f/§a星林精灵§f/§c灰烬氏族 §f各 3 名(T" + tier
                    + ")，将严格按当前五档外交关系自动协同或互殴！"), false);
        }
        return 1;
    }

    private static void spawnUnit(ServerWorld sw, int fIdx, int x, int z, int tier, String tag) {
        int y = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        TacticalSquadEntity unit = FrontierDimensionManager.createSquadForFaction(sw, fIdx);
        if (unit != null) {
            unit.refreshPositionAndAngles(x + 0.5, y, z + 0.5, 0, 0);
            unit.configureFactionTier(tier, tag);
            sw.spawnEntity(unit);
        }
    }
}
