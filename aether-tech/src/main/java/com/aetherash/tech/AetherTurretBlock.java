package com.aetherash.tech;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AetherTurretBlock extends BlockWithEntity {
    public AetherTurretBlock(Settings settings) {
        super(settings);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new AetherTurretBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return checkType(type, AetherTechMod.TURRET_BE, AetherTurretBlockEntity::tick);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient && world.getBlockEntity(pos) instanceof AetherTurretBlockEntity turret) {
            player.sendMessage(Text.literal("§b[苍穹自动炮台] §f能量: §e" + turret.energy + " / " + turret.getMaxEnergy() + " AF §7(14格视线索敌)"), true);
        }
        return ActionResult.SUCCESS;
    }

    public static class AetherTurretBlockEntity extends BlockEntity implements IAetherEnergy {
        private static final int MAX_ENERGY = 6000;
        private int energy = 0;
        // v5.0 Optimization: pre-cached origin & search Box (zero per-tick allocation!)
        private final Vec3d origin;
        private final Box rangeBox;

        public AetherTurretBlockEntity(BlockPos pos, BlockState state) {
            super(AetherTechMod.TURRET_BE, pos, state);
            this.origin = new Vec3d(pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5);
            this.rangeBox = new Box(pos).expand(14.0, 6.0, 14.0);
        }

        @Override public int getEnergy() { return energy; }
        @Override public int getMaxEnergy() { return MAX_ENERGY; }
        @Override public boolean canReceive() { return true; }

        @Override
        public int receiveEnergy(int maxReceive) {
            int acc = Math.min(MAX_ENERGY - energy, maxReceive);
            if (acc > 0) { energy += acc; markDirty(); }
            return acc;
        }

        public static void tick(World world, BlockPos pos, BlockState state, AetherTurretBlockEntity be) {
            // Position-hashed stagger so multiple turrets never spike on the same tick!
            if (world.isClient || be.energy < 120 || ((world.getTime() + pos.asLong()) % 25 != 0)) return;
            ServerWorld sw = (ServerWorld) world;
            List<HostileEntity> hostiles = sw.getEntitiesByClass(HostileEntity.class, be.rangeBox, LivingEntity::isAlive);
            if (hostiles.isEmpty()) return;

            HostileEntity best = null;
            double bestDistSq = Double.MAX_VALUE;
            for (HostileEntity mob : hostiles) {
                double d = mob.squaredDistanceTo(be.origin);
                if (d < bestDistSq) {
                    // Line-of-sight check so turret never wastes AF shooting through solid walls
                    var hit = sw.raycast(new RaycastContext(be.origin, mob.getEyePos(), RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, mob));
                    if (hit.getType() == net.minecraft.util.hit.HitResult.Type.MISS) {
                        bestDistSq = d;
                        best = mob;
                    }
                }
            }
            if (best != null) {
                Vec3d end = best.getEyePos();
                Vec3d step = end.subtract(be.origin).multiply(1.0 / 10.0);
                for (int i = 1; i <= 10; i++) {
                    Vec3d p = be.origin.add(step.multiply(i));
                    sw.spawnParticles(ParticleTypes.GLOW, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.01);
                }
                best.damage(sw.getDamageSources().magic(), 8.0f);
                be.energy -= 120;
                be.markDirty();
                sw.playSound(null, pos, SoundEvents.ENTITY_GUARDIAN_ATTACK, SoundCategory.BLOCKS, 0.7f, 1.5f);
            }
        }

        @Override protected void writeNbt(NbtCompound nbt) { super.writeNbt(nbt); nbt.putInt("Energy", energy); }
        @Override public void readNbt(NbtCompound nbt) { super.readNbt(nbt); energy = nbt.getInt("Energy"); }
    }
}
