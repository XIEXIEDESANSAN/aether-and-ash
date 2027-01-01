package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import com.aetherash.core.AetherToolMaterials;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.recipe.Ingredient;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class RelicItems {

    public enum AetheriumArmorMaterial implements ArmorMaterial {
        INSTANCE;
        private static final int[] BASE = new int[]{13, 15, 16, 11};
        private static final int[] PROT = new int[]{4, 7, 9, 4};

        @Override public int getDurability(ArmorItem.Type type) { return BASE[type.getEquipmentSlot().getEntitySlotId()] * 42; }
        @Override public int getProtection(ArmorItem.Type type) { return PROT[type.getEquipmentSlot().getEntitySlotId()]; }
        @Override public int getEnchantability() { return 20; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.ofItems(AetherCoreMod.AETHERIUM_INGOT); }
        @Override public String getName() { return "relic_ruin:aetherium"; }
        @Override public float getToughness() { return 3.2F; }
        @Override public float getKnockbackResistance() { return 0.15F; }
    }

    public static class AetherbladeItem extends SwordItem {
        public AetherbladeItem(Settings settings) {
            super(AetherToolMaterials.AETHERIUM, 6, -2.2F, settings);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                Vec3d start = user.getEyePos();
                Vec3d dir = user.getRotationVector();
                for (int i = 1; i <= 14; i++) {
                    Vec3d p = start.add(dir.multiply(i));
                    sw.spawnParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 1, 0.2, 0.2, 0.2, 0.01);
                    sw.spawnParticles(ParticleTypes.GLOW, p.x, p.y, p.z, 3, 0.4, 0.2, 0.4, 0.02);
                    List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class,
                            new Box(p.x - 1.5, p.y - 1.2, p.z - 1.5, p.x + 1.5, p.y + 1.2, p.z + 1.5), LivingEntity::isAlive);
                    for (HostileEntity mob : hits) {
                        mob.damage(sw.getDamageSources().indirectMagic(user, user), 12.0f);
                    }
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1.0f, 0.7f);
                user.getItemCooldownManager().set(this, 60);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("终局神兵：右键挥出14格裂空斩波，造成12点范围穿甲伤害 (3秒CD)").formatted(Formatting.LIGHT_PURPLE));
        }
    }

    public static class SovereignAegisItem extends Item {
        public SovereignAegisItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 160, 2));
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 160, 2));
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 120, 1));
                sw.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, user.getX(), user.getY() + 1.0, user.getZ(), 30, 0.8, 0.8, 0.8, 0.15);
                for (HostileEntity mob : sw.getEntitiesByClass(HostileEntity.class, user.getBoundingBox().expand(6.0), LivingEntity::isAlive)) {
                    Vec3d push = mob.getPos().subtract(user.getPos()).normalize().multiply(1.4);
                    mob.addVelocity(push.x, 0.45, push.z);
                    mob.velocityModified = true;
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.8f, 1.2f);
                user.getItemCooldownManager().set(this, 500);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("右键激发主宰庇佑：抗性III + 伤害吸收III + 再生II + 震退周围敌人 (25秒CD)").formatted(Formatting.GOLD));
        }
    }
}
