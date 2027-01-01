package com.aetherash.tech;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class AetherItemConduitBlock extends BlockWithEntity {
    public static final DirectionProperty FACING = Properties.FACING;
    private static final VoxelShape SHAPE = createCuboidShape(4.0, 4.0, 4.0, 12.0, 12.0, 12.0);

    public AetherItemConduitBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(FACING, ctx.getPlayerLookDirection());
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
        return new ItemConduitBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world.isClient ? null : checkType(type, AetherTechMod.ITEM_CONDUIT_BE, ItemConduitBlockEntity::tick);
    }

    public static class ItemConduitBlockEntity extends BlockEntity {
        public ItemConduitBlockEntity(BlockPos pos, BlockState state) {
            super(AetherTechMod.ITEM_CONDUIT_BE, pos, state);
        }

        @Override
        protected void writeNbt(NbtCompound nbt) {
            super.writeNbt(nbt);
            nbt.putInt("SchemaVersion", 1);
        }

        public static void tick(World world, BlockPos pos, BlockState state, ItemConduitBlockEntity be) {
            if (((world.getTime() + pos.asLong()) & 19L) != 0) return;
            Direction dir = state.get(FACING);
            BlockPos srcPos = pos.offset(dir.getOpposite());
            BlockPos dstPos = pos.offset(dir);
            if (!world.isChunkLoaded(srcPos) || !world.isChunkLoaded(dstPos)) return;
            if (!(world.getBlockEntity(srcPos) instanceof Inventory src)) return;
            if (!(world.getBlockEntity(dstPos) instanceof Inventory dst)) return;

            for (int i = 0; i < src.size(); i++) {
                ItemStack stack = src.getStack(i);
                if (stack.isEmpty()) continue;
                int toMove = Math.min(4, stack.getCount());
                ItemStack moving = stack.copyWithCount(toMove);
                int moved = insertInto(dst, moving);
                if (moved > 0) {
                    stack.decrement(moved);
                    src.markDirty();
                    dst.markDirty();
                    break;
                }
            }
        }

        private static int insertInto(Inventory dst, ItemStack stack) {
            int startCount = stack.getCount();
            for (int i = 0; i < dst.size() && !stack.isEmpty(); i++) {
                ItemStack cur = dst.getStack(i);
                if (!cur.isEmpty() && ItemStack.canCombine(cur, stack) && cur.getCount() < cur.getMaxCount()) {
                    int add = Math.min(stack.getCount(), cur.getMaxCount() - cur.getCount());
                    cur.increment(add);
                    stack.decrement(add);
                }
            }
            for (int i = 0; i < dst.size() && !stack.isEmpty(); i++) {
                if (dst.getStack(i).isEmpty()) {
                    dst.setStack(i, stack.copy());
                    stack.setCount(0);
                    break;
                }
            }
            return startCount - stack.getCount();
        }
    }
}
