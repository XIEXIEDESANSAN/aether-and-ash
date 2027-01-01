package com.aetherash.tech;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AetherMagnetPedestalBlock extends BlockWithEntity {
    public AetherMagnetPedestalBlock(Settings settings) { super(settings); }

    @Override
    public BlockRenderType getRenderType(BlockState state) { return BlockRenderType.MODEL; }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MagnetPedestalBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return checkType(type, AetherTechMod.MAGNET_BE, MagnetPedestalBlockEntity::tick);
    }

    public static class MagnetPedestalBlockEntity extends BlockEntity {
        private final Box pickupBox;

        public MagnetPedestalBlockEntity(BlockPos pos, BlockState state) {
            super(AetherTechMod.MAGNET_BE, pos, state);
            this.pickupBox = new Box(pos).expand(10.0, 5.0, 10.0);
        }

        private static boolean insertIntoInventory(Inventory inv, ItemStack stack) {
            for (int i = 0; i < inv.size(); i++) {
                ItemStack slot = inv.getStack(i);
                if (!slot.isEmpty() && ItemStack.canCombine(slot, stack) && slot.getCount() < slot.getMaxCount()) {
                    int add = Math.min(stack.getCount(), slot.getMaxCount() - slot.getCount());
                    slot.increment(add);
                    stack.decrement(add);
                    inv.markDirty();
                    if (stack.isEmpty()) return true;
                }
            }
            for (int i = 0; i < inv.size(); i++) {
                if (inv.getStack(i).isEmpty()) {
                    inv.setStack(i, stack.copy());
                    stack.setCount(0);
                    inv.markDirty();
                    return true;
                }
            }
            return stack.isEmpty();
        }

        public static void tick(World world, BlockPos pos, BlockState state, MagnetPedestalBlockEntity be) {
            if (world.isClient || !(world instanceof ServerWorld sw)) return;
            // Position-staggered 20-tick interval for zero TPS spikes
            if ((world.getTime() + pos.asLong()) % 20 != 0) return;

            Inventory targetInv = null;
            for (Direction d : Direction.values()) {
                BlockPos adj = pos.offset(d);
                if (world.isChunkLoaded(adj) && world.getBlockEntity(adj) instanceof Inventory inv) {
                    targetInv = inv;
                    break;
                }
            }
            if (targetInv == null) return;

            List<ItemEntity> drops = sw.getEntitiesByClass(ItemEntity.class, be.pickupBox, e -> e.isAlive() && !e.getStack().isEmpty());
            if (drops.isEmpty()) return;
            int processed = 0;
            for (ItemEntity itemEntity : drops) {
                if (processed >= 8) break;
                ItemStack stack = itemEntity.getStack();
                if (insertIntoInventory(targetInv, stack)) {
                    sw.spawnParticles(ParticleTypes.ENCHANT, itemEntity.getX(), itemEntity.getY() + 0.3, itemEntity.getZ(), 3, 0.1, 0.1, 0.1, 0.02);
                    itemEntity.discard();
                    processed++;
                }
            }
        }
    }
}
