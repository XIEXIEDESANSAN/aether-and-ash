package com.aetherash.arcane;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class SpellScrollItem extends Item {
    private final String spellId;

    public SpellScrollItem(String spellId, Settings settings) {
        super(settings);
        this.spellId = spellId;
    }

    public String getSpellId() {
        return spellId;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
            SpellRegistry.SpellEntry spell = SpellRegistry.getSpell(spellId);
            if (spell == null) return TypedActionResult.pass(stack);

            ArcaneManaState manaState = ArcaneManaState.get(sw);
            int mastery = manaState.getMastery(sp.getUuid(), spellId);
            if (mastery < 100) {
                ArcaneNetworking.sendOpenDecipher(sp, spellId, mastery);
                return TypedActionResult.success(stack);
            }

            // Learned: direct hand-casting (100% mana cost, base damage, 6.5 deg spread)
            if (sp.getItemCooldownManager().isCoolingDown(this)) {
                return TypedActionResult.fail(stack);
            }
            if (!manaState.consumeMana(sp, spell.manaCost)) {
                return TypedActionResult.fail(stack);
            }
            float spread = spell.ignoreAccuracy ? 0.0f : 6.5f;
            SpellRegistry.castSpell(sw, sp, spellId, 1.0f, spread, 0, 1.0f, false);
            sp.getItemCooldownManager().set(this, spell.cooldownTicks);
            return TypedActionResult.success(stack);
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        SpellRegistry.SpellEntry spell = SpellRegistry.getSpell(spellId);
        if (spell != null) {
            tooltip.add(Text.literal("§b法术卷轴 §7| §f耗蓝: " + (int) spell.manaCost + " | 冷却: " + String.format("%.1fs", spell.cooldownTicks / 20.0f)));
            tooltip.add(Text.literal("§7" + spell.desc));
            tooltip.add(Text.literal("§e途径1·解密：§f未学会时右键解密(每次 +35%，约3次满级)；学会后徒手直放"));
            tooltip.add(Text.literal("§d途径2·实战：§f副手持卷轴，主手持法杖潜行+右键装填，有效施法 +5%/次(1.5s冷却)"));
        }
    }
}
