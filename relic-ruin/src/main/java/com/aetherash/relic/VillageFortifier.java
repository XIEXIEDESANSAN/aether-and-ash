package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import com.aetherash.wilds.WildsPerilMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Medieval Frontier Village Overhaul (Zero-Mixin, works on both new & existing server worlds):
 * When players discover a vanilla village (Bell + Villagers), upgrades it ONCE (persisted via SchemaVersion=1)
 * with a medieval town square hub (Bounty Board + Quenching Trough + Frontier Brazier),
 * 2 fortified stone-and-timber perimeter guard towers, a Frontier Ranger defender, and a Town Artificer!
 */
public class VillageFortifier {

    public static class FortifiedVillageState extends PersistentState {
        private static final int SCHEMA_VERSION = 1;
        private static final String DATA_NAME = "relic_ruin_fortified_villages";
        private final Set<String> upgradedRegions = new HashSet<>();

        public static FortifiedVillageState get(ServerWorld world) {
            return world.getPersistentStateManager().getOrCreate(
                    FortifiedVillageState::fromNbt, FortifiedVillageState::new, DATA_NAME);
        }

        private static String regionKey(BlockPos pos) {
            // 128x128 block grid key so one village is only fortified once
            return (pos.getX() >> 7) + "," + (pos.getZ() >> 7);
        }

        public boolean isUpgraded(BlockPos pos) {
            return upgradedRegions.contains(regionKey(pos));
        }

        public void markUpgraded(BlockPos pos) {
            upgradedRegions.add(regionKey(pos));
            markDirty();
        }

        @Override
        public NbtCompound writeNbt(NbtCompound nbt) {
            nbt.putInt("SchemaVersion", SCHEMA_VERSION);
            NbtList list = new NbtList();
            for (String k : upgradedRegions) list.add(NbtString.of(k));
            nbt.put("Regions", list);
            return nbt;
        }

        public static FortifiedVillageState fromNbt(NbtCompound nbt) {
            FortifiedVillageState st = new FortifiedVillageState();
            if (nbt.contains("Regions", NbtElement.LIST_TYPE)) {
                NbtList list = nbt.getList("Regions", NbtElement.STRING_TYPE);
                for (int i = 0; i < list.size(); i++) st.upgradedRegions.add(list.getString(i));
            }
            return st;
        }
    }

    public static void registerEvents() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 200 != 0) return; // Check every 10 seconds (zero lag!)
            ServerWorld ow = server.getOverworld();
            if (ow == null) return;
            FortifiedVillageState state = FortifiedVillageState.get(ow);

            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (player.getWorld().getRegistryKey() != World.OVERWORLD) continue;
                BlockPos pPos = player.getBlockPos();
                if (state.isUpgraded(pPos)) continue;

                // Detect a real vanilla village via Villagers nearby
                List<VillagerEntity> villagers = ow.getEntitiesByClass(VillagerEntity.class, new Box(pPos).expand(36.0), VillagerEntity::isAlive);
                if (villagers.size() < 2) continue;

                // Find the village bell (or average villager square)
                BlockPos center = findNearbyBell(ow, pPos, 32);
                if (center == null) {
                    center = villagers.get(0).getBlockPos();
                }
                if (state.isUpgraded(center)) continue;

                fortifyVillage(ow, center);
                state.markUpgraded(center);
                state.markUpgraded(pPos);
                break; // At most 1 village per check tick
            }
        });
    }

    private static BlockPos findNearbyBell(ServerWorld world, BlockPos origin, int radius) {
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                int topY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, origin.getX() + dx, origin.getZ() + dz);
                for (int dy = -3; dy <= 3; dy++) {
                    BlockPos p = new BlockPos(origin.getX() + dx, topY + dy, origin.getZ() + dz);
                    if (world.getBlockState(p).isOf(Blocks.BELL)) return p;
                }
            }
        }
        return null;
    }

    private static void fortifyVillage(ServerWorld world, BlockPos center) {
        // 1. Upgrade Town Square beside the Bell (place Bounty Board, Quenching Trough & Frontier Brazier on open air spots)
        placeOnSafeGround(world, center.add(2, 0, 0), AetherCoreMod.BOUNTY_BOARD.getDefaultState());
        placeOnSafeGround(world, center.add(-2, 0, 0), AetherCoreMod.QUENCHING_TROUGH.getDefaultState());
        placeOnSafeGround(world, center.add(0, 0, 2), WildsPerilMod.FRONTIER_BRAZIER.getDefaultState());

        // 2. Build 2 Medieval Stone-and-Timber Guard Watchtowers on opposite village outskirts (28 blocks away)
        int[][] offsets = {{26, 12}, {-26, -12}};
        for (int[] off : offsets) {
            int tx = center.getX() + off[0];
            int tz = center.getZ() + off[1];
            int ty = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, tx, tz);
            if (ty >= 63 && ty <= 130) {
                BlockPos base = new BlockPos(tx, ty, tz);
                BlockState ground = world.getBlockState(base.down());
                if (ground.isSolidBlock(world, base.down()) && !ground.isOf(Blocks.WATER) && !ground.isOf(Blocks.LAVA)) {
                    buildPerimeterGuardTower(world, base);
                }
            }
        }

        // 3. Garrison the town with a Frontier Ranger + extra Iron Golem defender
        var ranger = RelicRuinMod.FRONTIER_RANGER.create(world);
        if (ranger != null) {
            int gy = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, center.getX() + 3, center.getZ() + 3);
            ranger.refreshPositionAndAngles(center.getX() + 3.5, gy, center.getZ() + 3.5, 0, 0);
            ranger.setHomePos(new BlockPos(center.getX() + 3, gy, center.getZ() + 3));
            world.spawnEntity(ranger);
        }
        IronGolemEntity golem = EntityType.IRON_GOLEM.create(world);
        if (golem != null) {
            int gy = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, center.getX() - 3, center.getZ() - 3);
            golem.refreshPositionAndAngles(center.getX() - 3.5, gy, center.getZ() - 3.5, 0, 0);
            golem.setPersistent();
            world.spawnEntity(golem);
        }
    }

    private static void placeOnSafeGround(ServerWorld world, BlockPos approx, BlockState toPlace) {
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, approx.getX(), approx.getZ());
        BlockPos pos = new BlockPos(approx.getX(), y, approx.getZ());
        if (world.getBlockState(pos).isAir() && world.getBlockState(pos.down()).isSolidBlock(world, pos.down())) {
            world.setBlockState(pos, toPlace, 3);
        }
    }

    private static void buildPerimeterGuardTower(ServerWorld world, BlockPos base) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                // Foundation down 4 blocks
                for (int dy = -1; dy >= -4; dy--) {
                    BlockPos below = base.add(dx, dy, dz);
                    if (dy == -1 || !world.getBlockState(below).isSolidBlock(world, below)) {
                        world.setBlockState(below, Blocks.COBBLESTONE.getDefaultState(), 3);
                    }
                }
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                for (int dy = 0; dy <= 5; dy++) {
                    BlockPos p = base.add(dx, dy, dz);
                    if (corner) {
                        world.setBlockState(p, Blocks.SPRUCE_LOG.getDefaultState(), 3);
                    } else if (dy == 4) {
                        world.setBlockState(p, Blocks.OAK_PLANKS.getDefaultState(), 3);
                    } else if (dy == 5 && edge) {
                        world.setBlockState(p, (Math.abs(dx) + Math.abs(dz)) % 2 == 0 ? Blocks.COBBLESTONE_WALL.getDefaultState() : Blocks.AIR.getDefaultState(), 3);
                    } else if (edge && dy <= 3) {
                        boolean door = (dx == 0 && dz == -2 && dy <= 1);
                        boolean win = (dy == 2 && (dx == 0 || dz == 0));
                        world.setBlockState(p, door ? Blocks.AIR.getDefaultState() : (win ? Blocks.OAK_FENCE.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState()), 3);
                    } else {
                        world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                    }
                }
            }
        }
        // Corner Aether Lanterns on battlements
        world.setBlockState(base.add(2, 6, 2), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 3);
        world.setBlockState(base.add(-2, 6, -2), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 3);
        world.setBlockState(base.add(0, 5, 0), AetherCoreMod.WAR_BANNER.getDefaultState(), 3);
    }
}
