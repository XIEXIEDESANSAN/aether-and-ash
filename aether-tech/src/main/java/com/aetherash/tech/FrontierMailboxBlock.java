package com.aetherash.tech;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

import java.util.List;

public class FrontierMailboxBlock extends Block {
    private static final VoxelShape SHAPE = createCuboidShape(2.0, 0.0, 2.0, 14.0, 15.0, 14.0);

    public FrontierMailboxBlock(Settings settings) {
        super(settings);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (world.isClient || !(world instanceof ServerWorld sw) || !(player instanceof ServerPlayerEntity sp)) {
            return ActionResult.SUCCESS;
        }
        if (hand != Hand.MAIN_HAND) return ActionResult.PASS;

        MailboxState mailbox = MailboxState.get(sw);
        ItemStack held = sp.getMainHandStack();

        // Sneak + Right-Click with item -> send package to online friend or public frontier dropbox
        if (sp.isSneaking() && !held.isEmpty()) {
            String recipient = "";
            for (ServerPlayerEntity other : sw.getServer().getPlayerManager().getPlayerList()) {
                if (!other.getUuid().equals(sp.getUuid())) {
                    recipient = other.getName().getString();
                    other.sendMessage(Text.literal("§e[驿站邮筒] §f好友 §b" + sp.getName().getString()
                            + " §f给你寄送了 §a" + held.getCount() + "x " + held.getName().getString()
                            + "§f，右键任意驿站邮筒即可领取！"), false);
                    break;
                }
            }
            mailbox.addMail(sp.getName().getString(), recipient, held.copy());
            String itemDesc = held.getCount() + "x " + held.getName().getString();
            held.setCount(0);
            sw.playSound(null, pos, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.BLOCKS, 0.8f, 1.25f);
            if (recipient.isEmpty()) {
                sp.sendMessage(Text.literal("§e[驿站邮筒] §f已将 §a" + itemDesc + " §f投入全服公共驿站箱（其他好友右键邮筒可领取）。"), false);
            } else {
                sp.sendMessage(Text.literal("§e[驿站邮筒] §f已将 §a" + itemDesc + " §f寄往好友 §b" + recipient + "§f！"), false);
            }
            return ActionResult.SUCCESS;
        }

        // Normal Right-Click -> claim all packages
        List<MailboxState.MailEntry> claimed = mailbox.claimFor(sp.getName().getString());
        if (claimed.isEmpty()) {
            sp.sendMessage(Text.literal("§7[驿站邮筒] §f当前没有待领取包裹。§e手持物品潜行+右键§f即可向好友/公共驿站寄送物资！"), true);
            return ActionResult.SUCCESS;
        }
        for (MailboxState.MailEntry e : claimed) {
            if (!sp.getInventory().insertStack(e.stack.copy())) {
                sp.dropItem(e.stack.copy(), false);
            }
            sp.sendMessage(Text.literal("§a[驿站收件] §f收到来自 §b" + e.senderName + " §f的包裹：§e"
                    + e.stack.getCount() + "x " + e.stack.getName().getString()), false);
        }
        sw.playSound(null, pos, SoundEvents.BLOCK_BARREL_OPEN, SoundCategory.BLOCKS, 0.9f, 1.15f);
        return ActionResult.SUCCESS;
    }
}
