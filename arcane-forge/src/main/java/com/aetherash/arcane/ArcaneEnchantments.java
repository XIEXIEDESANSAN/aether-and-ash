package com.aetherash.arcane;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentTarget;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;

public class ArcaneEnchantments {

    public static class SoulSiphonEnchantment extends Enchantment {
        public SoulSiphonEnchantment() {
            super(Rarity.RARE, EnchantmentTarget.WEAPON, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
        }
        @Override public int getMaxLevel() { return 3; }
    }

    public static class ArmorPiercerEnchantment extends Enchantment {
        public ArmorPiercerEnchantment() {
            super(Rarity.RARE, EnchantmentTarget.WEAPON, new EquipmentSlot[]{EquipmentSlot.MAINHAND});
        }
        @Override public int getMaxLevel() { return 3; }

        @Override
        public void onTargetDamaged(LivingEntity user, Entity target, int level) {
            if (!user.getWorld().isClient && target instanceof LivingEntity living && living.isAlive()) {
                living.damage(user.getDamageSources().indirectMagic(user, user), level * 1.5f);
            }
        }
    }

    public static class AetherGuardEnchantment extends Enchantment {
        public AetherGuardEnchantment() {
            super(Rarity.RARE, EnchantmentTarget.ARMOR, new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET});
        }
        @Override public int getMaxLevel() { return 4; }

        @Override
        public int getProtectionAmount(int level, DamageSource source) {
            if (source.isIn(DamageTypeTags.IS_EXPLOSION) || source.isIn(DamageTypeTags.WITCH_RESISTANT_TO)) {
                return level * 2;
            }
            return 0;
        }
    }
}
