package com.aetherash.relic;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

public class FrontierDimensionManager {
    public static final RegistryKey<World> ASHEN_FRONTIER_KEY = RegistryKey.of(
            RegistryKeys.WORLD, new Identifier(RelicRuinMod.MOD_ID, "ashen_frontier"));
    public static final int BORDER_RADIUS = 640; // Fixed 1280x1280 bounded theater!

    public static void registerEvents() {
        // Track player combat habits for T4 AI counter-adaptation
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity.getWorld().isClient || !(entity.getWorld() instanceof ServerWorld sw)) return;
            if (source.getAttacker() instanceof ServerPlayerEntity sp && entity instanceof TacticalSquadEntity) {
                FrontierSandboxState st = FrontierSandboxState.get(sw);
                if (source.isIndirect()) st.rangedKills++;
                else if (sp.getY() - entity.getY() >= 2.2) st.highGroundKills++;
                else st.meleeKills++;
                st.markDirty();
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ServerWorld frontier = server.getWorld(ASHEN_FRONTIER_KEY);
            if (frontier == null) return;

            // 1. Daily Dark Forest Macro Simulation (zero-entity-cost pure math!)
            if (server.getTicks() % 200 == 0) {
                FrontierSandboxState st = FrontierSandboxState.get(frontier);
                long curDay = frontier.getTimeOfDay() / 24000L;
                if (curDay > st.lastSimWorldDay) {
                    st.lastSimWorldDay = curDay;
                    String news = st.runDailyDarkForestTick();
                    if (!news.isEmpty()) {
                        for (ServerPlayerEntity p : frontier.getPlayers()) {
                            p.sendMessage(Text.literal("§8[灰烬边疆战报] " + news), false);
                        }
                    }
                }
            }

            // 2. Enforce Fixed +-640 Ash Mist Boundary + Local Squad Materialization
            if (server.getTicks() % 20 == 0) {
                for (ServerPlayerEntity p : frontier.getPlayers()) {
                    double x = p.getX(), z = p.getZ();
                    if (Math.abs(x) > BORDER_RADIUS || Math.abs(z) > BORDER_RADIUS) {
                        double cx = Math.max(-BORDER_RADIUS + 6, Math.min(BORDER_RADIUS - 6, x));
                        double cz = Math.max(-BORDER_RADIUS + 6, Math.min(BORDER_RADIUS - 6, z));
                        p.requestTeleport(cx, p.getY(), cz);
                        frontier.spawnParticles(ParticleTypes.LARGE_SMOKE, cx, p.getY() + 1.0, cz, 18, 1.0, 1.0, 1.0, 0.03);
                        p.sendMessage(Text.literal("§8[灰烬迷雾] §7已抵达灰烬边疆边界 (±" + BORDER_RADIUS + ")，前方迷雾不可穿越。"), true);
                    }
                }
            }

            // 3. Controlled micro squad spawning near Central Rift Highland (0, 0) when players are present
            if (server.getTicks() % 400 == 0 && !frontier.getPlayers().isEmpty()) {
                FrontierSandboxState st = FrontierSandboxState.get(frontier);
                for (ServerPlayerEntity p : frontier.getPlayers()) {
                    int nearbySquad = frontier.getEntitiesByClass(TacticalSquadEntity.class,
                            new Box(p.getBlockPos()).expand(48.0), e -> e.isAlive()).size();
                    if (nearbySquad < 3 && p.getBlockPos().getSquaredDistance(0, p.getY(), 0) < 350 * 350) {
                        int sx = p.getBlockX() + (frontier.random.nextBoolean() ? 22 : -22);
                        int sz = p.getBlockZ() + (frontier.random.nextBoolean() ? 22 : -22);
                        int sy = frontier.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                        if (sy > frontier.getBottomY() + 5) {
                            boolean spawnAsh = p.getX() >= 0;
                            TacticalSquadEntity unit = spawnAsh
                                    ? RelicRuinMod.ASH_RAIDER.create(frontier)
                                    : RelicRuinMod.FRONTIER_VANGUARD.create(frontier);
                            if (unit != null) {
                                unit.refreshPositionAndAngles(sx + 0.5, sy, sz + 0.5, 0, 0);
                                int tier = spawnAsh ? st.ashClan.getEvolutionTier() : st.humanFrontier.getEvolutionTier();
                                unit.configureTier(tier, st.getDominantCounterTag(), !spawnAsh);
                                frontier.spawnEntity(unit);
                            }
                        }
                    }
                }
            }
        });
    }

    public static void ensureSafeLandingPlatform(ServerWorld frontier, BlockPos center) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                frontier.setBlockState(center.add(dx, -1, dz), Blocks.STONE_BRICKS.getDefaultState(), 3);
                frontier.setBlockState(center.add(dx, 0, dz), Blocks.AIR.getDefaultState(), 3);
                frontier.setBlockState(center.add(dx, 1, dz), Blocks.AIR.getDefaultState(), 3);
            }
        }
    }
}
