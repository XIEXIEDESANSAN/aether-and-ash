package com.aetherash.core;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AetherCodexItem extends Item {
    public static Runnable CLIENT_OPEN_SCREEN = () -> {};

    public AetherCodexItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        if (world.isClient) {
            CLIENT_OPEN_SCREEN.run();
        }
        return TypedActionResult.success(user.getStackInHand(hand));
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal("右键打开《苍穹铁律》全模组硬核攻略手册").formatted(Formatting.AQUA));
        tooltip.add(Text.literal("涵盖猩红蚀月、瘴气反制、符文祭坛、科技机械与双Boss机制").formatted(Formatting.GRAY));
    }
}
