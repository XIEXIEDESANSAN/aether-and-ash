package com.aetherash.tech;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.CropBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AetherHarvesterBlock extends BlockWithEntity {
    private static final VoxelShape SHAPE = createCuboidShape(1.0, 0.0, 1.0, 15.0, 14.0, 15.0);

    public AetherHarvesterBlock(Settings settings) {
        super(settings);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new HarvesterBlockEntity(pos, state);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient && world.getBlockEntity(pos) instanceof HarvesterBlockEntity be) {
            player.sendMessage(Text.literal("§b[自动农田收割塔] §f当前储能：§e" + be.getEnergy() + "/" + be.getMaxEnergy() + " AE §7（每次收割成熟作物消耗 40 AE，范围 7×7，产物自动送入相邻箱子）"), true);
        }
        return ActionResult.SUCCESS;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world.isClient ? null : checkType(type, AetherTechMod.HARVESTER_BE, HarvesterBlockEntity::tick);
    }

    public static class HarvesterBlockEntity extends BlockEntity implements IAetherEnergy {
        private int energy = 0;
        private static final int MAX_ENERGY = 4000;
        private static final int COST_PER_HARVEST = 40;

        public HarvesterBlockEntity(BlockPos pos, BlockState state) {
            super(AetherTechMod.HARVESTER_BE, pos, state);
        }

        @Override public int getEnergy() { return energy; }
        @Override public int getMaxEnergy() { return MAX_ENERGY; }
        @Override public boolean canReceive() { return energy < MAX_ENERGY; }
        @Override
        public int receiveEnergy(int maxReceive) {
            int acc = Math.min(maxReceive, MAX_ENERGY - energy);
            if (acc > 0) { energy += acc; markDirty(); }
            return acc;
        }

        @Override
        protected void writeNbt(NbtCompound nbt) {
            super.writeNbt(nbt);
            nbt.putInt("SchemaVersion", 1);
            nbt.putInt("Energy", energy);
        }

        @Override
        public void readNbt(NbtCompound nbt) {
            super.readNbt(nbt);
            energy = nbt.contains("Energy") ? nbt.getInt("Energy") : 0;
        }

        public static void tick(World world, BlockPos pos, BlockState state, HarvesterBlockEntity be) {
            if (!(world instanceof ServerWorld sw)) return;
            if ((world.getTime() + pos.asLong()) % 40 != 0) return;
            if (be.energy < COST_PER_HARVEST) return;

            BlockPos.Mutable mut = new BlockPos.Mutable();
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    mut.set(pos.getX() + dx, pos.getY(), pos.getZ() + dz);
                    if (!sw.isChunkLoaded(mut)) continue;
                    BlockState cs = sw.getBlockState(mut);
                    if (cs.getBlock() instanceof CropBlock crop && crop.isMature(cs)) {
                        List<ItemStack> drops = Block.getDroppedStacks(cs, sw, mut, null);
                        sw.setBlockState(mut, crop.withAge(0), 2);
                        be.energy -= COST_PER_HARVEST;
                        be.markDirty();
                        sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, mut.getX() + 0.5, mut.getY() + 0.5, mut.getZ() + 0.5, 4, 0.25, 0.2, 0.25, 0.01);
                        for (ItemStack drop : drops) {
                            if (drop.isEmpty()) continue;
                            depositOrDrop(sw, pos, drop.copy());
                        }
                        return; // Max 1 crop per 2s tick for balanced, low-CPU pacing
                    }
                }
            }
        }

        private static void depositOrDrop(ServerWorld sw, BlockPos pos, ItemStack stack) {
            for (Direction d : Direction.values()) {
                BlockPos np = pos.offset(d);
                if (sw.isChunkLoaded(np) && sw.getBlockEntity(np) instanceof Inventory inv) {
                    for (int i = 0; i < inv.size() && !stack.isEmpty(); i++) {
                        ItemStack cur = inv.getStack(i);
                        if (!cur.isEmpty() && ItemStack.canCombine(cur, stack) && cur.getCount() < cur.getMaxCount()) {
                            int add = Math.min(stack.getCount(), cur.getMaxCount() - cur.getCount());
                            cur.increment(add);
                            stack.decrement(add);
                            inv.markDirty();
                        }
                    }
                    for (int i = 0; i < inv.size() && !stack.isEmpty(); i++) {
                        if (inv.getStack(i).isEmpty()) {
                            inv.setStack(i, stack.copy());
                            stack.setCount(0);
                            inv.markDirty();
                        }
                    }
                    if (stack.isEmpty()) return;
                }
            }
            if (!stack.isEmpty()) {
                ItemScatterer.spawn(sw, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, stack);
            }
        }
    }
}
