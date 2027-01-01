package com.aetherash.relic;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * Twilight-Forest-style Boss Victory Trophy Block:
 * Placeable in guild halls; right-click to trigger the Boss's signature roar and particles!
 */
public class BossTrophyBlock extends Block {
    private static final VoxelShape SHAPE = Block.createCuboidShape(3, 0, 3, 13, 13, 13);
    private final String title;
    private final SoundEvent roarSound;
    private final ParticleEffect particle;

    public BossTrophyBlock(Settings settings, String title, SoundEvent roarSound, ParticleEffect particle) {
        super(settings);
        this.title = title;
        this.roarSound = roarSound;
        this.particle = particle;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient && world instanceof ServerWorld sw) {
            world.playSound(null, pos, roarSound, SoundCategory.BLOCKS, 1.0f, 0.9f);
            sw.spawnParticles(particle, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 24, 0.45, 0.45, 0.45, 0.06);
            player.sendMessage(Text.literal("§6[首杀纪念雕像] §f" + title + " — 荣耀永存！"), true);
        }
        return ActionResult.SUCCESS;
    }
}
