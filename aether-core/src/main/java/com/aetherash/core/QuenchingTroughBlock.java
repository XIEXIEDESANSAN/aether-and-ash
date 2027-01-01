package com.aetherash.core;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

public class QuenchingTroughBlock extends Block {
    public static final IntProperty WATER_LEVEL = IntProperty.of("water_level", 0, 4);
    private static final VoxelShape SHAPE = createCuboidShape(1.0, 0.0, 1.0, 15.0, 11.0, 15.0);

    public QuenchingTroughBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState().with(WATER_LEVEL, 0));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(WATER_LEVEL);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        ItemStack held = player.getStackInHand(hand);
        int level = state.get(WATER_LEVEL);

        // Refill with water bucket
        if (held.isOf(Items.WATER_BUCKET)) {
            if (level < 4) {
                if (!world.isClient) {
                    world.setBlockState(pos, state.with(WATER_LEVEL, 4), 3);
                    if (!player.getAbilities().creativeMode) {
                        player.setStackInHand(hand, new ItemStack(Items.BUCKET));
                    }
                    world.playSound(null, pos, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1.0f, 1.0f);
                    player.sendMessage(Text.literal("§b[淬火水槽] §f已注满清水 (4/4)，手持【炽热铜坯】或【炽热灰铁坯】右键即可淬火！"), true);
                }
                return ActionResult.SUCCESS;
            }
            return ActionResult.PASS;
        }

        // Quench hot billets
        boolean isHotCopper = held.isOf(AetherCoreMod.HOT_COPPER_INGOT);
        boolean isHotIron = held.isOf(AetherCoreMod.HOT_ASH_IRON_INGOT);
        if (isHotCopper || isHotIron) {
            if (level <= 0) {
                if (!world.isClient) {
                    player.sendMessage(Text.literal("§c[淬火水槽] 水槽已干涸，请先用【水桶】注水！"), true);
                }
                return ActionResult.SUCCESS;
            }
            if (!world.isClient && world instanceof ServerWorld sw) {
                int batch = player.isSneaking() ? Math.min(held.getCount(), level) : 1;
                if (!player.getAbilities().creativeMode) {
                    held.decrement(batch);
                }
                ItemStack out = new ItemStack(isHotCopper ? AetherCoreMod.TEMPERED_COPPER_INGOT : AetherCoreMod.ASH_IRON_INGOT, batch);
                player.getInventory().offerOrDrop(out);
                world.setBlockState(pos, state.with(WATER_LEVEL, Math.max(0, level - batch)), 3);
                sw.playSound(null, pos, SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.BLOCKS, 0.9f, 1.15f);
                sw.spawnParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 10 + batch * 3, 0.25, 0.25, 0.25, 0.04);
                sw.spawnParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5, 8, 0.25, 0.1, 0.25, 0.05);
                player.sendMessage(Text.literal("§a[淬火完成] §f滋啦——成功锻出 §e" + batch + "x " + out.getName().getString() + "§f！剩余水量: " + Math.max(0, level - batch) + "/4"), true);
            }
            return ActionResult.SUCCESS;
        }

        if (!world.isClient) {
            player.sendMessage(Text.literal("§b[淬火水槽] §f水量: §e" + level + "/4 §7| 熔炉烧制铜锭/铁锭得炽热坯料，右键水槽即可淬火（潜行可批量）"), true);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void onEntityCollision(BlockState state, World world, BlockPos pos, Entity entity) {
        if (world.isClient || !(world instanceof ServerWorld sw)) return;
        int level = state.get(WATER_LEVEL);
        if (level <= 0 || !(entity instanceof ItemEntity itemEntity)) return;
        ItemStack stack = itemEntity.getStack();
        boolean isCu = stack.isOf(AetherCoreMod.HOT_COPPER_INGOT);
        boolean isFe = stack.isOf(AetherCoreMod.HOT_ASH_IRON_INGOT);
        if (!isCu && !isFe) return;

        int batch = Math.min(stack.getCount(), level);
        ItemStack result = new ItemStack(isCu ? AetherCoreMod.TEMPERED_COPPER_INGOT : AetherCoreMod.ASH_IRON_INGOT, batch);
        stack.decrement(batch);
        if (stack.isEmpty()) {
            itemEntity.discard();
        } else {
            itemEntity.setStack(stack);
        }
        ItemEntity outEntity = new ItemEntity(sw, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, result);
        outEntity.setVelocity(0, 0.22, 0);
        sw.spawnEntity(outEntity);
        sw.setBlockState(pos, state.with(WATER_LEVEL, Math.max(0, level - batch)), 3);
        sw.playSound(null, pos, SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.BLOCKS, 0.8f, 1.2f);
        sw.spawnParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 8 + batch * 2, 0.2, 0.2, 0.2, 0.04);
        sw.spawnParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.75, pos.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.04);
    }
}