package com.aetherash.core;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class OffhandCharmItems {
    public static class CharmItem extends Item {
        private final String desc;
        private final Formatting color;

        public CharmItem(String desc, Formatting color, Settings settings) {
            super(settings);
            this.desc = desc;
            this.color = color;
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal(desc).formatted(color));
        }
    }
}
