package com.aetherash.wilds;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class FrontierBrazierBlock extends BlockWithEntity {
    public FrontierBrazierBlock(Settings settings) { super(settings); }

    @Override
    public BlockRenderType getRenderType(BlockState state) { return BlockRenderType.MODEL; }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new FrontierBrazierBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return checkType(type, WildsPerilMod.BRAZIER_BE, FrontierBrazierBlockEntity::tick);
    }

    public static class FrontierBrazierBlockEntity extends BlockEntity {
        // v5.0 Optimization: pre-cached bounding boxes + staggered tick + player-presence short-circuit
        private final Box healBox;
        private final Box mobBox;

        public FrontierBrazierBlockEntity(BlockPos pos, BlockState state) {
            super(WildsPerilMod.BRAZIER_BE, pos, state);
            this.healBox = new Box(pos).expand(6.5);
            this.mobBox = new Box(pos).expand(8.5);
        }

        public static void tick(World world, BlockPos pos, BlockState state, FrontierBrazierBlockEntity be) {
            if (world.isClient || !(world instanceof ServerWorld sw)) return;
            long t = world.getTime() + pos.asLong();
            if (t % 12 == 0) {
                sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 1, 0.15, 0.1, 0.15, 0.01);
            }
            if (t % 40 == 0) {
                // Short-circuit: skip entity scans completely when no player is within 18 blocks!
                if (sw.getClosestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 18.0, false) == null) return;
                List<PlayerEntity> players = sw.getEntitiesByClass(PlayerEntity.class, be.healBox, PlayerEntity::isAlive);
                for (PlayerEntity p : players) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 60, 0, true, false));
                    p.removeStatusEffect(WildsPerilMod.BLEEDING);
                    p.removeStatusEffect(WildsPerilMod.MIASMA);
                }
                List<HostileEntity> mobs = sw.getEntitiesByClass(HostileEntity.class, be.mobBox, HostileEntity::isAlive);
                for (HostileEntity m : mobs) {
                    m.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 60, 0, true, false));
                }
            }
        }
    }
}
