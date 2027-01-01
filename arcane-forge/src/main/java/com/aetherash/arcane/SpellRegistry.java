package com.aetherash.arcane;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class SpellRegistry {
    public static class SpellEntry {
        public final String id;
        public final String displayName;
        public final String desc;
        public final float manaCost;
        public final float baseDamage;
        public final int cooldownTicks;
        public final boolean ignoreAccuracy;
        public final int colorHex;

        public SpellEntry(String id, String displayName, String desc, float manaCost,
                          float baseDamage, int cooldownTicks, boolean ignoreAccuracy, int colorHex) {
            this.id = id;
            this.displayName = displayName;
            this.desc = desc;
            this.manaCost = manaCost;
            this.baseDamage = baseDamage;
            this.cooldownTicks = cooldownTicks;
            this.ignoreAccuracy = ignoreAccuracy;
            this.colorHex = colorHex;
        }
    }

    public static class ModifierEntry {
        public final String id;
        public final String displayName;
        public final String desc;
        public final float manaMult;
        public final int extraProjectiles;
        public final float rangeMult;
        public final float cdMult;
        public final boolean triggerEmber;

        public ModifierEntry(String id, String displayName, String desc, float manaMult,
                             int extraProjectiles, float rangeMult, float cdMult, boolean triggerEmber) {
            this.id = id;
            this.displayName = displayName;
            this.desc = desc;
            this.manaMult = manaMult;
            this.extraProjectiles = extraProjectiles;
            this.rangeMult = rangeMult;
            this.cdMult = cdMult;
            this.triggerEmber = triggerEmber;
        }
    }

    public static final Map<String, SpellEntry> SPELLS = new LinkedHashMap<>();
    public static final Map<String, ModifierEntry> MODIFIERS = new LinkedHashMap<>();
    private static final Random RNG = new Random();

    static {
        regSpell(new SpellEntry("lumos_orb", "光亮法球", "照明探索并标记暗处敌怪(发光12秒)", 12.0f, 1.5f, 24, false, 0x38BDF8));
        regSpell(new SpellEntry("frost_bind", "霜缚寒矢", "寒霜弹道造成魔法伤并强效减速", 18.0f, 5.5f, 30, false, 0x7DD3FC));
        regSpell(new SpellEntry("ember_bolt", "余烬火球", "灼热弹道点燃目标并产生小型溅射", 20.0f, 6.5f, 32, false, 0xF97316));
        regSpell(new SpellEntry("aegis_pulse", "圣盾脉冲", "范围护盾：自身与队友抗性I+吸收I(4.5秒)", 24.0f, 0.0f, 90, true, 0xFACC15));
        regSpell(new SpellEntry("purify_wave", "净化涟漪", "清除自身与队友毒/凋零/缓慢并回复3生命", 20.0f, 0.0f, 80, true, 0x34D399));
        regSpell(new SpellEntry("phase_step", "短距折跃", "向前瞬移6.5格(受Boss领域边界约束)", 22.0f, 0.0f, 65, true, 0xC084FC));

        regMod(new ModifierEntry("mod_double_cast", "双重施法符文", "令下个投射法术+1发(耗蓝×1.45)", 1.45f, 1, 1.0f, 1.05f, false));
        regMod(new ModifierEntry("mod_swift_bolt", "疾风加速符文", "射程×1.4且冷却-20%(耗蓝×1.15)", 1.15f, 0, 1.4f, 0.80f, false));
        regMod(new ModifierEntry("mod_ember_trigger", "余烬触发符文", "命中额外触发3.5伤余烬爆裂(最多1层,耗蓝×1.35)", 1.35f, 0, 1.0f, 1.0f, true));
    }

    private static void regSpell(SpellEntry e) { SPELLS.put(e.id, e); }
    private static void regMod(ModifierEntry m) { MODIFIERS.put(m.id, m); }

    public static SpellEntry getSpell(String id) { return SPELLS.get(id); }
    public static ModifierEntry getModifier(String id) { return MODIFIERS.get(id); }
    public static boolean isModifier(String id) { return MODIFIERS.containsKey(id); }

    private static Vec3d applySpread(Vec3d dir, float spreadDeg) {
        if (spreadDeg <= 0.05f) return dir;
        double rad = Math.toRadians(spreadDeg);
        double dx = (RNG.nextDouble() * 2.0 - 1.0) * rad;
        double dy = (RNG.nextDouble() * 2.0 - 1.0) * rad;
        double dz = (RNG.nextDouble() * 2.0 - 1.0) * rad;
        return dir.add(dx, dy, dz).normalize();
    }

    public static boolean castSpell(ServerWorld sw, ServerPlayerEntity player, String spellId,
                                    float damageMult, float spreadDeg, int extraProjectiles,
                                    float rangeMult, boolean triggerEmber) {
        SpellEntry spell = SPELLS.get(spellId);
        if (spell == null) return false;

        switch (spellId) {
            case "lumos_orb": {
                int count = 1 + extraProjectiles;
                int maxSteps = Math.round(18 * rangeMult);
                for (int shot = 0; shot < count; shot++) {
                    Vec3d start = player.getEyePos();
                    Vec3d dir = applySpread(player.getRotationVector(), spreadDeg + (shot > 0 ? 3.0f : 0.0f));
                    Vec3d end = start.add(dir.multiply(maxSteps));
                    for (int i = 1; i <= maxSteps; i++) {
                        Vec3d p = start.add(dir.multiply(i));
                        sw.spawnParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.01);
                        if (!sw.getBlockState(BlockPos.ofFloored(p)).isAir()) {
                            end = p;
                            break;
                        }
                    }
                    sw.spawnParticles(ParticleTypes.GLOW, end.x, end.y, end.z, 24, 1.2, 1.2, 1.2, 0.02);
                    for (HostileEntity mob : sw.getEntitiesByClass(HostileEntity.class,
                            new Box(end.x - 6, end.y - 4, end.z - 6, end.x + 6, end.y + 4, end.z + 6), LivingEntity::isAlive)) {
                        mob.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 240, 0));
                        if (spell.baseDamage > 0) {
                            mob.damage(sw.getDamageSources().indirectMagic(player, player), spell.baseDamage * damageMult);
                        }
                    }
                }
                sw.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.5f);
                return true;
            }
            case "frost_bind": {
                int count = 1 + extraProjectiles;
                int maxSteps = Math.round(20 * rangeMult);
                boolean hitAny = false;
                for (int shot = 0; shot < count; shot++) {
                    Vec3d start = player.getEyePos();
                    Vec3d dir = applySpread(player.getRotationVector(), spreadDeg + (shot > 0 ? 3.5f : 0.0f));
                    for (int i = 1; i <= maxSteps; i++) {
                        Vec3d p = start.add(dir.multiply(i));
                        sw.spawnParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.01);
                        if (!sw.getBlockState(BlockPos.ofFloored(p)).isAir()) break;
                        List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class,
                                new Box(p.x - 0.85, p.y - 0.85, p.z - 0.85, p.x + 0.85, p.y + 0.85, p.z + 0.85), LivingEntity::isAlive);
                        if (!hits.isEmpty()) {
                            HostileEntity target = hits.get(0);
                            target.damage(sw.getDamageSources().indirectMagic(player, player), spell.baseDamage * damageMult);
                            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 70, 2));
                            if (triggerEmber) triggerEmberBurst(sw, player, target.getPos(), damageMult);
                            hitAny = true;
                            break;
                        }
                    }
                }
                sw.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.7f, 1.6f);
                return hitAny;
            }
            case "ember_bolt": {
                int count = 1 + extraProjectiles;
                int maxSteps = Math.round(20 * rangeMult);
                boolean hitAny = false;
                for (int shot = 0; shot < count; shot++) {
                    Vec3d start = player.getEyePos();
                    Vec3d dir = applySpread(player.getRotationVector(), spreadDeg + (shot > 0 ? 3.5f : 0.0f));
                    for (int i = 1; i <= maxSteps; i++) {
                        Vec3d p = start.add(dir.multiply(i));
                        sw.spawnParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 2, 0.06, 0.06, 0.06, 0.01);
                        if (!sw.getBlockState(BlockPos.ofFloored(p)).isAir()) {
                            sw.spawnParticles(ParticleTypes.LAVA, p.x, p.y, p.z, 6, 0.3, 0.3, 0.3, 0.04);
                            break;
                        }
                        List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class,
                                new Box(p.x - 0.9, p.y - 0.9, p.z - 0.9, p.x + 0.9, p.y + 0.9, p.z + 0.9), LivingEntity::isAlive);
                        if (!hits.isEmpty()) {
                            HostileEntity target = hits.get(0);
                            target.damage(sw.getDamageSources().indirectMagic(player, player), spell.baseDamage * damageMult);
                            target.setOnFireFor(4);
                            for (HostileEntity near : sw.getEntitiesByClass(HostileEntity.class, target.getBoundingBox().expand(2.2), LivingEntity::isAlive)) {
                                if (near != target) {
                                    near.damage(sw.getDamageSources().indirectMagic(player, player), 2.5f * damageMult);
                                    near.setOnFireFor(2);
                                }
                            }
                            if (triggerEmber) triggerEmberBurst(sw, player, target.getPos(), damageMult);
                            hitAny = true;
                            break;
                        }
                    }
                }
                sw.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.75f, 1.25f);
                return hitAny;
            }
            case "aegis_pulse": {
                for (PlayerEntity ally : sw.getEntitiesByClass(PlayerEntity.class, player.getBoundingBox().expand(5.5), LivingEntity::isAlive)) {
                    ally.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 90, 0));
                    ally.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 90, 0));
                }
                sw.spawnParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 26, 2.0, 0.5, 2.0, 0.04);
                sw.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.75f, 1.5f);
                return true;
            }
            case "purify_wave": {
                for (PlayerEntity ally : sw.getEntitiesByClass(PlayerEntity.class, player.getBoundingBox().expand(5.5), LivingEntity::isAlive)) {
                    ally.removeStatusEffect(StatusEffects.POISON);
                    ally.removeStatusEffect(StatusEffects.WITHER);
                    ally.removeStatusEffect(StatusEffects.SLOWNESS);
                    ally.removeStatusEffect(StatusEffects.WEAKNESS);
                    ally.heal(3.0f);
                }
                sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1.0, player.getZ(), 24, 2.0, 0.8, 2.0, 0.04);
                sw.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.85f, 1.35f);
                return true;
            }
            case "phase_step": {
                boolean startedInDomain = AetherCoreMod.IS_IN_BOSS_DOMAIN.test(sw, player.getBlockPos());
                Vec3d look = player.getRotationVector().normalize();
                Vec3d target = player.getPos();
                double maxDist = 6.5 * Math.min(1.3, rangeMult);
                for (double d = 1.0; d <= maxDist; d += 0.5) {
                    Vec3d cand = player.getPos().add(look.multiply(d));
                    BlockPos bp = BlockPos.ofFloored(cand.x, cand.y + 0.1, cand.z);
                    if (startedInDomain && !AetherCoreMod.IS_IN_BOSS_DOMAIN.test(sw, bp)) {
                        player.sendMessage(Text.literal("§c[Boss领域] §f折跃无法穿越领域结界！"), true);
                        break;
                    }
                    if (sw.getBlockState(bp).isAir() && sw.getBlockState(bp.up()).isAir()) {
                        target = cand;
                    } else {
                        break;
                    }
                }
                sw.spawnParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.4, 0.8, 0.4, 0.15);
                player.requestTeleport(target.x, target.y, target.z);
                sw.playSound(null, player.getBlockPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.8f, 1.35f);
                return true;
            }
            default:
                return false;
        }
    }

    private static void triggerEmberBurst(ServerWorld sw, ServerPlayerEntity player, Vec3d pos, float damageMult) {
        sw.spawnParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.8, pos.z, 18, 0.9, 0.5, 0.9, 0.06);
        for (HostileEntity mob : sw.getEntitiesByClass(HostileEntity.class,
                new Box(pos.x - 2.6, pos.y - 1.5, pos.z - 2.6, pos.x + 2.6, pos.y + 2.5, pos.z + 2.6), LivingEntity::isAlive)) {
            mob.damage(sw.getDamageSources().indirectMagic(player, player), 3.5f * damageMult);
            mob.setOnFireFor(2);
        }
    }
}
