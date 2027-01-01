package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import com.aetherash.wilds.WildsPerilMod;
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
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public class AshenKnightEntity extends HostileEntity {
    private static final int SCHEMA_VERSION = 1;
    private final ServerBossBar bossBar = new ServerBossBar(Text.literal("§6荒野焦炎骑士"), BossBar.Color.YELLOW, BossBar.Style.NOTCHED_6);
    private int skillCooldown = 80;
    private int antiPillarCooldown = 40;
    private int noChallengerTicks = 0;
    private boolean scaled = false;
    private boolean awakened = false;
    private BlockPos homePos = null;

    public AshenKnightEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 85;
        this.setPersistent();
        this.bossBar.setVisible(false);
        equipArmorAndWeapon();
    }

    private void equipArmorAndWeapon() {
        this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(RelicRuinMod.ASHEN_GREATSWORD));
        this.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        this.equipStack(EquipmentSlot.HEAD, new ItemStack(WildsPerilMod.CINDERSTEEL_HELMET));
        this.equipStack(EquipmentSlot.CHEST, new ItemStack(WildsPerilMod.CINDERSTEEL_CHESTPLATE));
        this.equipStack(EquipmentSlot.LEGS, new ItemStack(WildsPerilMod.CINDERSTEEL_LEGGINGS));
        this.equipStack(EquipmentSlot.FEET, new ItemStack(WildsPerilMod.CINDERSTEEL_BOOTS));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setEquipmentDropChance(slot, 0.0f);
        }
    }

    public void setHomePos(BlockPos pos) {
        this.homePos = pos.toImmutable();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 180.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 11.0)
                .add(EntityAttributes.GENERIC_ARMOR, 10.0)
                .add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, 3.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.72)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 30.0);
    }

    @Override
    public boolean isFireImmune() {
        return true;
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.15, false));
        this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.65));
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
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("SchemaVersion", SCHEMA_VERSION);
        nbt.putBoolean("Awakened", awakened);
        nbt.putBoolean("Scaled", scaled);
        if (homePos != null) {
            nbt.putInt("HomeX", homePos.getX());
            nbt.putInt("HomeY", homePos.getY());
            nbt.putInt("HomeZ", homePos.getZ());
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("Awakened")) this.awakened = nbt.getBoolean("Awakened");
        if (nbt.contains("Scaled")) this.scaled = nbt.getBoolean("Scaled");
        if (nbt.contains("HomeX")) {
            this.homePos = new BlockPos(nbt.getInt("HomeX"), nbt.getInt("HomeY"), nbt.getInt("HomeZ"));
        }
        this.bossBar.setVisible(this.awakened);
    }

    private void awaken(ServerWorld sw) {
        if (this.awakened) return;
        this.awakened = true;
        this.noChallengerTicks = 0;
        this.bossBar.setVisible(true);
        this.playSound(SoundEvents.ENTITY_WITHER_SPAWN, 1.1f, 1.15f);
        sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.2, this.getZ(), 40, 0.9, 1.0, 0.9, 0.08);
        sw.spawnParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 1.0, this.getZ(), 18, 0.7, 0.6, 0.7, 0.05);
        List<ServerPlayerEntity> nearby = sw.getEntitiesByClass(ServerPlayerEntity.class, this.getBoundingBox().expand(24.0), PlayerEntity::isAlive);
        for (ServerPlayerEntity p : nearby) {
            p.sendMessage(Text.literal("§6§l[荒野焦炎骑士苏醒] §e闯入古墓的旅人，接受余烬骑士的试炼吧！"), false);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!this.getWorld().isClient && !this.awakened && this.getWorld() instanceof ServerWorld sw) {
            awaken(sw);
        }
        return super.damage(source, amount);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.getWorld().isClient && this.getWorld() instanceof ServerWorld sw) {
            if (this.homePos == null) {
                this.homePos = this.getBlockPos().toImmutable();
            }

            // Twilight-Forest-style dormant state until a survival player enters the arena (< 11 blocks)
            if (!this.awakened) {
                this.setTarget(null);
                this.getNavigation().stop();
                this.setVelocity(0, this.getVelocity().y, 0);
                if (this.age % 12 == 0) {
                    sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.1, this.getZ(), 2, 0.3, 0.5, 0.3, 0.005);
                }
                if (this.age % 10 == 0) {
                    List<PlayerEntity> intruders = sw.getEntitiesByClass(PlayerEntity.class, this.getBoundingBox().expand(11.0, 5.0, 11.0),
                            p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
                    if (!intruders.isEmpty()) {
                        awaken(sw);
                        this.setTarget(intruders.get(0));
                    }
                }
                return;
            }

            // Anti-corpse-run wipe check: if all survival challengers die or flee (> 36 blocks) for 3 seconds, despawn cleanly
            if (this.age % 10 == 0) {
                List<PlayerEntity> aliveChallengers = sw.getEntitiesByClass(PlayerEntity.class, this.getBoundingBox().expand(36.0),
                        p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
                if (aliveChallengers.isEmpty()) {
                    noChallengerTicks += 10;
                    if (noChallengerTicks >= 60) {
                        for (ServerPlayerEntity p : sw.getPlayers()) {
                            if (p.squaredDistanceTo(this) < 80.0 * 80.0) {
                                p.sendMessage(Text.literal("§c§l[挑战失败] §7所有挑战者已阵亡或撤离，荒野焦炎骑士化作灰烬消散了。"), false);
                            }
                        }
                        sw.spawnParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.2, this.getZ(), 35, 0.8, 1.0, 0.8, 0.04);
                        this.playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.6f);
                        this.bossBar.clearPlayers();
                        this.discard();
                        return;
                    }
                } else {
                    noChallengerTicks = 0;
                }
            }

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

            // Arena leash: if pulled > 28 blocks from crypt, warp back and recover 15% HP
            if (this.age % 40 == 0 && this.homePos.getSquaredDistance(this.getBlockPos()) > 28.0 * 28.0) {
                this.refreshPositionAndAngles(homePos.getX() + 0.5, homePos.getY(), homePos.getZ() + 0.5, this.getYaw(), this.getPitch());
                this.heal(this.getMaxHealth() * 0.15f);
                sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.0, this.getZ(), 28, 0.7, 0.8, 0.7, 0.06);
                this.playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0f, 0.75f);
            }

            this.bossBar.setVisible(true);
            this.bossBar.setPercent(this.getHealth() / this.getMaxHealth());
            if (this.age % 6 == 0) {
                sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.1, this.getZ(), 2, 0.35, 0.5, 0.35, 0.01);
            }

            LivingEntity target = this.getTarget();
            if (target != null && this.isAlive()) {
                // Dedicated Anti-Pillar Counter: counters players towering 2.2+ blocks above the knight
                if (--antiPillarCooldown <= 0 && target.getY() - this.getY() > 2.2 && this.squaredDistanceTo(target) < 324.0) {
                    Vec3d toTarget = target.getPos().subtract(this.getPos());
                    Vec3d horiz = new Vec3d(toTarget.x, 0, toTarget.z).normalize();
                    this.addVelocity(horiz.x * 0.75, 0.72, horiz.z * 0.75);
                    this.velocityModified = true;
                    Vec3d start = this.getEyePos();
                    Vec3d end = target.getEyePos();
                    Vec3d step = end.subtract(start).multiply(1.0 / 12.0);
                    for (int i = 1; i <= 12; i++) {
                        Vec3d p = start.add(step.multiply(i));
                        sw.spawnParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 3, 0.12, 0.12, 0.12, 0.02);
                    }
                    target.damage(sw.getDamageSources().mobAttack(this), 7.5f);
                    target.setOnFireFor(4);
                    target.addVelocity(horiz.x * 0.85, 0.35, horiz.z * 0.85);
                    target.velocityModified = true;
                    this.playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 1.1f, 0.75f);
                    antiPillarCooldown = 55;
                }

                if (--skillCooldown <= 0) {
                    double distSq = this.squaredDistanceTo(target);
                    if (distSq > 16.0 && distSq < 225.0) {
                        Vec3d dir = target.getPos().subtract(this.getPos()).normalize();
                        this.addVelocity(dir.x * 1.1, 0.32, dir.z * 1.1);
                        this.velocityModified = true;
                        sw.spawnParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 1.0, this.getZ(), 14, 0.4, 0.4, 0.4, 0.05);
                        this.playSound(SoundEvents.ITEM_FIRECHARGE_USE, 1.0f, 0.85f);
                    } else {
                        sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.5, this.getZ(), 36, 2.8, 0.2, 2.8, 0.06);
                        List<PlayerEntity> hits = sw.getEntitiesByClass(PlayerEntity.class, this.getBoundingBox().expand(4.2, 2.2, 4.2), PlayerEntity::isAlive);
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
