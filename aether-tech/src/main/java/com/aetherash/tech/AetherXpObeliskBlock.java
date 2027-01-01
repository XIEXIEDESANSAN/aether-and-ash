package com.aetherash.tech;

import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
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
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class AetherXpObeliskBlock extends BlockWithEntity {
    public AetherXpObeliskBlock(Settings settings) { super(settings); }

    @Override
    public BlockRenderType getRenderType(BlockState state) { return BlockRenderType.MODEL; }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new XpObeliskBlockEntity(pos, state);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        if (world.getBlockEntity(pos) instanceof XpObeliskBlockEntity obelisk) {
            if (player.isSneaking()) {
                // Withdraw 1 level (or up to 5 levels)
                if (obelisk.storedLevels > 0) {
                    int take = Math.min(5, obelisk.storedLevels);
                    obelisk.storedLevels -= take;
                    obelisk.markDirty();
                    player.addExperienceLevels(take);
                    world.playSound(null, pos, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 0.7f, 1.3f);
                    if (world instanceof ServerWorld sw) {
                        sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 12, 0.3, 0.4, 0.3, 0.05);
                    }
                    player.sendMessage(Text.literal("§a[苍穹经验塔] §f已取出 §e" + take + " 级§f经验，塔内剩余：§b" + obelisk.storedLevels + " 级"), true);
                } else {
                    player.sendMessage(Text.literal("§7[苍穹经验塔] 塔内暂无存储经验。直接右键可存入经验，潜行右键可取出。"), true);
                }
            } else {
                // Deposit up to 5 levels
                if (player.experienceLevel > 0) {
                    int put = Math.min(5, player.experienceLevel);
                    player.addExperienceLevels(-put);
                    obelisk.storedLevels += put;
                    obelisk.markDirty();
                    world.playSound(null, pos, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.BLOCKS, 0.9f, 1.2f);
                    if (world instanceof ServerWorld sw) {
                        sw.spawnParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 16, 0.3, 0.4, 0.3, 0.08);
                    }
                    player.sendMessage(Text.literal("§b[苍穹经验塔] §f已安全存入 §e" + put + " 级§f经验，当前塔内共存储：§a" + obelisk.storedLevels + " 级"), true);
                } else {
                    player.sendMessage(Text.literal("§b[苍穹经验塔] §7当前存储：§e" + obelisk.storedLevels + " 级 §7（右键存入，§e潜行+右键§7取出）"), true);
                }
            }
            return ActionResult.CONSUME;
        }
        return ActionResult.SUCCESS;
    }

    public static class XpObeliskBlockEntity extends BlockEntity {
        public int storedLevels = 0;

        public XpObeliskBlockEntity(BlockPos pos, BlockState state) {
            super(AetherTechMod.XP_OBELISK_BE, pos, state);
        }

        @Override
        protected void writeNbt(NbtCompound nbt) {
            super.writeNbt(nbt);
            nbt.putInt("StoredLevels", storedLevels);
        }

        @Override
        public void readNbt(NbtCompound nbt) {
            super.readNbt(nbt);
            storedLevels = nbt.getInt("StoredLevels");
        }
    }
}
