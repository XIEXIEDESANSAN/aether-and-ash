package com.aetherash.wilds;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public class WildsEntities {

    // 1. Ash Stalker: fast shadow assassin that blinks behind target and inflicts Bleeding
    public static class AshStalkerEntity extends HostileEntity {
        private int blinkCooldown = 100;

        public AshStalkerEntity(EntityType<? extends HostileEntity> type, World world) {
            super(type, world);
            this.experiencePoints = 12;
        }

        public static DefaultAttributeContainer.Builder createAttributes() {
            return HostileEntity.createHostileAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 34.0)
                    .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.34)
                    .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0)
                    .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 28.0);
        }

        @Override
        protected void initGoals() {
            this.goalSelector.add(0, new SwimGoal(this));
            this.goalSelector.add(2, new MeleeAttackGoal(this, 1.15, false));
            this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.8));
            this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 12.0F));
            this.targetSelector.add(1, new RevengeGoal(this));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
        }

        @Override
        public void tick() {
            super.tick();
            if (!this.getWorld().isClient && this.getTarget() != null && this.isAlive()) {
                if (--blinkCooldown <= 0) {
                    LivingEntity t = this.getTarget();
                    double dist = this.squaredDistanceTo(t);
                    if (dist > 16.0 && dist < 256.0) {
                        Vec3d back = t.getRotationVector().multiply(-2.2);
                        double tx = t.getX() + back.x;
                        double ty = t.getY();
                        double tz = t.getZ() + back.z;
                        if (this.getWorld() instanceof ServerWorld sw) {
                            sw.spawnParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.0, this.getZ(), 18, 0.3, 0.6, 0.3, 0.1);
                            this.requestTeleport(tx, ty, tz);
                            sw.spawnParticles(ParticleTypes.PORTAL, tx, ty + 1.0, tz, 18, 0.3, 0.6, 0.3, 0.1);
                            this.playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.3f);
                        }
                        blinkCooldown = 120;
                    } else {
                        blinkCooldown = 40;
                    }
                }
            }
        }

        @Override
        public boolean tryAttack(Entity target) {
            boolean hit = super.tryAttack(target);
            if (hit && target instanceof LivingEntity living) {
                living.addStatusEffect(new StatusEffectInstance(WildsPerilMod.BLEEDING, 100, 0));
                living.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 40, 0));
            }
            return hit;
        }

        @Override
        protected void dropLoot(DamageSource source, boolean causedByPlayer) {
            super.dropLoot(source, causedByPlayer);
            if (!this.getWorld().isClient) {
                this.dropStack(new ItemStack(WildsPerilMod.SHADOW_SINEW, 1 + this.random.nextInt(2)));
                if (this.random.nextFloat() < 0.25f) {
                    this.dropStack(new ItemStack(AetherCoreMod.VOIDGLASS_SHARD, 1));
                }
            }
        }
    }

    // 2. Cinder Golem: heavy armored brute with telegraphed ground-slam shockwave
    public static class CinderGolemEntity extends HostileEntity {
        private int slamCooldown = 110;

        public CinderGolemEntity(EntityType<? extends HostileEntity> type, World world) {
            super(type, world);
            this.experiencePoints = 20;
        }

        public static DefaultAttributeContainer.Builder createAttributes() {
            return HostileEntity.createHostileAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 64.0)
                    .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.24)
                    .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 10.0)
                    .add(EntityAttributes.GENERIC_ARMOR, 10.0)
                    .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.7)
                    .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 24.0);
        }

        @Override
        protected void initGoals() {
            this.goalSelector.add(0, new SwimGoal(this));
            this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, false));
            this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.7));
            this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 12.0F));
            this.targetSelector.add(1, new RevengeGoal(this));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
        }

        @Override
        public boolean isFireImmune() { return true; }

        @Override
        public void tick() {
            super.tick();
            if (!this.getWorld().isClient && this.getTarget() != null && this.isAlive()) {
                if (slamCooldown == 20 && this.squaredDistanceTo(this.getTarget()) < 36.0 && this.getWorld() instanceof ServerWorld sw) {
                    // Telegraph warning ring
                    sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.3, this.getZ(), 24, 2.2, 0.1, 2.2, 0.04);
                    this.playSound(SoundEvents.ENTITY_BLAZE_AMBIENT, 1.0f, 0.6f);
                }
                if (--slamCooldown <= 0) {
                    if (this.squaredDistanceTo(this.getTarget()) < 36.0 && this.getWorld() instanceof ServerWorld sw) {
                        sw.spawnParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.5, this.getZ(), 6, 1.8, 0.3, 1.8, 0.1);
                        sw.spawnParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.5, this.getZ(), 20, 2.5, 0.2, 2.5, 0.1);
                        this.playSound(SoundEvents.ENTITY_GENERIC_EXPLODE, 1.1f, 0.8f);
                        Box box = this.getBoundingBox().expand(4.2, 2.0, 4.2);
                        List<PlayerEntity> players = this.getWorld().getEntitiesByClass(PlayerEntity.class, box, LivingEntity::isAlive);
                        for (PlayerEntity p : players) {
                            p.damage(this.getDamageSources().mobAttack(this), 8.0f);
                            p.setOnFireFor(4);
                            Vec3d push = p.getPos().subtract(this.getPos()).normalize().multiply(0.9).add(0, 0.45, 0);
                            p.addVelocity(push.x, push.y, push.z);
                            p.velocityModified = true;
                        }
                    }
                    slamCooldown = 120;
                }
            }
        }

        @Override
        protected void dropLoot(DamageSource source, boolean causedByPlayer) {
            super.dropLoot(source, causedByPlayer);
            if (!this.getWorld().isClient) {
                this.dropStack(new ItemStack(WildsPerilMod.CINDER_CORE, 1));
            }
        }
    }

    // 3. Blight Weaver: ranged toxic caster inflicting Miasma + Poison
    public static class BlightWeaverEntity extends HostileEntity {
        private int castCooldown = 70;

        public BlightWeaverEntity(EntityType<? extends HostileEntity> type, World world) {
            super(type, world);
            this.experiencePoints = 14;
        }

        public static DefaultAttributeContainer.Builder createAttributes() {
            return HostileEntity.createHostileAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
                    .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27)
                    .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6.0)
                    .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 26.0);
        }

        @Override
        protected void initGoals() {
            this.goalSelector.add(0, new SwimGoal(this));
            this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, false));
            this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.8));
            this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 12.0F));
            this.targetSelector.add(1, new RevengeGoal(this));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
        }

        @Override
        public void tick() {
            super.tick();
            if (!this.getWorld().isClient && this.getTarget() != null && this.isAlive()) {
                if (--castCooldown <= 0) {
                    LivingEntity target = this.getTarget();
                    double dist = this.distanceTo(target);
                    if (dist <= 16.0 && this.canSee(target) && this.getWorld() instanceof ServerWorld sw) {
                        Vec3d start = this.getEyePos();
                        Vec3d end = target.getEyePos();
                        Vec3d step = end.subtract(start).multiply(1.0 / 12.0);
                        for (int i = 1; i <= 12; i++) {
                            Vec3d p = start.add(step.multiply(i));
                            sw.spawnParticles(ParticleTypes.SNEEZE, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.01);
                        }
                        target.damage(this.getDamageSources().magic(), 5.5f);
                        target.addStatusEffect(new StatusEffectInstance(WildsPerilMod.MIASMA, 120, 0));
                        target.addStatusEffect(new StatusEffectInstance(StatusEffects.POISON, 80, 0));
                        this.playSound(SoundEvents.ENTITY_EVOKER_CAST_SPELL, 0.9f, 0.8f);
                    }
                    castCooldown = 75;
                }
            }
        }

        @Override
        protected void dropLoot(DamageSource source, boolean causedByPlayer) {
            super.dropLoot(source, causedByPlayer);
            if (!this.getWorld().isClient) {
                this.dropStack(new ItemStack(WildsPerilMod.VENOMOUS_GLAND, 1 + this.random.nextInt(2)));
            }
        }
    }
}
