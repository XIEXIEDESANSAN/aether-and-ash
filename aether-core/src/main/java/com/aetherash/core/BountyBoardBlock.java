package com.aetherash.core;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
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

/**
 * Shared Frontier Bounty Board:
 * - Right-Click: displays current server-wide 3-day bounty cycle progress.
 * - Sneak + Right-Click: claims all completed unclaimed bounties for the player.
 */
public class BountyBoardBlock extends Block {
    public BountyBoardBlock(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient || !(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        BountyState bs = BountyState.get(sw);

        if (player.isSneaking()) {
            int claimedCount = 0;
            if (bs.canClaim(player.getUuid(), 1)) {
                bs.markClaimed(player.getUuid(), 1);
                player.getInventory().offerOrDrop(new ItemStack(Items.EMERALD, 6));
                player.getInventory().offerOrDrop(new ItemStack(AetherCoreMod.WAYSTONE_SCROLL, 2));
                claimedCount++;
            }
            if (bs.canClaim(player.getUuid(), 2)) {
                bs.markClaimed(player.getUuid(), 2);
                player.getInventory().offerOrDrop(new ItemStack(Items.EMERALD, 6));
                player.getInventory().offerOrDrop(new ItemStack(AetherCoreMod.ARCANE_AMBER, 2));
                claimedCount++;
            }
            if (bs.canClaim(player.getUuid(), 3)) {
                bs.markClaimed(player.getUuid(), 3);
                player.getInventory().offerOrDrop(new ItemStack(Items.EMERALD, 12));
                player.getInventory().offerOrDrop(new ItemStack(AetherCoreMod.AETHER_SHARD, 3));
                claimedCount++;
            }
            if (claimedCount > 0) {
                world.playSound(null, pos, SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 0.9f, 1.2f);
                sw.spawnParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 16, 0.4, 0.4, 0.4, 0.05);
                player.sendMessage(Text.literal("§a§l[悬赏结算] §f成功领取 §e" + claimedCount + " §f项共享悬赏奖励！"), false);
            } else {
                player.sendMessage(Text.literal("§7[公用悬赏板] 当前没有可领取的新奖励（完成后潜行右键领取）。"), true);
            }
            return ActionResult.CONSUME;
        }

        player.sendMessage(Text.literal("§6§l=== 边境公用悬赏板 (第 " + (bs.getCycleIndex() + 1) + " 期 · 每3天刷新) ==="), false);
        player.sendMessage(Text.literal("§e1. 荒野清剿 §f击杀敌对怪物: §a" + bs.getHostileKills() + "/" + BountyState.TARGET_HOSTILES
                + (bs.canClaim(player.getUuid(), 1) ? " §b[可领取]" : "")), false);
        player.sendMessage(Text.literal("§e2. 铁匠淬火 §f水槽/锅淬火锻造: §a" + bs.getQuenchCount() + "/" + BountyState.TARGET_QUENCH
                + (bs.canClaim(player.getUuid(), 2) ? " §b[可领取]" : "")), false);
        player.sendMessage(Text.literal("§e3. 讨伐强敌 §f击败任意 Boss: §a" + bs.getBossKills() + "/" + BountyState.TARGET_BOSS
                + (bs.canClaim(player.getUuid(), 3) ? " §b[可领取]" : "")), false);
        player.sendMessage(Text.literal("§7提示：任意群友推进皆计入全服进度，完成后【潜行 + 右键】悬赏板领取个人奖励！"), false);
        return ActionResult.SUCCESS;
    }
}
