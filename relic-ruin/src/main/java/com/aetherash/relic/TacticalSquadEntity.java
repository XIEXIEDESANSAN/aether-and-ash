package com.aetherash.relic;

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
    protected int arcaneBurstCooldown = 0;

    public TacticalSquadEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
    }

    public int getFactionIndex() {
        return FrontierSandboxState.IDX_ASH;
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
        configureFactionTier(tier, counterTag);
    }

    public void configureFactionTier(int tier, String counterTag) {
        this.evolutionTier = Math.max(1, Math.min(4, tier));
        this.counterTag = counterTag == null ? "常规" : counterTag;

        int fIdx = getFactionIndex();
        double baseHp = switch (fIdx) {
            case FrontierSandboxState.IDX_DWARF -> 44.0; // Heavy siege dwarves
            case FrontierSandboxState.IDX_ELF -> 28.0;   // Agile arcane elves
            default -> 32.0;
        };
        double hp = baseHp + (evolutionTier - 1) * 14.0;
        if (getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH) != null) {
            getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
            setHealth((float) hp);
        }
        double baseArmor = fIdx == FrontierSandboxState.IDX_DWARF ? 9.0 : (fIdx == FrontierSandboxState.IDX_ELF ? 3.0 : 4.0);
        if (getAttributeInstance(EntityAttributes.GENERIC_ARMOR) != null) {
            getAttributeInstance(EntityAttributes.GENERIC_ARMOR).setBaseValue(baseArmor + evolutionTier * 2.5);
        }
        if (getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED) != null) {
            double spd = fIdx == FrontierSandboxState.IDX_ELF ? 0.35 : (fIdx == FrontierSandboxState.IDX_DWARF ? 0.27 : 0.31);
            getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(spd);
        }

        // Racial Gear Visuals
        switch (fIdx) {
            case FrontierSandboxState.IDX_DWARF -> {
                equipStack(EquipmentSlot.MAINHAND, new ItemStack(evolutionTier >= 3 ? Items.DIAMOND_AXE : Items.IRON_PICKAXE));
                equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                equipStack(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                if (evolutionTier >= 3) equipStack(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            }
            case FrontierSandboxState.IDX_ELF -> {
                equipStack(EquipmentSlot.MAINHAND, new ItemStack(evolutionTier >= 3 ? Items.GOLDEN_SWORD : Items.IRON_SWORD));
                if (evolutionTier >= 2) equipStack(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
                if (evolutionTier >= 4) equipStack(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
            }
            case FrontierSandboxState.IDX_HUMAN -> {
                equipStack(EquipmentSlot.MAINHAND, new ItemStack(evolutionTier >= 3 ? Items.IRON_AXE : Items.IRON_SWORD));
                if (evolutionTier >= 2) {
                    equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                    equipStack(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                }
                if (evolutionTier >= 4) equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            }
            default -> { // Ash Clan
                equipStack(EquipmentSlot.MAINHAND, new ItemStack(evolutionTier >= 3 ? Items.IRON_AXE : Items.IRON_SWORD));
                if (evolutionTier >= 2) {
                    equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                    equipStack(EquipmentSlot.CHEST, new ItemStack(Items.CHAINMAIL_CHESTPLATE));
                }
                if (evolutionTier >= 4) equipStack(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            }
        }

        String factionLabel = switch (fIdx) {
            case FrontierSandboxState.IDX_HUMAN -> "§b人类战团";
            case FrontierSandboxState.IDX_DWARF -> "§6深炉重工";
            case FrontierSandboxState.IDX_ELF -> "§a星林游侠";
            default -> "§c灰烬战帮";
        };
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
        // Diplomatic faction-vs-faction targeting! Allies do not fight each other.
        this.targetSelector.add(2, new ActiveTargetGoal<>(this, TacticalSquadEntity.class, 10, true, false,
                other -> {
                    if (!(other instanceof TacticalSquadEntity squad)) return false;
                    if (squad.getFactionIndex() == this.getFactionIndex()) return false;
                    if (this.getWorld() instanceof ServerWorld sw) {
                        return FrontierSandboxState.get(sw).areHostile(this.getFactionIndex(), squad.getFactionIndex());
                    }
                    return true;
                }));
        // Respect player reputation: if player has >= 30 rep with this faction, don't aggro unprovoked!
        this.targetSelector.add(3, new ActiveTargetGoal<>(this, PlayerEntity.class, 10, true, false,
                player -> {
                    if (this.getWorld() instanceof ServerWorld sw) {
                        FrontierSandboxState st = FrontierSandboxState.get(sw);
                        return st.factions[this.getFactionIndex()].playerReputation < 30;
                    }
                    return true;
                }));
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient || !(getWorld() instanceof ServerWorld sw)) return;

        tacticalTick++;
        if (scaffoldCooldown > 0) scaffoldCooldown--;
        if (arcaneBurstCooldown > 0) arcaneBurstCooldown--;
        if (tacticalTick % 15 != 0) return;

        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) return;

        int fIdx = getFactionIndex();

        // T2: Squad Blackboard — share target with nearby same-faction allies & tactical retreat/heal below 25% HP
        if (evolutionTier >= 2) {
            List<TacticalSquadEntity> allies = sw.getEntitiesByClass(
                    TacticalSquadEntity.class, getBoundingBox().expand(16.0),
                    e -> e != this && e.isAlive() && e.getFactionIndex() == fIdx);
            for (TacticalSquadEntity ally : allies) {
                if (ally.getTarget() == null) ally.setTarget(target);
            }
            if (getHealth() < getMaxHealth() * 0.25f && !hasStatusEffect(StatusEffects.REGENERATION)) {
                addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 60, 0));
                Vec3d away = getPos().subtract(target.getPos()).normalize().multiply(0.45);
                addVelocity(away.x, 0.12, away.z);
            }
        }

        // Racial Signature Combat AI:
        // Deepforge Dwarves: Fortress Shield Wall below 50% HP
        if (fIdx == FrontierSandboxState.IDX_DWARF && getHealth() < getMaxHealth() * 0.50f && !hasStatusEffect(StatusEffects.RESISTANCE)) {
            addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 80, 0));
            sw.spawnParticles(ParticleTypes.FLAME, getX(), getY() + 1.0, getZ(), 6, 0.4, 0.4, 0.4, 0.02);
        }
        // Starwood Elves: Arcane Skirmish Bolt at mid-range (6..16 blocks) + Rune Ward
        if (fIdx == FrontierSandboxState.IDX_ELF && arcaneBurstCooldown <= 0) {
            double distSq = squaredDistanceTo(target);
            if (distSq >= 36.0 && distSq <= 256.0 && canSee(target)) {
                float boltDmg = 4.0f + evolutionTier * 1.2f;
                target.damage(sw.getDamageSources().magic(), boltDmg);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 50, 0));
                Vec3d start = getEyePos();
                Vec3d end = target.getEyePos();
                for (int s = 1; s <= 6; s++) {
                    double frac = s / 6.0;
                    sw.spawnParticles(ParticleTypes.END_ROD,
                            start.x + (end.x - start.x) * frac,
                            start.y + (end.y - start.y) * frac,
                            start.z + (end.z - start.z) * frac,
                            2, 0.05, 0.05, 0.05, 0.01);
                }
                sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.HOSTILE, 0.7f, 1.3f);
                if (evolutionTier >= 3 && !hasStatusEffect(StatusEffects.SPEED)) {
                    addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 60, 0));
                }
                arcaneBurstCooldown = 55;
            }
        }

        // T3: Sapper Bridging & Climbing with auto-decaying TempScaffoldBlock! (Dwarves build faster)
        if (evolutionTier >= 3 && scaffoldCooldown <= 0) {
            double dy = target.getY() - getY();
            double horiz = Math.hypot(target.getX() - getX(), target.getZ() - getZ());
            int baseCd = (fIdx == FrontierSandboxState.IDX_DWARF) ? 24 : 42;
            if (dy >= 2.2 && horiz <= 12.0) {
                BlockPos below = getBlockPos();
                if (sw.getBlockState(below).isAir() || sw.getBlockState(below).isReplaceable()) {
                    sw.setBlockState(below, RelicRuinMod.TEMP_SCAFFOLD.getDefaultState(), 3);
                    setPosition(getX(), getY() + 1.05, getZ());
                    sw.playSound(null, below, SoundEvents.BLOCK_SCAFFOLDING_PLACE, SoundCategory.HOSTILE, 0.8f, 1.0f);
                    scaffoldCooldown = ("登城".equals(counterTag) && evolutionTier >= 4) ? Math.min(20, baseCd) : baseCd;
                }
            } else if (horiz >= 3.0 && horiz <= 14.0) {
                Vec3d stepDir = new Vec3d(target.getX() - getX(), 0, target.getZ() - getZ()).normalize();
                BlockPos aheadBelow = BlockPos.ofFloored(getX() + stepDir.x * 1.4, getY() - 0.6, getZ() + stepDir.z * 1.4);
                if (sw.getBlockState(aheadBelow).isAir()) {
                    sw.setBlockState(aheadBelow, RelicRuinMod.TEMP_SCAFFOLD.getDefaultState(), 3);
                    sw.playSound(null, aheadBelow, SoundEvents.BLOCK_SCAFFOLDING_PLACE, SoundCategory.HOSTILE, 0.7f, 1.1f);
                    scaffoldCooldown = Math.max(20, baseCd - 8);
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
        @Override public int getFactionIndex() { return FrontierSandboxState.IDX_HUMAN; }
    }

    public static class DeepforgeDwarfEntity extends TacticalSquadEntity {
        public DeepforgeDwarfEntity(EntityType<? extends HostileEntity> type, World world) { super(type, world); }
        @Override public int getFactionIndex() { return FrontierSandboxState.IDX_DWARF; }
    }

    public static class StarwoodElfEntity extends TacticalSquadEntity {
        public StarwoodElfEntity(EntityType<? extends HostileEntity> type, World world) { super(type, world); }
        @Override public int getFactionIndex() { return FrontierSandboxState.IDX_ELF; }
    }

    public static class AshRaiderEntity extends TacticalSquadEntity {
        public AshRaiderEntity(EntityType<? extends HostileEntity> type, World world) { super(type, world); }
        @Override public int getFactionIndex() { return FrontierSandboxState.IDX_ASH; }
    }
}
