package com.aetherash.relic;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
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
                    .requires(src -> src.hasPermissionLevel(2))
                    .then(CommandManager.literal("exportmap")
                            .executes(ctx -> exportRealMcMap(ctx.getSource())))
                    .then(CommandManager.literal("skirmish")
                            .executes(ctx -> spawnSkirmish(ctx.getSource(), 3))
                            .then(CommandManager.argument("tier", IntegerArgumentType.integer(1, 4))
                                    .executes(ctx -> spawnSkirmish(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "tier"))))));
        });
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
                    + " §7（可直接在 dark_forest_arena.html 点击“导入真实MC地图”观战与训练！）"), false);
            return 1;
        } catch (Exception e) {
            src.sendError(Text.literal("导出失败: " + e.getMessage()));
            return 0;
        }
    }

    private static int spawnSkirmish(ServerCommandSource src, int tier) {
        ServerWorld sw = src.getWorld();
        BlockPos center = BlockPos.ofFloored(src.getPosition());
        FrontierSandboxState st = FrontierSandboxState.get(sw);
        String tag = st.getDominantCounterTag();

        for (int i = 0; i < 4; i++) {
            int hx = center.getX() - 10 + (i % 2) * 2;
            int hz = center.getZ() - 3 + i * 2;
            int hy = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, hx, hz);
            TacticalSquadEntity.FrontierVanguardEntity human = RelicRuinMod.FRONTIER_VANGUARD.create(sw);
            if (human != null) {
                human.refreshPositionAndAngles(hx + 0.5, hy, hz + 0.5, -90, 0);
                human.configureTier(tier, tag, true);
                sw.spawnEntity(human);
            }

            int ax = center.getX() + 10 - (i % 2) * 2;
            int az = center.getZ() - 3 + i * 2;
            int ay = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, ax, az);
            TacticalSquadEntity.AshRaiderEntity ash = RelicRuinMod.ASH_RAIDER.create(sw);
            if (ash != null) {
                ash.refreshPositionAndAngles(ax + 0.5, ay, az + 0.5, 90, 0);
                ash.configureTier(tier, tag, false);
                sw.spawnEntity(ash);
            }
        }
        src.sendFeedback(() -> Text.literal("§6[边疆实景斗蛐蛐] §f已在前方刷出 §b4 名人类边境战团(T" + tier
                + ") §fvs §c4 名灰烬战帮精锐(T" + tier + ")§f！切换旁观模式即可围观它们在真实地形搭桥互殴！"), false);
        return 1;
    }
}
