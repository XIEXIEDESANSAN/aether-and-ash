package com.aetherash.tech;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public class RepairPedestalBlock extends Block {
    public RepairPedestalBlock(Settings settings) { super(settings); }

    private int findFuelSlot(PlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack s = player.getInventory().getStack(i);
            if (s.isOf(AetherCoreMod.AETHER_DUST) || s.isOf(AetherCoreMod.ARCANE_AMBER)) {
                return i;
            }
        }
        return -1;
    }

    private boolean repairOne(PlayerEntity player, ItemStack target) {
        if (!target.isDamageable() || !target.isDamaged()) return false;
        int fuelSlot = findFuelSlot(player);
        if (fuelSlot == -1 && !player.getAbilities().creativeMode) return false;
        if (fuelSlot != -1 && !player.getAbilities().creativeMode) {
            player.getInventory().getStack(fuelSlot).decrement(1);
        }
        int healAmt = Math.max(12, target.getMaxDamage() / 4);
        target.setDamage(Math.max(0, target.getDamage() - healAmt));
        return true;
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        if (player.isSneaking()) {
            int count = 0;
            for (ItemStack armor : player.getArmorItems()) {
                if (repairOne(player, armor)) count++;
            }
            if (repairOne(player, player.getMainHandStack())) count++;
            if (count > 0) {
                if (world instanceof ServerWorld sw) {
                    sw.spawnParticles(ParticleTypes.GLOW, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 24, 0.45, 0.3, 0.45, 0.05);
                }
                world.playSound(null, pos, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.85f, 1.5f);
                player.sendMessage(Text.literal("§a[魔导修补台] §f已批量修复全身 §e" + count + " §f件受损装备 (各+25%耐久)！"), true);
                return ActionResult.CONSUME;
            }
            player.sendMessage(Text.literal("§b[魔导修补台] §7全身装备完好，或背包缺少【苍穹魔尘/魔导琥珀】。"), true);
            return ActionResult.SUCCESS;
        }

        ItemStack held = player.getStackInHand(hand);
        if (!held.isDamageable() || !held.isDamaged()) {
            player.sendMessage(Text.literal("§b[魔导修补台] §7右键修复手持装备25%耐久，§e潜行+右键§7可批量修复全身护甲与武器！"), true);
            return ActionResult.SUCCESS;
        }
        if (!repairOne(player, held)) {
            player.sendMessage(Text.literal("§c背包缺少【苍穹魔尘】或【魔导琥珀】用于修补！"), true);
            return ActionResult.FAIL;
        }
        if (world instanceof ServerWorld sw) {
            sw.spawnParticles(ParticleTypes.GLOW, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 16, 0.3, 0.2, 0.3, 0.04);
        }
        world.playSound(null, pos, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.8f, 1.4f);
        player.sendMessage(Text.literal("§a[魔导修补台] §f已修复手持装备 25% 耐久！"), true);
        return ActionResult.CONSUME;
    }
}
