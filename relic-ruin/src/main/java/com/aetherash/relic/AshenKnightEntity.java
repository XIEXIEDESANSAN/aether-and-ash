package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public class AshenKnightEntity extends HostileEntity {
    private final ServerBossBar bossBar = new ServerBossBar(Text.literal("§6荒野焦炎骑士"), BossBar.Color.YELLOW, BossBar.Style.NOTCHED_6);
    private int skillCooldown = 90;
    private boolean scaled = false;

    public AshenKnightEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 85;
        this.setPersistent();
        this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(RelicRuinMod.ASHEN_GREATSWORD));
        this.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0.0f);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 180.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 11.0)
                .add(EntityAttributes.GENERIC_ARMOR, 10.0)
                .add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, 3.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.65)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 30.0);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.15, false));
        this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.7));
        this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 16.0F));
        this.targetSelector.add(1, new RevengeGoal(this));
        this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        this.bossBar.addPlayer(player);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        this.bossBar.removePlayer(player);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.getWorld().isClient && this.getWorld() instanceof ServerWorld sw) {
            if (!scaled && this.age > 5) {
                scaled = true;
                int nearby = Math.max(1, sw.getEntitiesByClass(PlayerEntity.class, this.getBoundingBox().expand(40.0), PlayerEntity::isAlive).size());
                if (nearby > 1) {
                    double bonus = (nearby - 1) * 50.0;
                    var attr = this.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
                    if (attr != null) {
                        attr.setBaseValue(180.0 + bonus);
                        this.setHealth(this.getMaxHealth());
                    }
                }
            }
            this.bossBar.setPercent(this.getHealth() / this.getMaxHealth());
            if (this.age % 6 == 0) {
                sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.1, this.getZ(), 2, 0.35, 0.5, 0.35, 0.01);
            }
            if (this.getTarget() != null && this.isAlive() && --skillCooldown <= 0) {
                LivingEntity target = this.getTarget();
                double distSq = this.squaredDistanceTo(target);
                if (distSq > 16.0 && distSq < 225.0) {
                    // Flame dash charge
                    Vec3d dir = target.getPos().subtract(this.getPos()).normalize();
                    this.addVelocity(dir.x * 1.1, 0.3, dir.z * 1.1);
                    this.velocityModified = true;
                    sw.spawnParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 1.0, this.getZ(), 14, 0.4, 0.4, 0.4, 0.05);
                    this.playSound(SoundEvents.ITEM_FIRECHARGE_USE, 1.0f, 0.85f);
                } else {
                    // Fire-ring nova
                    sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.5, this.getZ(), 36, 2.8, 0.2, 2.8, 0.06);
                    List<PlayerEntity> hits = sw.getEntitiesByClass(PlayerEntity.class, this.getBoundingBox().expand(4.2, 1.5, 4.2), PlayerEntity::isAlive);
                    for (PlayerEntity p : hits) {
                        p.damage(sw.getDamageSources().mobAttack(this), 9.0f);
                        p.setOnFireFor(4);
                    }
                    this.playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 1.0f, 0.7f);
                }
                skillCooldown = this.getHealth() < this.getMaxHealth() * 0.5f ? 65 : 95;
            }
        }
    }

    @Override
    protected void dropLoot(DamageSource source, boolean causedByPlayer) {
        super.dropLoot(source, causedByPlayer);
        if (!this.getWorld().isClient) {
            this.dropStack(new ItemStack(RelicRuinMod.ASHEN_GREATSWORD, 1));
            this.dropStack(new ItemStack(AetherCoreMod.CINDERSTEEL_INGOT, 3 + this.random.nextInt(3)));
            this.dropStack(new ItemStack(AetherCoreMod.CRIMSON_SHARD, 2 + this.random.nextInt(3)));
        }
    }
}
