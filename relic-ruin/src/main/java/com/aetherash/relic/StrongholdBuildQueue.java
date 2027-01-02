package com.aetherash.relic;

import com.aetherash.core.AetherConfig;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Tick-sliced stronghold materialization queue (max 16 blocks per server tick).
 * Task 04 & 05 guarantees:
 * - Validates terrain (water/cliff) and protects existing containers/player buildings before enqueuing.
 * - Deduplicates concurrent requests per (dimension, factionIdx).
 * - Only sets FrontierSandboxState.builtStrongholdMask AFTER the final block finishes.
 * - Clears cleanly on SERVER_STOPPING so switching saves never leaks blocks across worlds.
 */
public class StrongholdBuildQueue {
    public static final int MAX_BLOCKS_PER_TICK = 16;

    public static class SiteCheckResult {
        public final boolean ok;
        public final String reason;

        public SiteCheckResult(boolean ok, String reason) {
            this.ok = ok;
            this.reason = reason;
        }
    }

    private static class PendingBlock {
        final BlockPos pos;
        final BlockState state;

        PendingBlock(BlockPos pos, BlockState state) {
            this.pos = pos;
            this.state = state;
        }
    }

    private static class BuildJob {
        final String jobKey;
        final ServerWorld world;
        final int factionIdx;
        final boolean markSandboxComplete;
        final List<PendingBlock> blocks;
        int cursor = 0;

        BuildJob(String jobKey, ServerWorld world, int factionIdx, boolean markSandboxComplete, List<PendingBlock> blocks) {
            this.jobKey = jobKey;
            this.world = world;
            this.factionIdx = factionIdx;
            this.markSandboxComplete = markSandboxComplete;
            this.blocks = blocks;
        }
    }

    private static final Deque<BuildJob> ACTIVE_JOBS = new ArrayDeque<>();
    private static final Set<String> IN_PROGRESS_KEYS = new HashSet<>();
    private static final Set<String> REJECTED_AUTO_KEYS = new HashSet<>();

    private static String makeKey(ServerWorld world, int factionIdx) {
        Identifier dimId = world.getRegistryKey().getValue();
        return dimId.toString() + "#" + factionIdx;
    }

    public static boolean isJobActive(ServerWorld world, int factionIdx) {
        return IN_PROGRESS_KEYS.contains(makeKey(world, factionIdx));
    }

    public static boolean isAutoSiteRejected(ServerWorld world, int factionIdx) {
        return REJECTED_AUTO_KEYS.contains(makeKey(world, factionIdx));
    }

    public static void markAutoSiteRejected(ServerWorld world, int factionIdx) {
        REJECTED_AUTO_KEYS.add(makeKey(world, factionIdx));
    }

    /**
     * Checks 9x9 stronghold footprint for cliffs, water/lava, containers, and player-built structures.
     */
    public static SiteCheckResult validateSite(ServerWorld world, BlockPos origin) {
        int totalCols = 0;
        int liquidCols = 0;
        int minY = Integer.MAX_VALUE;
        int maxY = Integer.MIN_VALUE;

        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                totalCols++;
                int x = origin.getX() + dx;
                int z = origin.getZ() + dz;
                int topY = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (topY < minY) minY = topY;
                if (topY > maxY) maxY = topY;

                BlockState topState = world.getBlockState(new BlockPos(x, Math.max(world.getBottomY(), topY - 1), z));
                BlockState atTop = world.getBlockState(new BlockPos(x, topY, z));
                if (!topState.getFluidState().isEmpty() || !atTop.getFluidState().isEmpty()) {
                    liquidCols++;
                }
            }
        }

        if (liquidCols * 4 > totalCols) {
            return new SiteCheckResult(false, "水面/流体占比过高(" + liquidCols + "/" + totalCols + ")，已跳过建造");
        }
        if (maxY - minY > 4) {
            return new SiteCheckResult(false, "地形高差过大(" + (maxY - minY) + "格，疑似悬崖/陡坡)，已跳过建造");
        }

        int manMadeCount = 0;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                for (int dy = -2; dy <= 6; dy++) {
                    BlockPos p = origin.add(dx, dy, dz);
                    if (world.getBlockEntity(p) != null) {
                        return new SiteCheckResult(false, "检测到容器或功能方块(" + p.getX() + "," + p.getY() + "," + p.getZ() + ")，已保护跳过");
                    }
                    BlockState st = world.getBlockState(p);
                    if (isProtectedPlayerBlock(st)) {
                        manMadeCount++;
                        if (manMadeCount >= 6) {
                            return new SiteCheckResult(false, "检测到已有建筑/玩家房屋，已取消建造以防覆盖");
                        }
                    }
                }
            }
        }
        return new SiteCheckResult(true, "OK");
    }

    private static boolean isProtectedPlayerBlock(BlockState st) {
        if (st.isAir()) return false;
        Block b = st.getBlock();
        return st.isIn(BlockTags.BEDS)
                || st.isIn(BlockTags.DOORS)
                || st.isIn(BlockTags.PLANKS)
                || st.isIn(BlockTags.FENCES)
                || st.isIn(BlockTags.WOOL)
                || b == Blocks.CRAFTING_TABLE
                || b == Blocks.GLASS
                || b == Blocks.GLASS_PANE
                || b == Blocks.TORCH
                || b == Blocks.WALL_TORCH;
    }

    public static SiteCheckResult queueStronghold(ServerWorld world, BlockPos origin, int factionIdx) {
        return queueStronghold(world, origin, factionIdx, false);
    }

    public static SiteCheckResult queueStronghold(ServerWorld world, BlockPos origin, int factionIdx, boolean markSandboxComplete) {
        if (!AetherConfig.get().enableStrongholdBuildQueue) {
            return new SiteCheckResult(false, "配置文件已关闭 enableStrongholdBuildQueue");
        }
        String key = makeKey(world, factionIdx);
        if (markSandboxComplete && IN_PROGRESS_KEYS.contains(key)) {
            return new SiteCheckResult(false, "该阵营哨堡已在建造队列中，避免重复入队");
        }

        SiteCheckResult check = validateSite(world, origin);
        if (!check.ok) {
            if (markSandboxComplete) {
                REJECTED_AUTO_KEYS.add(key);
            }
            return check;
        }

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

        List<PendingBlock> blocks = new ArrayList<>(512);
        // 1. 9x9 Foundation + Perimeter Palisade with 4 gateways
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                blocks.add(new PendingBlock(origin.add(dx, -1, dz), floor));
                blocks.add(new PendingBlock(origin.add(dx, 0, dz), Blocks.AIR.getDefaultState()));
                blocks.add(new PendingBlock(origin.add(dx, 1, dz), Blocks.AIR.getDefaultState()));
                blocks.add(new PendingBlock(origin.add(dx, 2, dz), Blocks.AIR.getDefaultState()));

                boolean edge = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                boolean corner = Math.abs(dx) == 4 && Math.abs(dz) == 4;
                boolean gate = (dx == 0 && Math.abs(dz) == 4) || (dz == 0 && Math.abs(dx) == 4);
                if (edge && !gate) {
                    blocks.add(new PendingBlock(origin.add(dx, 0, dz), corner ? trim : wall));
                    blocks.add(new PendingBlock(origin.add(dx, 1, dz), corner ? trim : wall));
                    if (corner || ((dx + dz) & 1) == 0) {
                        blocks.add(new PendingBlock(origin.add(dx, 2, dz), corner ? light : wall));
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
                        blocks.add(new PendingBlock(origin.add(dx, y, dz), pillar ? trim : wall));
                    } else if (y == 4) {
                        blocks.add(new PendingBlock(origin.add(dx, y, dz), floor));
                    }
                }
            }
        }
        blocks.add(new PendingBlock(origin.add(0, 5, 0), light));

        String uniqueKey = markSandboxComplete ? key : (key + "@" + origin.asLong());
        if (IN_PROGRESS_KEYS.contains(uniqueKey)) {
            return new SiteCheckResult(false, "同坐标建造任务已在进行中");
        }
        IN_PROGRESS_KEYS.add(uniqueKey);
        ACTIVE_JOBS.addLast(new BuildJob(uniqueKey, world, factionIdx, markSandboxComplete, blocks));
        return new SiteCheckResult(true, "已入队(" + blocks.size() + "格，每tick限" + MAX_BLOCKS_PER_TICK + "格)");
    }

    public static void tick() {
        int budget = MAX_BLOCKS_PER_TICK;
        while (budget > 0 && !ACTIVE_JOBS.isEmpty()) {
            BuildJob job = ACTIVE_JOBS.peekFirst();
            if (job == null) break;

            while (budget > 0 && job.cursor < job.blocks.size()) {
                PendingBlock pb = job.blocks.get(job.cursor++);
                if (job.world.isChunkLoaded(pb.pos)) {
                    // Defense-in-depth: never overwrite any container / block entity at placement time
                    if (job.world.getBlockEntity(pb.pos) == null) {
                        BlockState cur = job.world.getBlockState(pb.pos);
                        if (!cur.equals(pb.state)) {
                            job.world.setBlockState(pb.pos, pb.state, 3);
                        }
                    }
                }
                budget--;
            }

            if (job.cursor >= job.blocks.size()) {
                ACTIVE_JOBS.pollFirst();
                IN_PROGRESS_KEYS.remove(job.jobKey);
                if (job.markSandboxComplete) {
                    FrontierSandboxState st = FrontierSandboxState.get(job.world);
                    st.builtStrongholdMask |= (1 << job.factionIdx);
                    st.markDirty();
                    RelicRuinMod.LOGGER.info("[StrongholdBuildQueue] Completed stronghold for faction {} in {}",
                            job.factionIdx, job.world.getRegistryKey().getValue());
                }
            }
        }
    }

    public static void clearAll() {
        ACTIVE_JOBS.clear();
        IN_PROGRESS_KEYS.clear();
        REJECTED_AUTO_KEYS.clear();
    }

    public static int pendingCount() {
        int sum = 0;
        for (BuildJob j : ACTIVE_JOBS) {
            sum += Math.max(0, j.blocks.size() - j.cursor);
        }
        return sum;
    }
}
