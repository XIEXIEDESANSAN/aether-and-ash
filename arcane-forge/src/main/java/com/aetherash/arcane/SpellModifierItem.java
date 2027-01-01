package com.aetherash.arcane;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class SpellModifierItem extends Item {
    private final String modifierId;

    public SpellModifierItem(String modifierId, Settings settings) {
        super(settings);
        this.modifierId = modifierId;
    }

    public String getModifierId() {
        return modifierId;
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        SpellRegistry.ModifierEntry mod = SpellRegistry.getModifier(modifierId);
        if (mod != null) {
            tooltip.add(Text.literal("§d法杖修饰符 §7| §f" + mod.desc));
            tooltip.add(Text.literal("§e用法：§f放于副手，主手持法杖潜行+右键写入槽位，作用于下一个法术"));
        }
    }
}
