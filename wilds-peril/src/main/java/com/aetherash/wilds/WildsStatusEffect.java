package com.aetherash.wilds;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;

public class WildsStatusEffect extends StatusEffect {
    private final int tickInterval;
    private final float damage;
    private final boolean isBleed;

    public WildsStatusEffect(StatusEffectCategory category, int color, int tickInterval, float damage, boolean isBleed) {
        super(category, color);
        this.tickInterval = tickInterval;
        this.damage = damage;
        this.isBleed = isBleed;
    }

    @Override
    public boolean canApplyUpdateEffect(int duration, int amplifier) {
        return duration % Math.max(10, tickInterval / (amplifier + 1)) == 0;
    }

    @Override
    public void applyUpdateEffect(LivingEntity entity, int amplifier) {
        if (!entity.getWorld().isClient) {
            entity.damage(entity.getDamageSources().magic(), damage + amplifier * 0.5f);
            if (isBleed && entity.getWorld() instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.CRIMSON_SPORE, entity.getX(), entity.getY() + 1.0, entity.getZ(), 6, 0.3, 0.4, 0.3, 0.02);
            }
        }
    }
}
