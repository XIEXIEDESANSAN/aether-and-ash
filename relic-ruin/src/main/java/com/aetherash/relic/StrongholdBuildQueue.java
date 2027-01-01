package com.aetherash.relic;

import com.aetherash.core.AetherConfig;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Tick-sliced stronghold materialization queue (max 16 blocks per server tick)
 * so approaching any of the 4 racial quadrants in Ashen Frontier constructs
 * faction-styled watchtowers & palisades with zero TPS spikes.
 */
public class StrongholdBuildQueue {
    private static final int MAX_BLOCKS_PER_TICK = 16;

    private static class PendingBlock {
        final ServerWorld world;
        final BlockPos pos;
        final BlockState state;

        PendingBlock(ServerWorld world, BlockPos pos, BlockState state) {
            this.world = world;
            this.pos = pos;
            this.state = state;
        }
    }

    private static final Deque<PendingBlock> QUEUE = new ArrayDeque<>();

    public static void queueStronghold(ServerWorld world, BlockPos origin, int factionIdx) {
        if (!AetherConfig.get().enableStrongholdBuildQueue) return;

        BlockState wall;
        BlockState trim;
        BlockState light;
        BlockState floor;

        switch (factionIdx) {
            case FrontierSandboxState.IDX_DWARF -> {
                wall = Blocks.DEEPSLATE_BRICKS.getDefaultState();
                trim = Blocks.POLISHED_DEEPSLATE.getDefaultState();
                light = Blocks.LANTERN.getDefaultState();
                floor = Blocks.COBBLED_DEEPSLATE.getDefaultState();
            }
            case FrontierSandboxState.IDX_ELF -> {
                wall = Blocks.MOSSY_STONE_BRICKS.getDefaultState();
                trim = Blocks.DARK_OAK_LOG.getDefaultState();
                light = Blocks.SHROOMLIGHT.getDefaultState();
                floor = Blocks.DARK_OAK_PLANKS.getDefaultState();
            }
            case FrontierSandboxState.IDX_ASH -> {
                wall = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
                trim = Blocks.NETHER_BRICKS.getDefaultState();
                light = Blocks.SOUL_LANTERN.getDefaultState();
                floor = Blocks.BASALT.getDefaultState();
            }
            default -> { // IDX_HUMAN
                wall = Blocks.STONE_BRICKS.getDefaultState();
                trim = Blocks.OAK_LOG.getDefaultState();
                light = Blocks.LANTERN.getDefaultState();
                floor = Blocks.COBBLESTONE.getDefaultState();
            }
        }

        // 1. 9x9 Foundation + Perimeter Palisade with 4 gateways
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                enqueue(world, origin.add(dx, -1, dz), floor);
                enqueue(world, origin.add(dx, 0, dz), Blocks.AIR.getDefaultState());
                enqueue(world, origin.add(dx, 1, dz), Blocks.AIR.getDefaultState());
                enqueue(world, origin.add(dx, 2, dz), Blocks.AIR.getDefaultState());

                boolean edge = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                boolean corner = Math.abs(dx) == 4 && Math.abs(dz) == 4;
                boolean gate = (dx == 0 && Math.abs(dz) == 4) || (dz == 0 && Math.abs(dx) == 4);
                if (edge && !gate) {
                    enqueue(world, origin.add(dx, 0, dz), corner ? trim : wall);
                    enqueue(world, origin.add(dx, 1, dz), corner ? trim : wall);
                    if (corner || ((dx + dz) & 1) == 0) {
                        enqueue(world, origin.add(dx, 2, dz), corner ? light : wall);
                    }
                }
            }
        }

        // 2. Central 3x3 Watchtower Spire (height 6)
        for (int y = 0; y <= 5; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean shell = Math.abs(dx) == 1 || Math.abs(dz) == 1;
                    boolean door = y <= 1 && dx == 0 && dz == 1;
                    if (shell && !door) {
                        boolean pillar = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                        enqueue(world, origin.add(dx, y, dz), pillar ? trim : wall);
                    } else if (y == 4) {
                        enqueue(world, origin.add(dx, y, dz), floor);
                    }
                }
            }
        }
        // Beacon light atop watchtower
        enqueue(world, origin.add(0, 5, 0), light);
    }

    private static void enqueue(ServerWorld world, BlockPos pos, BlockState state) {
        if (QUEUE.size() < 4096) {
            QUEUE.addLast(new PendingBlock(world, pos, state));
        }
    }

    public static void tick() {
        int processed = 0;
        while (processed < MAX_BLOCKS_PER_TICK && !QUEUE.isEmpty()) {
            PendingBlock pb = QUEUE.pollFirst();
            if (pb == null) break;
            if (pb.world.isChunkLoaded(pb.pos)) {
                pb.world.setBlockState(pb.pos, pb.state, 3);
            }
            processed++;
        }
    }

    public static int pendingCount() {
        return QUEUE.size();
    }
}
