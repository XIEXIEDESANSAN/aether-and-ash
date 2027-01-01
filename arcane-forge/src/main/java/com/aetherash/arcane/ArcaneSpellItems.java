package com.aetherash.arcane;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import com.aetherash.core.AetherCoreMod;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class ArcaneSpellItems {

    public static class ArcaneWandItem extends Item {
        public ArcaneWandItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                if (!ArcaneManaState.get(sw).consumeMana(sp, 8.0f)) return TypedActionResult.fail(stack);
                Vec3d start = user.getEyePos();
                Vec3d dir = user.getRotationVector();
                for (int i = 1; i <= 14; i++) {
                    Vec3d p = start.add(dir.multiply(i));
                    sw.spawnParticles(ParticleTypes.GLOW, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.01);
                    List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class, new Box(p.x - 0.8, p.y - 0.8, p.z - 0.8, p.x + 0.8, p.y + 0.8, p.z + 0.8), LivingEntity::isAlive);
                    if (!hits.isEmpty()) {
                        hits.get(0).damage(sw.getDamageSources().indirectMagic(user, user), 5.0f);
                        break;
                    }
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_EVOKER_CAST_SPELL, SoundCategory.PLAYERS, 0.7f, 1.5f);
                user.getItemCooldownManager().set(this, 24);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("右键符文祭坛启动仪式；对空释放魔导飞弹(5魔法伤害)").formatted(Formatting.AQUA));
        }
    }

    public static class GravityStaffItem extends Item {
        public GravityStaffItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                if (!ArcaneManaState.get(sw).consumeMana(sp, 18.0f)) return TypedActionResult.fail(stack);
                HitResult hit = user.raycast(16.0, 0.0f, false);
                Vec3d center = hit.getPos();
                sw.spawnParticles(ParticleTypes.PORTAL, center.x, center.y + 0.8, center.z, 45, 1.5, 0.8, 1.5, 0.3);
                List<HostileEntity> mobs = sw.getEntitiesByClass(HostileEntity.class,
                        new Box(center.x - 7, center.y - 4, center.z - 7, center.x + 7, center.y + 4, center.z + 7), LivingEntity::isAlive);
                for (HostileEntity mob : mobs) {
                    Vec3d pull = center.subtract(mob.getPos()).normalize().multiply(1.15);
                    mob.addVelocity(pull.x, 0.25, pull.z);
                    mob.velocityModified = true;
                    mob.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 2));
                    mob.damage(sw.getDamageSources().indirectMagic(user, user), 4.0f);
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1.0f, 0.6f);
                user.getItemCooldownManager().set(this, 120);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("右键在瞄准点生成引力奇点：聚怪 + 强减速 + 4点魔法伤害 (6秒CD)").formatted(Formatting.LIGHT_PURPLE));
        }
    }

    public static class ChronosBlinkRelicItem extends Item {
        public ChronosBlinkRelicItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                if (AetherCoreMod.IS_IN_BOSS_DOMAIN.test(sw, sp.getBlockPos())) {
                    sp.sendMessage(Text.literal("§c[Boss领域] §f时空折跃在领主领域内受到压制！"), true);
                    return TypedActionResult.fail(stack);
                }
                if (!ArcaneManaState.get(sw).consumeMana(sp, 22.0f)) return TypedActionResult.fail(stack);
                HitResult hit = user.raycast(7.5, 0.0f, false);
                Vec3d dest = hit.getPos().subtract(user.getRotationVector().multiply(0.8));
                sw.spawnParticles(ParticleTypes.REVERSE_PORTAL, user.getX(), user.getY() + 1.0, user.getZ(), 20, 0.3, 0.6, 0.3, 0.08);
                user.requestTeleport(dest.x, dest.y, dest.z);
                user.fallDistance = 0.0f;
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20, 0));
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 45, 1));
                sw.spawnParticles(ParticleTypes.GLOW, dest.x, dest.y + 1.0, dest.z, 20, 0.3, 0.6, 0.3, 0.08);
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.9f, 1.5f);
                user.getItemCooldownManager().set(this, 90);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("右键向视线方向相位闪现 7 格，获得短暂高额免伤以闪避Boss技能 (4.5秒CD)").formatted(Formatting.AQUA));
        }
    }

    public static class AegisWardTotemItem extends Item {
        public AegisWardTotemItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                if (!ArcaneManaState.get(sw).consumeMana(sp, 30.0f)) return TypedActionResult.fail(stack);
                Vec3d c = user.getPos();
                for (int a = 0; a < 36; a++) {
                    double rad = a * Math.PI * 2.0 / 36.0;
                    sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x + Math.cos(rad) * 5.0, c.y + 1.0, c.z + Math.sin(rad) * 5.0, 2, 0.05, 0.4, 0.05, 0.01);
                }
                Box box = user.getBoundingBox().expand(6.0, 3.0, 6.0);
                for (PlayerEntity ally : sw.getEntitiesByClass(PlayerEntity.class, box, LivingEntity::isAlive)) {
                    ally.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 100, 0));
                    ally.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 100, 0));
                }
                for (HostileEntity mob : sw.getEntitiesByClass(HostileEntity.class, box, LivingEntity::isAlive)) {
                    Vec3d push = mob.getPos().subtract(c).normalize().multiply(1.35);
                    mob.addVelocity(push.x, 0.4, push.z);
                    mob.velocityModified = true;
                }
                for (ProjectileEntity proj : sw.getEntitiesByClass(ProjectileEntity.class, box, Entity::isAlive)) {
                    proj.discard();
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 1.0f, 1.3f);
                user.getItemCooldownManager().set(this, 480);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("多人神技：展开苍穹结界，赋予6格内队友抗性II+伤害吸收并击退敌怪、清除弹幕 (14秒CD)").formatted(Formatting.GOLD));
        }
    }

    public static class EmberLanceGrimoireItem extends Item {
        public EmberLanceGrimoireItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                if (!ArcaneManaState.get(sw).consumeMana(sp, 22.0f)) return TypedActionResult.fail(stack);
                Vec3d start = user.getEyePos();
                Vec3d dir = user.getRotationVector();
                for (int i = 1; i <= 18; i++) {
                    Vec3d p = start.add(dir.multiply(i));
                    sw.spawnParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 3, 0.1, 0.1, 0.1, 0.02);
                    List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class,
                            new Box(p.x - 0.9, p.y - 0.9, p.z - 0.9, p.x + 0.9, p.y + 0.9, p.z + 0.9), LivingEntity::isAlive);
                    for (HostileEntity mob : hits) {
                        mob.damage(sw.getDamageSources().indirectMagic(user, user), 8.5f);
                        mob.setOnFireFor(5);
                    }
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 1.0f, 0.9f);
                user.getItemCooldownManager().set(this, 80);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("发射18格穿透余烬长枪：10点穿甲魔法伤害 + 点燃5秒 (4秒CD)").formatted(Formatting.RED));
        }
    }
}
