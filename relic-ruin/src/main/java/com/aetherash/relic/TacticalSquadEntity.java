package com.aetherash.relic;

import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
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
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

public class TacticalSquadEntity extends HostileEntity {
    protected int evolutionTier = 1; // T1..T4
    protected String counterTag = "常规";
    protected int tacticalTick = 0;
    protected int scaffoldCooldown = 0;

    public TacticalSquadEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
    }

    public static DefaultAttributeContainer.Builder createSquadAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 36.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.31)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6.0)
                .add(EntityAttributes.GENERIC_ARMOR, 6.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 28.0);
    }

    public void configureTier(int tier, String counterTag, boolean isHumanFaction) {
        this.evolutionTier = Math.max(1, Math.min(4, tier));
        this.counterTag = counterTag == null ? "常规" : counterTag;

        double hp = 32.0 + (evolutionTier - 1) * 14.0;
        if (getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH) != null) {
            getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
            setHealth((float) hp);
        }
        if (getAttributeInstance(EntityAttributes.GENERIC_ARMOR) != null) {
            getAttributeInstance(EntityAttributes.GENERIC_ARMOR).setBaseValue(4.0 + evolutionTier * 2.5);
        }

        // Gear visuals
        equipStack(EquipmentSlot.MAINHAND, new ItemStack(evolutionTier >= 3 ? Items.IRON_AXE : Items.IRON_SWORD));
        if (evolutionTier >= 2) {
            equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            equipStack(EquipmentSlot.CHEST, new ItemStack(isHumanFaction ? Items.IRON_CHESTPLATE : Items.CHAINMAIL_CHESTPLATE));
        }
        if (evolutionTier >= 4) {
            equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        }

        String factionLabel = isHumanFaction ? "§b人类战团" : "§c灰烬战帮";
        String tagSuffix = (evolutionTier >= 4 && !"常规".equals(this.counterTag)) ? (" §6[" + this.counterTag + "]") : "";
        setCustomName(Text.literal(factionLabel + " §eT" + evolutionTier + tagSuffix));
        setCustomNameVisible(evolutionTier >= 3);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.15, true));
        this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.85));
        this.goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 12.0f));
        this.targetSelector.add(1, new RevengeGoal(this));
        this.targetSelector.add(2, new ActiveTargetGoal<>(this, TacticalSquadEntity.class, 10, true, false,
                other -> other.getClass() != this.getClass()));
        this.targetSelector.add(3, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient || !(getWorld() instanceof ServerWorld sw)) return;

        tacticalTick++;
        if (scaffoldCooldown > 0) scaffoldCooldown--;
        if (tacticalTick % 15 != 0) return; // Low-frequency tactical evaluation (0.75s) for 20 TPS!

        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) return;

        // T2: Squad Blackboard — share target with nearby allies & tactical retreat/heal below 25% HP
        if (evolutionTier >= 2) {
            List<TacticalSquadEntity> allies = sw.getEntitiesByClass(
                    TacticalSquadEntity.class, getBoundingBox().expand(16.0), e -> e != this && e.isAlive() && e.getClass() == this.getClass());
            for (TacticalSquadEntity ally : allies) {
                if (ally.getTarget() == null) ally.setTarget(target);
            }
            if (getHealth() < getMaxHealth() * 0.25f && !hasStatusEffect(StatusEffects.REGENERATION)) {
                addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 60, 0));
                Vec3d away = getPos().subtract(target.getPos()).normalize().multiply(0.45);
                addVelocity(away.x, 0.12, away.z);
            }
        }

        // T3: Sapper Bridging & Climbing with auto-decaying TempScaffoldBlock!
        if (evolutionTier >= 3 && scaffoldCooldown <= 0) {
            double dy = target.getY() - getY();
            double horiz = Math.hypot(target.getX() - getX(), target.getZ() - getZ());
            if (dy >= 2.2 && horiz <= 12.0) {
                // Pillar/step up with temporary ash scaffold
                BlockPos below = getBlockPos();
                if (sw.getBlockState(below).isAir() || sw.getBlockState(below).isReplaceable()) {
                    sw.setBlockState(below, RelicRuinMod.TEMP_SCAFFOLD.getDefaultState(), 3);
                    setPosition(getX(), getY() + 1.05, getZ());
                    sw.playSound(null, below, SoundEvents.BLOCK_SCAFFOLDING_PLACE, SoundCategory.HOSTILE, 0.8f, 1.0f);
                    scaffoldCooldown = ("登城".equals(counterTag) && evolutionTier >= 4) ? 25 : 45;
                }
            } else if (horiz >= 3.0 && horiz <= 14.0) {
                // Bridge air gap ahead
                Vec3d stepDir = new Vec3d(target.getX() - getX(), 0, target.getZ() - getZ()).normalize();
                BlockPos aheadBelow = BlockPos.ofFloored(getX() + stepDir.x * 1.4, getY() - 0.6, getZ() + stepDir.z * 1.4);
                if (sw.getBlockState(aheadBelow).isAir()) {
                    sw.setBlockState(aheadBelow, RelicRuinMod.TEMP_SCAFFOLD.getDefaultState(), 3);
                    sw.playSound(null, aheadBelow, SoundEvents.BLOCK_SCAFFOLDING_PLACE, SoundCategory.HOSTILE, 0.7f, 1.1f);
                    scaffoldCooldown = 35;
                }
            }
        }

        // T4: Adaptive Commander perks
        if (evolutionTier >= 4) {
            if ("破弓".equals(counterTag) && squaredDistanceTo(target) > 49.0) {
                addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 40, 1));
            } else if ("铁壁".equals(counterTag) && tacticalTick % 90 == 0) {
                addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 60, 0));
                sw.spawnParticles(ParticleTypes.ENCHANT, getX(), getY() + 1.2, getZ(), 8, 0.5, 0.5, 0.5, 0.05);
            }
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        // T4 「破弓」 reduces projectile damage by 45%
        if (evolutionTier >= 4 && "破弓".equals(counterTag) && source.isIndirect()) {
            amount *= 0.55f;
        }
        return super.damage(source, amount);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("SchemaVersion", 1);
        nbt.putInt("EvolutionTier", evolutionTier);
        nbt.putString("CounterTag", counterTag);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (nbt.contains("EvolutionTier", NbtElement.INT_TYPE)) evolutionTier = nbt.getInt("EvolutionTier");
        if (nbt.contains("CounterTag", NbtElement.STRING_TYPE)) counterTag = nbt.getString("CounterTag");
    }

    public static class FrontierVanguardEntity extends TacticalSquadEntity {
        public FrontierVanguardEntity(EntityType<? extends HostileEntity> type, World world) { super(type, world); }
    }

    public static class AshRaiderEntity extends TacticalSquadEntity {
        public AshRaiderEntity(EntityType<? extends HostileEntity> type, World world) { super(type, world); }
    }
}
