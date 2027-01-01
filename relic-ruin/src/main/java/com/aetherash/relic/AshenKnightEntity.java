package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import com.aetherash.wilds.WildsEntities;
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

public class AshenKnightEntity extends BaseRelicBossEntity {
    private final ServerBossBar bossBar = new ServerBossBar(Text.literal("§6荒野焦炎骑士"), BossBar.Color.YELLOW, BossBar.Style.NOTCHED_6);
    private int skillCooldown = 80;
    private int antiPillarCooldown = 40;
    private int summonCooldown = 220;
    private boolean scaled = false;
    private boolean awakened = false;

    public AshenKnightEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 85;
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
        this.setArenaCenter(pos);
    }

    @Override protected String getBossDisplayName() { return "荒野焦炎骑士"; }
    @Override protected ServerBossBar getBossBar() { return this.bossBar; }
    @Override protected boolean isBossCombatActive() { return this.awakened; }
    @Override protected int getArenaRadius() { return 18; }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 180.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 11.0)
                .add(EntityAttributes.GENERIC_ARMOR, 10.0)
                .add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, 3.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.85)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 30.0);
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
        nbt.putBoolean("Awakened", awakened);
        nbt.putBoolean("Scaled", scaled);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("Awakened")) this.awakened = nbt.getBoolean("Awakened");
        if (nbt.contains("Scaled")) this.scaled = nbt.getBoolean("Scaled");
        if (this.arenaCenter == null && nbt.contains("HomeX")) {
            this.arenaCenter = new BlockPos(nbt.getInt("HomeX"), nbt.getInt("HomeY"), nbt.getInt("HomeZ"));
        }
        this.bossBar.setVisible(this.awakened);
    }

    private void awaken(ServerWorld sw) {
        if (this.awakened) return;
        this.awakened = true;
        this.noChallengerTicks = 0;
        this.ticksSinceDamaged = 0;
        this.bossBar.setVisible(true);
        this.playSound(SoundEvents.ENTITY_WITHER_SPAWN, 1.1f, 1.15f);
        sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.2, this.getZ(), 40, 0.9, 1.0, 0.9, 0.08);
        sw.spawnParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 1.0, this.getZ(), 18, 0.7, 0.6, 0.7, 0.05);
        List<ServerPlayerEntity> nearby = sw.getEntitiesByClass(ServerPlayerEntity.class, this.getBoundingBox().expand(24.0), PlayerEntity::isAlive);
        for (ServerPlayerEntity p : nearby) {
            p.sendMessage(Text.literal("§6§l[荒野焦炎骑士苏醒] §e古墓结界已展开！接受余烬骑士的试炼吧！"), false);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!this.getWorld().isClient && !this.awakened && !this.isInvulnerableTo(source) && this.getWorld() instanceof ServerWorld sw) {
            awaken(sw);
        }
        return super.damage(source, amount);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.getWorld().isClient && this.getWorld() instanceof ServerWorld sw) {
            if (!this.awakened) {
                tickBossSystems(sw); // Keeps anti-boat/anti-snow active even while dormant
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

            if (tickBossSystems(sw)) return;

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

            this.bossBar.setVisible(true);
            this.bossBar.setPercent(this.getHealth() / this.getMaxHealth());
            if (this.age % 6 == 0) {
                sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.1, this.getZ(), 2, 0.35, 0.5, 0.35, 0.01);
            }

            LivingEntity target = this.getTarget();
            if (target != null && this.isAlive()) {
                // Dedicated Anti-Pillar Counter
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

                // Summon Ash Stalker reinforcements below 65% HP (capped at 2 nearby)
                if (this.getHealth() < this.getMaxHealth() * 0.65f && --summonCooldown <= 0) {
                    int existing = sw.getEntitiesByClass(WildsEntities.AshStalkerEntity.class, this.getBoundingBox().expand(20.0), LivingEntity::isAlive).size();
                    if (existing < 2) {
                        WildsEntities.AshStalkerEntity add = WildsPerilMod.ASH_STALKER.create(sw);
                        if (add != null) {
                            add.refreshPositionAndAngles(this.getX() + (random.nextDouble() - 0.5) * 4, this.getY(), this.getZ() + (random.nextDouble() - 0.5) * 4, 0, 0);
                            sw.spawnEntity(add);
                            sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, add.getX(), add.getY() + 1.0, add.getZ(), 14, 0.4, 0.5, 0.4, 0.04);
                        }
                    }
                    summonCooldown = 260;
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
            this.dropStack(new ItemStack(RelicRuinMod.ASHEN_KNIGHT_TROPHY, 1));
            this.dropStack(new ItemStack(AetherCoreMod.CINDERSTEEL_INGOT, 3 + this.random.nextInt(3)));
            this.dropStack(new ItemStack(AetherCoreMod.CRIMSON_SHARD, 2 + this.random.nextInt(3)));
        }
    }
}
