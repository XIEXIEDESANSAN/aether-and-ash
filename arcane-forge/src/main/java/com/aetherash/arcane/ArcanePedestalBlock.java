package com.aetherash.arcane;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class ArcanePedestalBlock extends BlockWithEntity {
    public ArcanePedestalBlock(Settings settings) { super(settings); }

    @Override public BlockRenderType getRenderType(BlockState state) { return BlockRenderType.MODEL; }

    @Nullable @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new ArcanePedestalBlockEntity(pos, state);
    }

    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return checkType(type, ArcaneForgeMod.PEDESTAL_BE, ArcanePedestalBlockEntity::tick);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        if (world.getBlockEntity(pos) instanceof ArcanePedestalBlockEntity be) {
            ItemStack handStack = player.getStackInHand(hand);
            if (be.getHeldItem().isEmpty() && !handStack.isEmpty()) {
                ItemStack placed = handStack.copyWithCount(1);
                be.setHeldItem(placed);
                if (!player.getAbilities().creativeMode) handStack.decrement(1);
                world.playSound(null, pos, SoundEvents.ENTITY_ITEM_FRAME_ADD_ITEM, SoundCategory.BLOCKS, 1.0f, 1.1f);
                player.sendMessage(Text.literal("§b[魔力柱] §7已放置: ").append(placed.getName()), true);
                return ActionResult.CONSUME;
            } else if (!be.getHeldItem().isEmpty()) {
                player.getInventory().offerOrDrop(be.getHeldItem().copy());
                be.setHeldItem(ItemStack.EMPTY);
                world.playSound(null, pos, SoundEvents.ENTITY_ITEM_FRAME_REMOVE_ITEM, SoundCategory.BLOCKS, 1.0f, 1.0f);
                return ActionResult.CONSUME;
            }
        }
        return ActionResult.PASS;
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (world.getBlockEntity(pos) instanceof ArcanePedestalBlockEntity be && !be.getHeldItem().isEmpty()) {
                ItemScatterer.spawn(world, pos.getX(), pos.getY(), pos.getZ(), be.getHeldItem());
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }
}
