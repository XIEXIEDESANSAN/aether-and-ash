package com.aetherash.tech;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class WaystoneSignpostBlock extends BlockWithEntity {
    private static final VoxelShape SHAPE = createCuboidShape(6.0, 0.0, 6.0, 10.0, 16.0, 10.0);

    public WaystoneSignpostBlock(Settings settings) {
        super(settings);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) { return BlockRenderType.MODEL; }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) { return SHAPE; }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new SignpostBlockEntity(pos, state);
    }

    private static String dirLabel(int dx, int dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx));
        if (angle < 0) angle += 360.0;
        if (angle < 22.5 || angle >= 337.5) return "正东";
        if (angle < 67.5) return "东南";
        if (angle < 112.5) return "正南";
        if (angle < 157.5) return "西南";
        if (angle < 202.5) return "正西";
        if (angle < 247.5) return "西北";
        if (angle < 292.5) return "正北";
        return "东北";
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient || !(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;
        BlockEntity be = sw.getBlockEntity(pos);
        if (!(be instanceof SignpostBlockEntity spbe)) return ActionResult.PASS;

        // Sneak + Right-Click: bind player's current spawn/respawn or nearest waystone/bounty board
        if (player.isSneaking()) {
            BlockPos found = findNearestLandmark(sw, pos, 48);
            if (found != null) {
                spbe.setTarget(found.getX(), found.getZ(), "附近传送石/村庄据点");
                sw.playSound(null, pos, SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 0.9f, 1.2f);
                player.sendMessage(Text.literal("§e[边境路标] §f已自动校准指向附近据点 (" + found.getX() + ", " + found.getZ() + ")！"), true);
            } else {
                BlockPos spawn = sw.getSpawnPos();
                spbe.setTarget(spawn.getX(), spawn.getZ(), "世界出生点");
                player.sendMessage(Text.literal("§e[边境路标] §f附近48格无传送石，已校准指向世界出生点 (" + spawn.getX() + ", " + spawn.getZ() + ")。"), true);
            }
            return ActionResult.SUCCESS;
        }

        if (!spbe.hasTarget) {
            BlockPos found = findNearestLandmark(sw, pos, 48);
            if (found != null) {
                spbe.setTarget(found.getX(), found.getZ(), "附近传送石/村庄据点");
            } else {
                BlockPos spawn = sw.getSpawnPos();
                spbe.setTarget(spawn.getX(), spawn.getZ(), "世界出生点");
            }
        }
        int dx = spbe.targetX - pos.getX();
        int dz = spbe.targetZ - pos.getZ();
        int dist = (int) Math.round(Math.hypot(dx, dz));
        String dir = dirLabel(dx, dz);
        player.sendMessage(Text.literal("§e[边境路标] §f" + dir + "方向 §b" + dist + " 格 §7→ §a" + spbe.label
                + " §8(" + spbe.targetX + ", " + spbe.targetZ + ")"), true);
        return ActionResult.SUCCESS;
    }

    private static BlockPos findNearestLandmark(ServerWorld sw, BlockPos origin, int radius) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx += 4) {
            for (int dz = -radius; dz <= radius; dz += 4) {
                int x = origin.getX() + dx;
                int z = origin.getZ() + dz;
                int topY = sw.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                for (int y = Math.max(sw.getBottomY(), topY - 8); y <= topY + 2; y++) {
                    BlockPos bp = new BlockPos(x, y, z);
                    Block b = sw.getBlockState(bp).getBlock();
                    if (b == AetherCoreMod.AETHER_WAYSTONE || b == AetherCoreMod.BOUNTY_BOARD) {
                        double d = bp.getSquaredDistance(origin);
                        if (d < bestDist) {
                            bestDist = d;
                            best = bp;
                        }
                    }
                }
            }
        }
        return best;
    }

    public static class SignpostBlockEntity extends BlockEntity {
        public boolean hasTarget = false;
        public int targetX = 0;
        public int targetZ = 0;
        public String label = "世界出生点";

        public SignpostBlockEntity(BlockPos pos, BlockState state) {
            super(AetherTechMod.SIGNPOST_BE, pos, state);
        }

        public void setTarget(int x, int z, String label) {
            this.hasTarget = true;
            this.targetX = x;
            this.targetZ = z;
            this.label = label;
            markDirty();
        }

        @Override
        protected void writeNbt(NbtCompound nbt) {
            super.writeNbt(nbt);
            nbt.putInt("SchemaVersion", 1);
            nbt.putBoolean("HasTarget", hasTarget);
            nbt.putInt("TargetX", targetX);
            nbt.putInt("TargetZ", targetZ);
            nbt.putString("Label", label);
        }

        @Override
        public void readNbt(NbtCompound nbt) {
            super.readNbt(nbt);
            if (nbt.contains("HasTarget", NbtElement.BYTE_TYPE)) hasTarget = nbt.getBoolean("HasTarget");
            if (nbt.contains("TargetX", NbtElement.INT_TYPE)) targetX = nbt.getInt("TargetX");
            if (nbt.contains("TargetZ", NbtElement.INT_TYPE)) targetZ = nbt.getInt("TargetZ");
            if (nbt.contains("Label", NbtElement.STRING_TYPE)) label = nbt.getString("Label");
        }
    }
}
