package com.aetherash.core;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Medieval Arcane Whetstone: hold weapon in offhand and right-click with Whetstone
 * to restore 15% durability and apply 40 Honed Hits (+1.5 bonus sharpness damage).
 */
public class WhetstoneItem extends Item {
    public WhetstoneItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack whetstone = user.getStackInHand(hand);
        ItemStack weapon = user.getStackInHand(hand == Hand.MAIN_HAND ? Hand.OFF_HAND : Hand.MAIN_HAND);
        if (!WeaponInscriptionSystem.isInscribableWeapon(weapon)) {
            if (!world.isClient) {
                user.sendMessage(Text.literal("§7[魔导磨刀石] 请将需要打磨的近战武器放在副手再右键使用。"), true);
            }
            return TypedActionResult.pass(whetstone);
        }

        if (!world.isClient) {
            if (weapon.isDamageable() && weapon.getDamage() > 0) {
                int restore = Math.max(10, (int) (weapon.getMaxDamage() * 0.15f));
                weapon.setDamage(Math.max(0, weapon.getDamage() - restore));
            }
            weapon.getOrCreateNbt().putInt(WeaponInscriptionSystem.NBT_HONED_HITS, 40);
            if (!user.getAbilities().creativeMode) {
                whetstone.damage(1, user, p -> p.sendToolBreakStatus(hand));
            }
            world.playSound(null, user.getBlockPos(), SoundEvents.BLOCK_GRINDSTONE_USE, SoundCategory.PLAYERS, 0.9f, 1.2f);
            if (world instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.CRIT, user.getX(), user.getY() + 1.1, user.getZ(), 12, 0.35, 0.35, 0.35, 0.08);
            }
            user.sendMessage(Text.literal("§a[魔导磨刀石] §f武器已打磨锋利（恢复15%耐久，接下来40次攻击 +1.5 锋利伤害）！"), true);
            user.getItemCooldownManager().set(this, 30);
        }
        return TypedActionResult.success(whetstone, world.isClient);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal("§7副手持近战武器、右键打磨：恢复15%耐久并附加40次锋芒伤害"));
    }
}
