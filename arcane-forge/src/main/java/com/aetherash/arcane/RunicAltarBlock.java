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

public class RunicAltarBlock extends BlockWithEntity {
    public RunicAltarBlock(Settings settings) { super(settings); }

    @Override public BlockRenderType getRenderType(BlockState state) { return BlockRenderType.MODEL; }

    @Nullable @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new RunicAltarBlockEntity(pos, state);
    }

    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return checkType(type, ArcaneForgeMod.ALTAR_BE, RunicAltarBlockEntity::tick);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        if (world.getBlockEntity(pos) instanceof RunicAltarBlockEntity be) {
            if (be.isCrafting()) {
                player.sendMessage(Text.literal("§d[符文祭坛] §7仪式正在引导中，请稍候..."), true);
                return ActionResult.CONSUME;
            }
            ItemStack handStack = player.getStackInHand(hand);
            if (handStack.isOf(ArcaneForgeMod.ARCANE_WAND)) {
                if (be.tryStartRitual(world)) {
                    player.sendMessage(Text.literal("§b[符文祭坛] §f仪式启动！能量正从四座魔力柱汇入..."), true);
                } else {
                    player.sendMessage(Text.literal("§c[符文祭坛] §7未匹配到仪式配方！请检查东南西北2格处的4座魔力柱与祭坛主材料。"), true);
                }
                return ActionResult.CONSUME;
            }
            if (be.getCenterItem().isEmpty() && !handStack.isEmpty()) {
                ItemStack placed = handStack.copyWithCount(1);
                be.setCenterItem(placed);
                if (!player.getAbilities().creativeMode) handStack.decrement(1);
                world.playSound(null, pos, SoundEvents.ENTITY_ITEM_FRAME_ADD_ITEM, SoundCategory.BLOCKS, 1.0f, 0.9f);
                player.sendMessage(Text.literal("§b[符文祭坛] §7已放置主材料: ").append(placed.getName()), true);
                return ActionResult.CONSUME;
            } else if (!be.getCenterItem().isEmpty()) {
                player.getInventory().offerOrDrop(be.getCenterItem().copy());
                be.setCenterItem(ItemStack.EMPTY);
                world.playSound(null, pos, SoundEvents.ENTITY_ITEM_FRAME_REMOVE_ITEM, SoundCategory.BLOCKS, 1.0f, 1.0f);
                return ActionResult.CONSUME;
            }
        }
        return ActionResult.PASS;
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (world.getBlockEntity(pos) instanceof RunicAltarBlockEntity be && !be.getCenterItem().isEmpty()) {
                ItemScatterer.spawn(world, pos.getX(), pos.getY(), pos.getZ(), be.getCenterItem());
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }
}
