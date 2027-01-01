package com.aetherash.wilds;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class WildsExtraEntities {

    // 4. Rusted Automaton: heavy steam-powered guardian of caves & ancient vaults
    public static class RustedAutomatonEntity extends HostileEntity {
        public RustedAutomatonEntity(EntityType<? extends HostileEntity> type, World world) {
            super(type, world);
            this.experiencePoints = 14;
        }

        public static DefaultAttributeContainer.Builder createAttributes() {
            return HostileEntity.createHostileAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 44.0)
                    .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.23)
                    .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 8.5)
                    .add(EntityAttributes.GENERIC_ARMOR, 10.0)
                    .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.75)
                    .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 22.0);
        }

        @Override
        protected void initGoals() {
            this.goalSelector.add(0, new SwimGoal(this));
            this.goalSelector.add(2, new MeleeAttackGoal(this, 1.0, false));
            this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.65));
            this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 12.0F));
            this.targetSelector.add(1, new RevengeGoal(this));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
        }

        @Override
        public void tick() {
            super.tick();
            if (!this.getWorld().isClient && this.age % 12 == 0 && this.getWorld() instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.8, this.getZ(), 1, 0.15, 0.1, 0.15, 0.02);
            }
        }

        @Override
        protected void dropLoot(DamageSource source, boolean causedByPlayer) {
            super.dropLoot(source, causedByPlayer);
            if (!this.getWorld().isClient) {
                this.dropStack(new ItemStack(AetherCoreMod.TEMPERED_COPPER_INGOT, 1 + this.random.nextInt(2)));
                if (this.random.nextFloat() < 0.6f) this.dropStack(new ItemStack(AetherCoreMod.ASH_IRON_INGOT, 1));
                if (this.random.nextFloat() < 0.5f) this.dropStack(new ItemStack(AetherCoreMod.AETHER_DUST, 1 + this.random.nextInt(2)));
            }
        }
    }

    // 5. Void Wisp: agile night/bloodmoon arcane skirmisher shooting magic bolts
    public static class VoidWispEntity extends HostileEntity {
        private int boltCooldown = 70;

        public VoidWispEntity(EntityType<? extends HostileEntity> type, World world) {
            super(type, world);
            this.experiencePoints = 12;
        }

        public static DefaultAttributeContainer.Builder createAttributes() {
            return HostileEntity.createHostileAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 24.0)
                    .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.33)
                    .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
                    .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 26.0);
        }

        @Override
        protected void initGoals() {
            this.goalSelector.add(0, new SwimGoal(this));
            this.goalSelector.add(2, new MeleeAttackGoal(this, 1.1, false));
            this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.85));
            this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 14.0F));
            this.targetSelector.add(1, new RevengeGoal(this));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
        }

        @Override
        public void tick() {
            super.tick();
            if (!this.getWorld().isClient && this.getWorld() instanceof ServerWorld sw) {
                if (this.age % 6 == 0) {
                    sw.spawnParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.0, this.getZ(), 1, 0.2, 0.3, 0.2, 0.01);
                }
                if (this.getTarget() != null && this.isAlive() && --boltCooldown <= 0) {
                    LivingEntity t = this.getTarget();
                    double distSq = this.squaredDistanceTo(t);
                    if (distSq > 9.0 && distSq < 225.0 && this.canSee(t)) {
                        Vec3d start = this.getEyePos();
                        Vec3d step = t.getEyePos().subtract(start).multiply(0.1);
                        for (int i = 1; i <= 10; i++) {
                            Vec3d p = start.add(step.multiply(i));
                            sw.spawnParticles(ParticleTypes.DRAGON_BREATH, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.01);
                        }
                        t.damage(sw.getDamageSources().indirectMagic(this, this), 5.5f);
                        this.playSound(SoundEvents.ENTITY_SHULKER_SHOOT, 0.8f, 1.4f);
                        boltCooldown = 80;
                    } else {
                        boltCooldown = 25;
                    }
                }
            }
        }

        @Override
        protected void dropLoot(DamageSource source, boolean causedByPlayer) {
            super.dropLoot(source, causedByPlayer);
            if (!this.getWorld().isClient) {
                this.dropStack(new ItemStack(AetherCoreMod.AETHER_SHARD, 1 + this.random.nextInt(2)));
                if (this.random.nextFloat() < 0.45f) this.dropStack(new ItemStack(AetherCoreMod.VOIDGLASS_SHARD, 1));
            }
        }
    }
}
