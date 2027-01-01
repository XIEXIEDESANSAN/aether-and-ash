package com.aetherash.core;

import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Co-op Camp War Banner: rallies allies within 16 blocks (Regen I + Fire Res),
 * while drawing nearby non-Boss minions toward the banner (teamwork defense!).
 */
public class WarBannerBlock extends BlockWithEntity {
    private static final VoxelShape SHAPE = Block.createCuboidShape(6, 0, 6, 10, 16, 10);

    public WarBannerBlock(Settings settings) {
        super(settings);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new WarBannerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world.isClient ? null : checkType(type, AetherCoreMod.WAR_BANNER_BE, WarBannerBlockEntity::tick);
    }

    public static class WarBannerBlockEntity extends BlockEntity {
        private static final int SCHEMA_VERSION = 1;
        private int tickCounter = 0;

        public WarBannerBlockEntity(BlockPos pos, BlockState state) {
            super(AetherCoreMod.WAR_BANNER_BE, pos, state);
        }

        @Override
        protected void writeNbt(NbtCompound nbt) {
            super.writeNbt(nbt);
            nbt.putInt("SchemaVersion", SCHEMA_VERSION);
        }

        public static void tick(World world, BlockPos pos, BlockState state, WarBannerBlockEntity be) {
            if (world.isClient || !(world instanceof ServerWorld sw)) return;
            be.tickCounter++;
            if (be.tickCounter % 40 != 0) return;

            Box area = new Box(pos).expand(16.0);
            List<PlayerEntity> players = sw.getEntitiesByClass(PlayerEntity.class, area, PlayerEntity::isAlive);
            if (!players.isEmpty()) {
                sw.spawnParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5, 8, 0.3, 0.25, 0.3, 0.02);
                for (PlayerEntity p : players) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 70, 0, true, false));
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 70, 0, true, false));
                }
                // Draw non-Boss hostile minions toward the banner (co-op protect-the-banner!)
                List<HostileEntity> minions = sw.getEntitiesByClass(HostileEntity.class, new Box(pos).expand(12.0),
                        m -> m.isAlive() && m.getMaxHealth() < 120.0f);
                for (HostileEntity m : minions) {
                    m.getNavigation().startMovingTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 1.05);
                }
            }
        }
    }
}
