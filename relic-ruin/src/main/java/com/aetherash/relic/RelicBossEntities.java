package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import com.aetherash.wilds.WildsEntities;
import com.aetherash.wilds.WildsExtraEntities;
import com.aetherash.wilds.WildsPerilMod;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public class RelicBossEntities {

    // ============================================================
    // BOSS 1: The Cinder Warden (余烬典狱长)
    // ============================================================
    public static class CinderWardenEntity extends BaseRelicBossEntity {
        private final ServerBossBar bossBar = new ServerBossBar(
                Text.literal("§c§l余烬典狱长 (The Cinder Warden)"),
                BossBar.Color.RED, BossBar.Style.NOTCHED_10);
        private boolean phaseTwo = false;
        private int waveCooldown = 90;
        private int summonCooldown = 220;
        private int antiPillarCooldown = 45;

        public CinderWardenEntity(EntityType<? extends HostileEntity> type, World world) {
            super(type, world);
            this.experiencePoints = 120;
            this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(RelicRuinMod.ASHEN_GREATSWORD));
            this.equipStack(EquipmentSlot.HEAD, new ItemStack(WildsPerilMod.CINDERSTEEL_HELMET));
            this.equipStack(EquipmentSlot.CHEST, new ItemStack(WildsPerilMod.CINDERSTEEL_CHESTPLATE));
            this.equipStack(EquipmentSlot.LEGS, new ItemStack(WildsPerilMod.CINDERSTEEL_LEGGINGS));
            this.equipStack(EquipmentSlot.FEET, new ItemStack(WildsPerilMod.CINDERSTEEL_BOOTS));
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                this.setEquipmentDropChance(slot, 0.0f);
            }
        }

        @Override protected String getBossDisplayName() { return "余烬典狱长"; }
        @Override protected ServerBossBar getBossBar() { return this.bossBar; }
        @Override protected boolean hasAttackingPillars() { return true; }
        @Override protected ParticleEffect getBoundaryParticle() { return ParticleTypes.FLAME; }

        public static DefaultAttributeContainer.Builder createAttributes() {
            return HostileEntity.createHostileAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 280.0)
                    .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
                    .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 12.0)
                    .add(EntityAttributes.GENERIC_ARMOR, 12.0)
                    .add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, 4.0)
                    .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.90)
                    .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 36.0);
        }

        public void scaleForPlayers(int playerCount) {
            if (playerCount > 1) {
                double hp = 280.0 + (playerCount - 1) * 80.0;
                var attr = this.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
                if (attr != null) {
                    attr.setBaseValue(hp);
                    this.setHealth((float) hp);
                }
            }
        }

        @Override
        protected void initGoals() {
            this.goalSelector.add(0, new SwimGoal(this));
            this.goalSelector.add(2, new MeleeAttackGoal(this, 1.1, false));
            this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 24.0F));
            this.targetSelector.add(1, new RevengeGoal(this));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
        }

        @Override public void onStartedTrackingBy(ServerPlayerEntity player) { super.onStartedTrackingBy(player); bossBar.addPlayer(player); }
        @Override public void onStoppedTrackingBy(ServerPlayerEntity player) { super.onStoppedTrackingBy(player); bossBar.removePlayer(player); }

        @Override
        public void tick() {
            super.tick();
            if (this.getWorld().isClient) return;
            ServerWorld sw = (ServerWorld) this.getWorld();
            if (tickBossSystems(sw)) return;
            bossBar.setPercent(this.getHealth() / this.getMaxHealth());

            if (!phaseTwo && this.getHealth() <= this.getMaxHealth() * 0.5f) {
                phaseTwo = true;
                this.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 6000, 0));
                this.playSound(SoundEvents.ENTITY_WITHER_SPAWN, 1.4f, 0.8f);
                sw.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.5, this.getZ(), 2, 1.0, 1.0, 1.0, 0.1);
                for (ServerPlayerEntity p : bossBar.getPlayers()) {
                    p.sendMessage(Text.literal("§4§l[余烬典狱长进入二阶段] §c余烬炉心过载！祭坛石柱与魔偶援军全开！"), false);
                }
            }

            LivingEntity target = this.getTarget();
            if (target != null && this.isAlive()) {
                // Dedicated Anti-Pillar Counter
                if (--antiPillarCooldown <= 0 && target.getY() - this.getY() > 2.2 && this.squaredDistanceTo(target) < 400.0) {
                    Vec3d horiz = new Vec3d(target.getX() - this.getX(), 0, target.getZ() - this.getZ()).normalize();
                    this.addVelocity(horiz.x * 0.7, 0.74, horiz.z * 0.7);
                    this.velocityModified = true;
                    target.damage(this.getDamageSources().magic(), 9.0f);
                    target.setOnFireFor(5);
                    target.addVelocity(horiz.x * 1.05, 0.42, horiz.z * 1.05);
                    target.velocityModified = true;
                    sw.spawnParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 0.8, target.getZ(), 28, 0.6, 0.5, 0.6, 0.1);
                    this.playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 1.2f, 0.65f);
                    antiPillarCooldown = 50;
                }

                // Telegraph Flame Wave
                if (waveCooldown == 20) {
                    sw.spawnParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.5, this.getZ(), 40, 3.5, 0.2, 3.5, 0.05);
                    this.playSound(SoundEvents.ENTITY_BLAZE_AMBIENT, 1.2f, 0.5f);
                }
                if (--waveCooldown <= 0) {
                    double radius = phaseTwo ? 6.5 : 5.0;
                    sw.spawnParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.8, this.getZ(), 35, radius * 0.5, 0.4, radius * 0.5, 0.1);
                    this.playSound(SoundEvents.ENTITY_GENERIC_EXPLODE, 1.2f, 0.7f);
                    List<PlayerEntity> nearby = sw.getEntitiesByClass(PlayerEntity.class, this.getBoundingBox().expand(radius, 4.0, radius), LivingEntity::isAlive);
                    for (PlayerEntity p : nearby) {
                        p.damage(this.getDamageSources().mobAttack(this), phaseTwo ? 11.0f : 8.5f);
                        p.setOnFireFor(5);
                        Vec3d push = p.getPos().subtract(this.getPos()).normalize().multiply(1.1).add(0, 0.45, 0);
                        p.addVelocity(push.x, push.y, push.z);
                        p.velocityModified = true;
                    }
                    waveCooldown = phaseTwo ? 75 : 105;
                }

                // Summon Ash Stalkers / Cinder Golem (capped at 3 nearby minions)
                if (--summonCooldown <= 0) {
                    int existing = sw.getEntitiesByClass(HostileEntity.class, this.getBoundingBox().expand(22.0),
                            e -> e != this && (e instanceof WildsEntities.AshStalkerEntity || e instanceof WildsEntities.CinderGolemEntity)).size();
                    if (existing < 3) {
                        HostileEntity add = (phaseTwo && this.random.nextFloat() < 0.35f)
                                ? WildsPerilMod.CINDER_GOLEM.create(sw)
                                : WildsPerilMod.ASH_STALKER.create(sw);
                        if (add != null) {
                            add.refreshPositionAndAngles(this.getX() + (random.nextDouble() - 0.5) * 5, this.getY(), this.getZ() + (random.nextDouble() - 0.5) * 5, 0, 0);
                            sw.spawnEntity(add);
                            sw.spawnParticles(ParticleTypes.LAVA, add.getX(), add.getY() + 1.0, add.getZ(), 14, 0.4, 0.5, 0.4, 0.04);
                        }
                    }
                    summonCooldown = phaseTwo ? 240 : 320;
                }
            }
        }

        @Override
        protected void dropLoot(DamageSource source, boolean causedByPlayer) {
            super.dropLoot(source, causedByPlayer);
            if (!this.getWorld().isClient) {
                this.dropStack(new ItemStack(RelicRuinMod.WARDEN_CORE, 2));
                this.dropStack(new ItemStack(RelicRuinMod.CINDER_WARDEN_TROPHY, 1));
                this.dropStack(new ItemStack(AetherCoreMod.CRIMSON_SHARD, 4));
                this.dropStack(new ItemStack(AetherCoreMod.CINDERSTEEL_INGOT, 4));
            }
        }
    }

    // ============================================================
    // BOSS 2: The Sovereign of Ash & Aether (灰烬苍穹主宰)
    // ============================================================
    public static class SovereignEntity extends BaseRelicBossEntity {
        private final ServerBossBar bossBar = new ServerBossBar(
                Text.literal("§d§l灰烬苍穹主宰 (Sovereign of Ash & Aether)"),
                BossBar.Color.PURPLE, BossBar.Style.NOTCHED_12);
        private boolean phaseTwo = false;
        private int skillCooldown = 80;
        private int antiPillarCooldown = 45;
        private int summonCooldown = 240;
        private Vec3d pendingStrikePos = null;
        private int strikeDelay = 0;

        public SovereignEntity(EntityType<? extends HostileEntity> type, World world) {
            super(type, world);
            this.experiencePoints = 300;
            this.equipStack(EquipmentSlot.MAINHAND, new ItemStack(AetherCoreMod.AMBER_SPELLBLADE));
            this.equipStack(EquipmentSlot.CHEST, new ItemStack(WildsPerilMod.CINDERSTEEL_CHESTPLATE));
            this.equipStack(EquipmentSlot.LEGS, new ItemStack(WildsPerilMod.CINDERSTEEL_LEGGINGS));
            this.equipStack(EquipmentSlot.FEET, new ItemStack(WildsPerilMod.CINDERSTEEL_BOOTS));
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                this.setEquipmentDropChance(slot, 0.0f);
            }
        }

        @Override protected String getBossDisplayName() { return "灰烬苍穹主宰"; }
        @Override protected ServerBossBar getBossBar() { return this.bossBar; }
        @Override protected boolean hasAttackingPillars() { return true; }
        @Override protected ParticleEffect getBoundaryParticle() { return ParticleTypes.SOUL_FIRE_FLAME; }

        public static DefaultAttributeContainer.Builder createAttributes() {
            return HostileEntity.createHostileAttributes()
                    .add(EntityAttributes.GENERIC_MAX_HEALTH, 520.0)
                    .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.32)
                    .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 15.0)
                    .add(EntityAttributes.GENERIC_ARMOR, 16.0)
                    .add(EntityAttributes.GENERIC_ARMOR_TOUGHNESS, 8.0)
                    .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.95)
                    .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 42.0);
        }

        public void scaleForPlayers(int playerCount) {
            if (playerCount > 1) {
                double hp = 520.0 + (playerCount - 1) * 140.0;
                var attr = this.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
                if (attr != null) {
                    attr.setBaseValue(hp);
                    this.setHealth((float) hp);
                }
            }
        }

        @Override
        protected void initGoals() {
            this.goalSelector.add(0, new SwimGoal(this));
            this.goalSelector.add(2, new MeleeAttackGoal(this, 1.15, false));
            this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 28.0F));
            this.targetSelector.add(1, new RevengeGoal(this));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
        }

        @Override public void onStartedTrackingBy(ServerPlayerEntity player) { super.onStartedTrackingBy(player); bossBar.addPlayer(player); }
        @Override public void onStoppedTrackingBy(ServerPlayerEntity player) { super.onStoppedTrackingBy(player); bossBar.removePlayer(player); }

        @Override
        public void tick() {
            super.tick();
            if (this.getWorld().isClient) return;
            ServerWorld sw = (ServerWorld) this.getWorld();
            if (tickBossSystems(sw)) return;
            bossBar.setPercent(this.getHealth() / this.getMaxHealth());

            if (!phaseTwo && this.getHealth() <= this.getMaxHealth() * 0.5f) {
                phaseTwo = true;
                this.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 6000, 1));
                this.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 120, 1));
                this.playSound(SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 1.5f, 0.8f);
                for (ServerPlayerEntity p : bossBar.getPlayers()) {
                    p.sendMessage(Text.literal("§5§l[灰烬苍穹主宰进入二阶段] §d虚空雷柱、虚空鬼火与苍穹结界全开！"), false);
                }
            }

            // Execute telegraphed Void Lightning Pillar
            if (strikeDelay > 0 && pendingStrikePos != null) {
                sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, pendingStrikePos.x, pendingStrikePos.y + 0.3, pendingStrikePos.z, 12, 1.6, 0.1, 1.6, 0.02);
                if (--strikeDelay == 0) {
                    LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(sw);
                    if (bolt != null) {
                        bolt.refreshPositionAfterTeleport(pendingStrikePos.x, pendingStrikePos.y, pendingStrikePos.z);
                        bolt.setCosmetic(true);
                        sw.spawnEntity(bolt);
                    }
                    Box hitBox = new Box(pendingStrikePos.x - 2.6, pendingStrikePos.y - 1.5, pendingStrikePos.z - 2.6,
                            pendingStrikePos.x + 2.6, pendingStrikePos.y + 3.5, pendingStrikePos.z + 2.6);
                    for (PlayerEntity p : sw.getEntitiesByClass(PlayerEntity.class, hitBox, LivingEntity::isAlive)) {
                        p.damage(sw.getDamageSources().magic(), 13.0f);
                    }
                    pendingStrikePos = null;
                }
            }

            LivingEntity target = this.getTarget();
            if (target != null && this.isAlive()) {
                // Dedicated Anti-Pillar Counter
                if (--antiPillarCooldown <= 0 && target.getY() - this.getY() > 2.2 && this.squaredDistanceTo(target) < 576.0) {
                    Vec3d pull = this.getPos().subtract(target.getPos()).normalize().multiply(1.15);
                    target.addVelocity(pull.x, 0.35, pull.z);
                    target.velocityModified = true;
                    target.damage(sw.getDamageSources().magic(), 8.5f);
                    sw.spawnParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1.0, target.getZ(), 32, 0.5, 0.5, 0.5, 0.2);
                    this.playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.15f, 0.7f);
                    antiPillarCooldown = 50;
                }

                // Summon Void Wisps (capped at 4 nearby)
                if (--summonCooldown <= 0) {
                    int existing = sw.getEntitiesByClass(WildsExtraEntities.VoidWispEntity.class, this.getBoundingBox().expand(24.0), LivingEntity::isAlive).size();
                    if (existing < 4) {
                        int spawnCount = phaseTwo ? 2 : 1;
                        for (int i = 0; i < spawnCount && existing + i < 4; i++) {
                            var wisp = WildsPerilMod.VOID_WISP.create(sw);
                            if (wisp != null) {
                                wisp.refreshPositionAndAngles(this.getX() + (random.nextDouble() - 0.5) * 6, this.getY() + 1.5, this.getZ() + (random.nextDouble() - 0.5) * 6, 0, 0);
                                sw.spawnEntity(wisp);
                                sw.spawnParticles(ParticleTypes.PORTAL, wisp.getX(), wisp.getY() + 0.5, wisp.getZ(), 16, 0.3, 0.3, 0.3, 0.1);
                            }
                        }
                    }
                    summonCooldown = phaseTwo ? 220 : 300;
                }

                if (--skillCooldown <= 0) {
                    int roll = this.random.nextInt(3);
                    if (roll == 0) {
                        Vec3d pull = this.getPos().subtract(target.getPos()).normalize().multiply(0.95);
                        target.addVelocity(pull.x, 0.35, pull.z);
                        target.velocityModified = true;
                        sw.spawnParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1.0, target.getZ(), 25, 0.5, 0.5, 0.5, 0.2);
                        this.playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.1f, 0.7f);
                    } else if (roll == 1) {
                        pendingStrikePos = target.getPos();
                        strikeDelay = 24;
                        this.playSound(SoundEvents.BLOCK_BEACON_AMBIENT, 1.2f, 1.4f);
                    } else {
                        Vec3d start = this.getEyePos();
                        Vec3d end = target.getEyePos();
                        Vec3d step = end.subtract(start).multiply(1.0 / 16.0);
                        for (int i = 1; i <= 16; i++) {
                            Vec3d p = start.add(step.multiply(i));
                            sw.spawnParticles(ParticleTypes.GLOW, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.01);
                        }
                        target.damage(sw.getDamageSources().magic(), phaseTwo ? 10.5f : 8.0f);
                        this.playSound(SoundEvents.ENTITY_EVOKER_CAST_SPELL, 1.1f, 1.2f);
                    }
                    skillCooldown = phaseTwo ? 55 : 85;
                }
            }
        }

        @Override
        protected void dropLoot(DamageSource source, boolean causedByPlayer) {
            super.dropLoot(source, causedByPlayer);
            if (!this.getWorld().isClient) {
                this.dropStack(new ItemStack(RelicRuinMod.SOVEREIGN_HEART, 2));
                this.dropStack(new ItemStack(RelicRuinMod.SOVEREIGN_TROPHY, 1));
                this.dropStack(new ItemStack(AetherCoreMod.AETHERIUM_INGOT, 6));
                this.dropStack(new ItemStack(AetherCoreMod.VOIDGLASS_SHARD, 4));
            }
        }
    }
}
