package com.aetherash.tech;

import com.aetherash.core.AetherCoreMod;
import com.aetherash.core.QuenchingTroughBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.Fluids;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class MedievalKineticBlock extends BlockWithEntity {
    public static final BooleanProperty ACTIVE = BooleanProperty.of("active");
    private final boolean waterwheel;

    public MedievalKineticBlock(boolean waterwheel, Settings settings) {
        super(settings);
        this.waterwheel = waterwheel;
        setDefaultState(getStateManager().getDefaultState().with(ACTIVE, false));
    }

    public boolean isWaterwheel() { return waterwheel; }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new KineticBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return world.isClient ? null : checkType(type, AetherTechMod.KINETIC_BE, KineticBlockEntity::tick);
    }

    public static boolean checkPowered(World world, BlockPos pos, boolean isWaterwheel) {
        if (isWaterwheel) {
            for (Direction d : Direction.values()) {
                if (world.getFluidState(pos.offset(d)).isOf(Fluids.WATER)
                        || world.getFluidState(pos.offset(d)).isOf(Fluids.FLOWING_WATER)) {
                    return true;
                }
            }
            return false;
        } else {
            return pos.getY() >= 72 && world.isSkyVisible(pos.up());
        }
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient) {
            boolean active = checkPowered(world, pos, waterwheel);
            if (waterwheel) {
                player.sendMessage(Text.literal(active
                        ? "§b[中世纪水车] §a运转中 §7| 自动为半径5格内淬火水槽补水，并加速附近熔炉与工坊设备！"
                        : "§b[中世纪水车] §c停转 §7| 请在相邻任意一格引入水流以驱动水车。"), true);
            } else {
                player.sendMessage(Text.literal(active
                        ? "§e[中世纪风车轴] §a运转中 §7| 高空风力强劲，持续加速半径6格内熔炉与工坊设备！"
                        : "§e[中世纪风车轴] §c风力不足 §7| 需放置在 Y≥72 且上方露天的位置。"), true);
            }
        }
        return ActionResult.SUCCESS;
    }

    public static class KineticBlockEntity extends BlockEntity {
        private int tickCount = 0;

        public KineticBlockEntity(BlockPos pos, BlockState state) {
            super(AetherTechMod.KINETIC_BE, pos, state);
        }

        public static void tick(World world, BlockPos pos, BlockState state, KineticBlockEntity be) {
            if (world.isClient || !(world instanceof ServerWorld sw)) return;
            be.tickCount++;
            if (be.tickCount % 40 != 0) return;

            Block b = state.getBlock();
            if (!(b instanceof MedievalKineticBlock mkb)) return;
            boolean isWater = mkb.isWaterwheel();
            boolean active = checkPowered(sw, pos, isWater);
            if (state.get(ACTIVE) != active) {
                sw.setBlockState(pos, state.with(ACTIVE, active), 3);
            }
            if (!active) return;

            int radius = isWater ? 5 : 6;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        BlockPos target = pos.add(dx, dy, dz);
                        BlockState ts = sw.getBlockState(target);
                        // Auto-refill Quenching Trough water via Waterwheel
                        if (isWater && ts.isOf(AetherCoreMod.QUENCHING_TROUGH)) {
                            int lvl = ts.get(QuenchingTroughBlock.WATER_LEVEL);
                            if (lvl < 4) {
                                sw.setBlockState(target, ts.with(QuenchingTroughBlock.WATER_LEVEL, 4), 3);
                                sw.spawnParticles(ParticleTypes.SPLASH, target.getX() + 0.5, target.getY() + 0.8, target.getZ() + 0.5, 4, 0.2, 0.1, 0.2, 0.02);
                            }
                        }
                        BlockEntity tbe = sw.getBlockEntity(target);
                        if (tbe instanceof IAetherEnergy ae) {
                            ae.receiveEnergy(isWater ? 12 : 16);
                        } else if (tbe instanceof AbstractFurnaceBlockEntity) {
                            // Tick furnace extra times for gentle kinetic smelting boost
                            for (int i = 0; i < (isWater ? 4 : 6); i++) {
                                AbstractFurnaceBlockEntity.tick(sw, target, ts, (AbstractFurnaceBlockEntity) tbe);
                            }
                        }
                    }
                }
            }

            if (isWater) {
                sw.spawnParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 5, 0.35, 0.2, 0.35, 0.04);
                if (be.tickCount % 160 == 0) {
                    sw.playSound(null, pos, SoundEvents.BLOCK_WATER_AMBIENT, SoundCategory.BLOCKS, 0.35f, 1.15f);
                }
            } else {
                sw.spawnParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 3, 0.4, 0.15, 0.4, 0.02);
            }
        }
    }
}
