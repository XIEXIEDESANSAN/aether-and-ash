package com.aetherash.relic;

import com.aetherash.core.AetherConfig;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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

    // 4 Racial Stronghold Quadrant Centers inside Ashen Frontier
    public static final int[][] STRONGHOLD_COORDS = {
            {-240, -240}, // 0: Human Frontier (NW)
            { 240, -240}, // 1: Deepforge Dwarves (NE)
            {-240,  240}, // 2: Starwood Elves (SW)
            { 240,  240}  // 3: Ash Clan (SE)
    };

    public static void registerEvents() {
        // Clear pending build jobs & encounter caches on server stop so switching saves never leaks state across worlds (Task 04 & 07)
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            StrongholdBuildQueue.clearAll();
            FrontierEncounterManager.clearSessionCaches();
        });

        // Track player combat habits for T4 AI counter-adaptation + reputation penalty on kill
        // Isolated skirmish/studio mock entities (Task 06) never pollute formal state!
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity.getWorld().isClient || !(entity.getWorld() instanceof ServerWorld sw)) return;
            if (source.getAttacker() instanceof ServerPlayerEntity sp && entity instanceof TacticalSquadEntity squad) {
                if (squad.isSkirmishMock()) return;
                FrontierSandboxState st = FrontierSandboxState.get(sw);
                if (source.isIndirect()) st.rangedKills++;
                else if (sp.getY() - entity.getY() >= 2.2) st.highGroundKills++;
                else st.meleeKills++;

                int fIdx = squad.getFactionIndex();
                st.factions[fIdx].playerReputation = Math.max(-100, st.factions[fIdx].playerReputation - 4);
                for (int other = 0; other < 4; other++) {
                    if (other != fIdx && st.areHostile(fIdx, other)) {
                        st.factions[other].playerReputation = Math.min(100, st.factions[other].playerReputation + 2);
                    }
                }
                st.markDirty();
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            StrongholdBuildQueue.tick();

            ServerWorld frontier = server.getWorld(ASHEN_FRONTIER_KEY);
            if (frontier == null) return;

            // 1. Daily Dark Forest Macro Simulation
            if (server.getTicks() % 200 == 0) {
                FrontierSandboxState st = FrontierSandboxState.get(frontier);
                int intervalDays = Math.max(1, AetherConfig.get().frontierSimIntervalDays);
                long curDay = frontier.getTimeOfDay() / 24000L;
                if (curDay >= st.lastSimWorldDay + intervalDays) {
                    st.lastSimWorldDay = curDay;
                    if (AetherConfig.get().pauseFrontierWhenEmpty && frontier.getPlayers().isEmpty()) {
                        st.markDirty();
                    } else {
                        String news = st.runDailyDarkForestTick(frontier.getSeed());
                        if (!news.isEmpty()) {
                            for (ServerPlayerEntity p : frontier.getPlayers()) {
                                p.sendMessage(Text.literal("§8[灰烬边疆战报] " + news), false);
                            }
                        }
                    }
                }
            }

            // 2. Enforce Fixed +-640 Ash Mist Boundary + Safe Stronghold Materialization + Frontline Encounter Tick (Tasks 04, 05, 07-12)
            if (server.getTicks() % 20 == 0) {
                FrontierEncounterManager.tickOneSecond(frontier);
                FrontierSandboxState st = FrontierSandboxState.get(frontier);
                for (ServerPlayerEntity p : frontier.getPlayers()) {
                    double x = p.getX(), z = p.getZ();
                    if (Math.abs(x) > BORDER_RADIUS || Math.abs(z) > BORDER_RADIUS) {
                        double cx = Math.max(-BORDER_RADIUS + 6, Math.min(BORDER_RADIUS - 6, x));
                        double cz = Math.max(-BORDER_RADIUS + 6, Math.min(BORDER_RADIUS - 6, z));
                        p.requestTeleport(cx, p.getY(), cz);
                        frontier.spawnParticles(ParticleTypes.LARGE_SMOKE, cx, p.getY() + 1.0, cz, 18, 1.0, 1.0, 1.0, 0.03);
                        p.sendMessage(Text.literal("§8[灰烬迷雾] §7已抵达灰烬边疆边界 (±" + BORDER_RADIUS + ")，前方迷雾不可穿越。"), true);
                    }

                    if (AetherConfig.get().enableStrongholdBuildQueue) {
                        for (int f = 0; f < 4; f++) {
                            int bit = 1 << f;
                            if ((st.builtStrongholdMask & bit) != 0) continue;
                            if (StrongholdBuildQueue.isJobActive(frontier, f)) continue;
                            if (StrongholdBuildQueue.isAutoSiteRejected(frontier, f)) continue;

                            int sx = STRONGHOLD_COORDS[f][0];
                            int sz = STRONGHOLD_COORDS[f][1];
                            if (p.squaredDistanceTo(sx, p.getY(), sz) < 110.0 * 110.0) {
                                int sy = Math.max(64, frontier.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, sx, sz));
                                StrongholdBuildQueue.SiteCheckResult res = StrongholdBuildQueue.queueStronghold(
                                        frontier, new BlockPos(sx, sy, sz), f, true);
                                if (res.ok) {
                                    p.sendMessage(Text.literal("§6[据点实体化] §f前方正在分帧构筑 " + st.factions[f].colorCode
                                            + st.factions[f].displayName + " §f前线哨堡 (" + sx + ", " + sz + ")！§7" + res.reason), false);
                                } else {
                                    p.sendMessage(Text.literal("§e[据点选址保护] §f" + st.factions[f].colorCode
                                            + st.factions[f].displayName + " §7(" + sx + "," + sz + ") " + res.reason), false);
                                }
                            }
                        }
                    }
                }
            }

            // 3. Controlled micro squad spawning by quadrant when players are present
            if (server.getTicks() % 400 == 0 && !frontier.getPlayers().isEmpty()) {
                FrontierSandboxState st = FrontierSandboxState.get(frontier);
                for (ServerPlayerEntity p : frontier.getPlayers()) {
                    int nearbySquad = frontier.getEntitiesByClass(TacticalSquadEntity.class,
                            new Box(p.getBlockPos()).expand(48.0), e -> e.isAlive() && !e.isSkirmishMock()).size();
                    if (nearbySquad < 4 && p.getBlockPos().getSquaredDistance(0, p.getY(), 0) < 420 * 420) {
                        int sx = p.getBlockX() + (frontier.random.nextBoolean() ? 22 : -22);
                        int sz = p.getBlockZ() + (frontier.random.nextBoolean() ? 22 : -22);
                        int sy = frontier.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, sx, sz);
                        if (sy > frontier.getBottomY() + 5) {
                            int fIdx = quadrantFaction(sx, sz);
                            TacticalSquadEntity unit = createSquadForFaction(frontier, fIdx);
                            if (unit != null) {
                                unit.refreshPositionAndAngles(sx + 0.5, sy, sz + 0.5, 0, 0);
                                unit.configureFactionTier(st.factions[fIdx].getEvolutionTier(), st.getDominantCounterTag());
                                frontier.spawnEntity(unit);
                            }
                        }
                    }
                }
            }
        });
    }

    public static int quadrantFaction(int x, int z) {
        if (x < 0 && z < 0) return FrontierSandboxState.IDX_HUMAN;
        if (x >= 0 && z < 0) return FrontierSandboxState.IDX_DWARF;
        if (x < 0 && z >= 0) return FrontierSandboxState.IDX_ELF;
        return FrontierSandboxState.IDX_ASH;
    }

    public static TacticalSquadEntity createSquadForFaction(ServerWorld sw, int fIdx) {
        return switch (fIdx) {
            case FrontierSandboxState.IDX_HUMAN -> RelicRuinMod.FRONTIER_VANGUARD.create(sw);
            case FrontierSandboxState.IDX_DWARF -> RelicRuinMod.DEEPFORGE_VANGUARD.create(sw);
            case FrontierSandboxState.IDX_ELF -> RelicRuinMod.STARWOOD_RANGER.create(sw);
            default -> RelicRuinMod.ASH_RAIDER.create(sw);
        };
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
