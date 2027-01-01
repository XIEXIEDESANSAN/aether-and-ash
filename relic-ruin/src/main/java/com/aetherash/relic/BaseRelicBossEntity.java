package com.aetherash.relic;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.GolemEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/**
 * Shared hardcore Boss base class (v6.3):
 * - Immune to boats/minecarts, powder snow freezing, fall/suffocation/cramming/drowning/cactus/dripstone/lava, fishing-rod pull, portals
 * - Ranged projectile resistance (anti-kiting), out-of-combat auto-regen
 * - Active Boss Domain boundary tether + block/pearl protection
 * - Interactive Attacking Arena Pillars: striking a pillar overloads it (15s off + 3.5s Boss Stagger +35% damage taken!)
 * - Anti-Iron-Golem / Wolf-Army cleave sweep (2.5x damage to non-player allied/tamed mobs)
 * - Anti-corpse-run wipe despawn when all survival challengers die
 */
public abstract class BaseRelicBossEntity extends HostileEntity {
    protected static final int SCHEMA_VERSION = 1;
    private static final int[][] PILLAR_OFFSETS = {{7, 7}, {-7, 7}, {7, -7}, {-7, -7}};

    protected BlockPos arenaCenter = null;
    protected int ticksSinceDamaged = 0;
    protected int noChallengerTicks = 0;
    protected int pillarAttackCooldown = 90;
    protected int staggeredTicks = 0;
    protected final int[] pillarDisabledTicks = new int[4];

    protected BaseRelicBossEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.setPersistent();
    }

    public void setArenaCenter(BlockPos pos) {
        this.arenaCenter = pos.toImmutable();
    }

    public BlockPos getArenaCenter() {
        return this.arenaCenter != null ? this.arenaCenter : this.getBlockPos();
    }

    protected int getArenaRadius() { return 22; }
    protected boolean hasAttackingPillars() { return false; }
    protected ParticleEffect getBoundaryParticle() { return ParticleTypes.FLAME; }

    protected abstract String getBossDisplayName();
    protected abstract ServerBossBar getBossBar();
    protected boolean isBossCombatActive() { return true; }

    // --- Hardcore Anti-Cheese Physics Overrides ---
    @Override public boolean isFireImmune() { return true; }
    @Override public boolean cannotDespawn() { return true; }
    @Override public boolean canFreeze() { return false; }
    @Override public boolean canUsePortals() { return false; }
    @Override public boolean startRiding(Entity entity, boolean force) { return false; }
    @Override public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource damageSource) { return false; }

    @Override
    public void takeKnockback(double strength, double x, double z) {
        super.takeKnockback(strength * 0.15, x, z);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.isOf(DamageTypes.FREEZE)
                || source.isOf(DamageTypes.FALL)
                || source.isOf(DamageTypes.IN_WALL)
                || source.isOf(DamageTypes.CRAMMING)
                || source.isOf(DamageTypes.DROWN)
                || source.isOf(DamageTypes.CACTUS)
                || source.isOf(DamageTypes.SWEET_BERRY_BUSH)
                || source.isOf(DamageTypes.STALAGMITE)
                || source.isOf(DamageTypes.FALLING_BLOCK)
                || source.isOf(DamageTypes.FLY_INTO_WALL)
                || source.isOf(DamageTypes.HOT_FLOOR)
                || source.isOf(DamageTypes.IN_FIRE)
                || source.isOf(DamageTypes.ON_FIRE)
                || source.isOf(DamageTypes.LAVA)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    /**
     * Called when a player strikes a block inside the active arena:
     * if it belongs to one of the 4 active Obelisk Pillars, disables that pillar for 15s and staggers the Boss!
     */
    public boolean tryStrikePillar(ServerWorld sw, BlockPos hitPos, PlayerEntity player) {
        if (!hasAttackingPillars() || arenaCenter == null || !this.isAlive()) return false;
        int dy = hitPos.getY() - arenaCenter.getY();
        if (dy < 0 || dy > 7) return false;
        for (int i = 0; i < 4; i++) {
            int px = arenaCenter.getX() + PILLAR_OFFSETS[i][0];
            int pz = arenaCenter.getZ() + PILLAR_OFFSETS[i][1];
            if (Math.abs(hitPos.getX() - px) <= 1 && Math.abs(hitPos.getZ() - pz) <= 1) {
                if (pillarDisabledTicks[i] > 0) {
                    player.sendMessage(Text.literal("§7[柱体已熄火] 该石柱正在冷却恢复中（剩余 " + (pillarDisabledTicks[i] / 20) + " 秒）"), true);
                    return true;
                }
                pillarDisabledTicks[i] = 300; // 15 seconds disabled
                this.staggeredTicks = 70; // 3.5 seconds vulnerable (+35% damage)
                this.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 70, 2));
                this.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 70, 0));
                sw.spawnParticles(ParticleTypes.EXPLOSION, px + 0.5, arenaCenter.getY() + 3.0, pz + 0.5, 6, 0.5, 1.5, 0.5, 0.05);
                this.playSound(SoundEvents.BLOCK_GLASS_BREAK, 1.3f, 0.65f);
                this.playSound(SoundEvents.ENTITY_IRON_GOLEM_DAMAGE, 1.2f, 0.7f);
                for (ServerPlayerEntity p : getBossBar().getPlayers()) {
                    p.sendMessage(Text.literal("§e§l[柱体过载破防] §f" + player.getName().getString() + " 震碎了一座祭坛石柱！" + getBossDisplayName() + " 陷入 3.5 秒失衡易伤 (+35%承伤)！"), false);
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (this.isInvulnerableTo(source)) return false;

        // Bonus vulnerability while staggered from Pillar Overload!
        if (this.staggeredTicks > 0) {
            amount *= 1.35f;
        }

        // Ranged resistance against bow/crossbow/trident kiting
        if (!this.getWorld().isClient && source.isIn(DamageTypeTags.IS_PROJECTILE)) {
            Entity attacker = source.getAttacker();
            double distSq = attacker != null ? this.squaredDistanceTo(attacker) : 256.0;
            if (distSq > 196.0) {
                amount *= 0.25f;
                this.playSound(SoundEvents.ITEM_SHIELD_BLOCK, 0.9f, 0.8f);
                if (this.getWorld() instanceof ServerWorld sw) {
                    sw.spawnParticles(ParticleTypes.CRIT, this.getX(), this.getY() + 1.5, this.getZ(), 6, 0.4, 0.4, 0.4, 0.05);
                }
            } else if (distSq > 49.0) {
                amount *= 0.45f;
                this.playSound(SoundEvents.ITEM_SHIELD_BLOCK, 0.7f, 1.0f);
            }
        }

        boolean applied = super.damage(source, amount);
        if (applied) {
            this.ticksSinceDamaged = 0;
        }
        return applied;
    }

    @Override
    public void onRemoved() {
        super.onRemoved();
        BossArenaManager.removeArena(this.getUuid());
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("SchemaVersion", SCHEMA_VERSION);
        if (arenaCenter != null) {
            nbt.putInt("ArenaX", arenaCenter.getX());
            nbt.putInt("ArenaY", arenaCenter.getY());
            nbt.putInt("ArenaZ", arenaCenter.getZ());
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("ArenaX")) {
            this.arenaCenter = new BlockPos(nbt.getInt("ArenaX"), nbt.getInt("ArenaY"), nbt.getInt("ArenaZ"));
        }
    }

    protected boolean tickBossSystems(ServerWorld sw) {
        if (this.arenaCenter == null) {
            this.arenaCenter = this.getBlockPos().toImmutable();
        }
        this.setFrozenTicks(0);
        if (this.hasVehicle()) {
            this.stopRiding();
        }
        if (this.staggeredTicks > 0) this.staggeredTicks--;
        for (int i = 0; i < 4; i++) {
            if (pillarDisabledTicks[i] > 0) pillarDisabledTicks[i]--;
        }

        // Every 8 ticks: melt powder snow/cobwebs, shatter boats/minecarts, snap fishing hooks
        if (this.age % 8 == 0) {
            Box body = this.getBoundingBox().expand(0.6, 0.4, 0.6);
            BlockPos minP = BlockPos.ofFloored(body.minX, body.minY, body.minZ);
            BlockPos maxP = BlockPos.ofFloored(body.maxX, body.maxY, body.maxZ);
            for (BlockPos bp : BlockPos.iterate(minP, maxP)) {
                BlockState bs = sw.getBlockState(bp);
                if (bs.isOf(Blocks.POWDER_SNOW) || bs.isOf(Blocks.COBWEB)) {
                    sw.setBlockState(bp, Blocks.AIR.getDefaultState(), 3);
                    sw.spawnParticles(ParticleTypes.CLOUD, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, 6, 0.25, 0.25, 0.25, 0.03);
                    this.playSound(SoundEvents.BLOCK_FIRE_EXTINGUISH, 0.7f, 1.1f);
                }
            }
            for (BoatEntity boat : sw.getEntitiesByClass(BoatEntity.class, this.getBoundingBox().expand(2.6), Entity::isAlive)) {
                sw.spawnParticles(ParticleTypes.LARGE_SMOKE, boat.getX(), boat.getY() + 0.4, boat.getZ(), 10, 0.3, 0.2, 0.3, 0.04);
                this.playSound(SoundEvents.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 0.8f, 1.2f);
                boat.discard();
            }
            for (AbstractMinecartEntity cart : sw.getEntitiesByClass(AbstractMinecartEntity.class, this.getBoundingBox().expand(2.6), Entity::isAlive)) {
                cart.discard();
            }
            for (FishingBobberEntity bobber : sw.getEntitiesByClass(FishingBobberEntity.class, this.getBoundingBox().expand(2.0), Entity::isAlive)) {
                if (bobber.getHookedEntity() == this) {
                    this.playSound(SoundEvents.ITEM_SHIELD_BREAK, 0.8f, 1.3f);
                    bobber.discard();
                }
            }
        }

        if (!isBossCombatActive()) {
            BossArenaManager.removeArena(this.getUuid());
            return false;
        }

        int radius = getArenaRadius();
        BossArenaManager.updateArena(this.getUuid(), sw, this.arenaCenter, radius);

        // Anti-Iron-Golem / Wolf-Army Sweep (every 60 ticks, 2.5x cleave damage to allied golems & tamed pets!)
        if (this.age % 60 == 0) {
            List<LivingEntity> swarms = sw.getEntitiesByClass(LivingEntity.class, this.getBoundingBox().expand(10.0),
                    e -> e.isAlive() && (e instanceof GolemEntity || (e instanceof TameableEntity t && t.isTamed())));
            if (!swarms.isEmpty()) {
                sw.spawnParticles(getBoundaryParticle(), this.getX(), this.getY() + 1.0, this.getZ(), 24, 3.0, 0.4, 3.0, 0.06);
                for (LivingEntity ally : swarms) {
                    ally.damage(sw.getDamageSources().mobAttack(this), 22.0f);
                }
            }
        }

        // Out-of-combat auto-regen: after 7s without taking damage, heal 2.5% max HP per second
        this.ticksSinceDamaged++;
        if (this.ticksSinceDamaged > 140 && this.age % 20 == 0 && this.getHealth() < this.getMaxHealth()) {
            this.heal(this.getMaxHealth() * 0.025f);
            sw.spawnParticles(ParticleTypes.GLOW, this.getX(), this.getY() + 1.5, this.getZ(), 6, 0.5, 0.6, 0.5, 0.02);
        }

        // Visual boundary ring + tether fleeing players back inside the arena
        if (this.age % 6 == 0) {
            double angle = (this.age * 0.35) % (Math.PI * 2.0);
            for (int k = 0; k < 4; k++) {
                double a = angle + k * (Math.PI / 2.0);
                double px = arenaCenter.getX() + 0.5 + Math.cos(a) * radius;
                double pz = arenaCenter.getZ() + 0.5 + Math.sin(a) * radius;
                sw.spawnParticles(getBoundaryParticle(), px, arenaCenter.getY() + 1.0, pz, 2, 0.1, 0.4, 0.1, 0.01);
            }

            List<PlayerEntity> zonePlayers = sw.getEntitiesByClass(PlayerEntity.class,
                    new Box(arenaCenter).expand(radius + 10.0, 22.0, radius + 10.0),
                    p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
            for (PlayerEntity p : zonePlayers) {
                double dx = p.getX() - (arenaCenter.getX() + 0.5);
                double dz = p.getZ() - (arenaCenter.getZ() + 0.5);
                double horizDist = Math.sqrt(dx * dx + dz * dz);
                if (horizDist > radius - 0.5 && horizDist < radius + 9.0) {
                    Vec3d inward = new Vec3d(-dx, 0, -dz).normalize().multiply(0.95);
                    p.addVelocity(inward.x, 0.22, inward.z);
                    p.velocityModified = true;
                    sw.spawnParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1.0, p.getZ(), 10, 0.3, 0.4, 0.3, 0.08);
                    p.sendMessage(Text.literal("§c[Boss结界] §7Boss 领域已封闭，击败 Boss 前无法逃离过远！"), true);
                }
            }
        }

        // Boss leash back to arena center if pulled outside radius
        if (this.age % 30 == 0) {
            double bdx = this.getX() - (arenaCenter.getX() + 0.5);
            double bdz = this.getZ() - (arenaCenter.getZ() + 0.5);
            if (bdx * bdx + bdz * bdz > (radius + 3.0) * (radius + 3.0)) {
                this.refreshPositionAndAngles(arenaCenter.getX() + 0.5, arenaCenter.getY() + 1.0, arenaCenter.getZ() + 0.5, this.getYaw(), this.getPitch());
                sw.spawnParticles(getBoundaryParticle(), this.getX(), this.getY() + 1.2, this.getZ(), 24, 0.7, 0.8, 0.7, 0.05);
            }
        }

        // Attacking arena pillars (only active non-disabled pillars fire!)
        if (hasAttackingPillars() && this.getTarget() != null && this.isAlive() && --pillarAttackCooldown <= 0) {
            LivingEntity target = this.getTarget();
            Vec3d bestPillar = null;
            double bestDistSq = Double.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                if (pillarDisabledTicks[i] > 0) continue;
                Vec3d pTop = new Vec3d(arenaCenter.getX() + PILLAR_OFFSETS[i][0] + 0.5, arenaCenter.getY() + 6.2, arenaCenter.getZ() + PILLAR_OFFSETS[i][1] + 0.5);
                double dSq = pTop.squaredDistanceTo(target.getPos());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    bestPillar = pTop;
                }
            }
            if (bestPillar != null && bestDistSq < 625.0) {
                Vec3d end = target.getEyePos();
                Vec3d step = end.subtract(bestPillar).multiply(1.0 / 16.0);
                for (int i = 0; i <= 16; i++) {
                    Vec3d pt = bestPillar.add(step.multiply(i));
                    sw.spawnParticles(getBoundaryParticle(), pt.x, pt.y, pt.z, 2, 0.08, 0.08, 0.08, 0.01);
                }
                target.damage(sw.getDamageSources().magic(), 5.0f);
                if (getBoundaryParticle() == ParticleTypes.FLAME) {
                    target.setOnFireFor(3);
                }
                this.playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 0.9f, 1.25f);
            }
            pillarAttackCooldown = 85;
        }

        // Anti-corpse-run wipe despawn
        if (this.age > 40 && this.age % 10 == 0) {
            List<PlayerEntity> alive = sw.getEntitiesByClass(PlayerEntity.class,
                    new Box(arenaCenter).expand(radius + 14.0, 26.0, radius + 14.0),
                    p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
            if (alive.isEmpty()) {
                noChallengerTicks += 10;
                if (noChallengerTicks >= 60) {
                    for (ServerPlayerEntity p : sw.getPlayers()) {
                        if (p.squaredDistanceTo(this) < 96.0 * 96.0) {
                            p.sendMessage(Text.literal("§c§l[挑战失败] §7所有挑战者已阵亡或撤离，" + getBossDisplayName() + " 消散于灰烬之中！"), false);
                        }
                    }
                    sw.spawnParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.4, this.getZ(), 42, 1.0, 1.2, 1.0, 0.05);
                    this.playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.15f, 0.6f);
                    getBossBar().clearPlayers();
                    BossArenaManager.removeArena(this.getUuid());
                    this.discard();
                    return true;
                }
            } else {
                noChallengerTicks = 0;
            }
        }
        return false;
    }
}
