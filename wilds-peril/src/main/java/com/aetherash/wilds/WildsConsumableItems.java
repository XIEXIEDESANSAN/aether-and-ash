package com.aetherash.wilds;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class WildsConsumableItems {

    public static class BleedBandageItem extends Item {
        public BleedBandageItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient) {
                user.removeStatusEffect(WildsPerilMod.BLEEDING);
                user.heal(4.0f);
                world.playSound(null, user.getBlockPos(), SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, SoundCategory.PLAYERS, 0.9f, 1.2f);
                if (!user.getAbilities().creativeMode) stack.decrement(1);
                user.getItemCooldownManager().set(this, 40);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("立即清除【撕裂流血】并恢复 4 点生命值").formatted(Formatting.GREEN));
        }
    }

    public static class AetherFlaskItem extends Item {
        public AetherFlaskItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            int remaining = stack.getMaxDamage() - stack.getDamage();
            if (remaining <= 0) {
                if (!world.isClient) {
                    user.sendMessage(Text.literal("§c苍穹圣瓶已空！请用【苍穹魔尘】合成充能。"), true);
                }
                return TypedActionResult.fail(stack);
            }
            if (!world.isClient) {
                user.heal(8.0f);
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 60, 0));
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 1.0f, 1.1f);
                if (world instanceof ServerWorld sw) {
                    sw.spawnParticles(ParticleTypes.GLOW, user.getX(), user.getY() + 1.1, user.getZ(), 14, 0.4, 0.5, 0.4, 0.05);
                }
                if (!user.getAbilities().creativeMode) {
                    stack.setDamage(stack.getDamage() + 1);
                }
                user.getItemCooldownManager().set(this, 80);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            int rem = Math.max(0, stack.getMaxDamage() - stack.getDamage());
            tooltip.add(Text.literal("剩余充能: " + rem + " / " + stack.getMaxDamage()).formatted(Formatting.AQUA));
            tooltip.add(Text.literal("右键饮用恢复 8 HP 并获得短暂再生；空瓶可用苍穹魔尘充能").formatted(Formatting.GRAY));
        }
    }
}
