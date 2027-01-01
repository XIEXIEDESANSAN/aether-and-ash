package com.aetherash.relic;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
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
import net.minecraft.world.World;

public class BossSummonAltarBlock extends Block {
    public BossSummonAltarBlock(Settings settings) { super(settings); }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient) return ActionResult.SUCCESS;
        ServerWorld sw = (ServerWorld) world;
        ItemStack stack = player.getStackInHand(hand);

        if (stack.isOf(RelicRuinMod.CINDER_HEART) || stack.isOf(RelicRuinMod.AETHER_CROWN)) {
            if (!sw.getEntitiesByClass(BaseRelicBossEntity.class, new Box(pos).expand(28.0), LivingEntity::isAlive).isEmpty()) {
                player.sendMessage(Text.literal("§c[苍穹征召祭坛] §7当前竞技场中已有 Boss 存活，请先击败后再征召！"), true);
                return ActionResult.FAIL;
            }
        }

        int nearbyPlayers = Math.max(1, sw.getEntitiesByClass(PlayerEntity.class, new Box(pos).expand(28.0), LivingEntity::isAlive).size());

        if (stack.isOf(RelicRuinMod.CINDER_HEART)) {
            if (!player.getAbilities().creativeMode) stack.decrement(1);
            RelicBossEntities.CinderWardenEntity boss = RelicRuinMod.CINDER_WARDEN.create(sw);
            if (boss != null) {
                boss.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 0, 0);
                boss.setArenaCenter(pos);
                boss.scaleForPlayers(nearbyPlayers);
                sw.spawnEntity(boss);
                spawnCosmeticLightning(sw, pos);
                sw.spawnParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 45, 1.5, 1.0, 1.5, 0.1);
                world.playSound(null, pos, SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.HOSTILE, 1.3f, 0.8f);
                player.sendMessage(Text.literal("§c§l[征召成功] §f余烬典狱长已苏醒！Boss 结界已封闭 (参与人数缩放: " + nearbyPlayers + "人)"), false);
            }
            return ActionResult.CONSUME;
        }

        if (stack.isOf(RelicRuinMod.AETHER_CROWN)) {
            if (!player.getAbilities().creativeMode) stack.decrement(1);
            RelicBossEntities.SovereignEntity boss = RelicRuinMod.SOVEREIGN.create(sw);
            if (boss != null) {
                boss.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 0, 0);
                boss.setArenaCenter(pos);
                boss.scaleForPlayers(nearbyPlayers);
                sw.spawnEntity(boss);
                spawnCosmeticLightning(sw, pos);
                sw.spawnParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 60, 1.5, 1.2, 1.5, 0.25);
                world.playSound(null, pos, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 1.4f, 0.7f);
                player.sendMessage(Text.literal("§d§l[终局降临] §f灰烬苍穹主宰降临于世！Boss 结界已封闭 (参与人数缩放: " + nearbyPlayers + "人)"), false);
            }
            return ActionResult.CONSUME;
        }

        player.sendMessage(Text.literal("§6[苍穹征召祭坛] §7请手持【余烬之心】召唤余烬典狱长，或手持【苍穹王冠】召唤灰烬苍穹主宰。"), true);
        return ActionResult.SUCCESS;
    }

    private static void spawnCosmeticLightning(ServerWorld sw, BlockPos pos) {
        LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(sw);
        if (bolt != null) {
            bolt.refreshPositionAfterTeleport(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
            bolt.setCosmetic(true);
            sw.spawnEntity(bolt);
        }
    }
}
