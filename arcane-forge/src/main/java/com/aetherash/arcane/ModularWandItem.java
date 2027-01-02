package com.aetherash.arcane;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class ModularWandItem extends Item {
    private final int maxSlots;
    private final float manaMult;
    private final float damageMult;
    private final float spreadDeg;
    private final int minCooldown;

    public ModularWandItem(int maxSlots, float manaMult, float damageMult, float spreadDeg, int minCooldown, Settings settings) {
        super(settings);
        this.maxSlots = maxSlots;
        this.manaMult = manaMult;
        this.damageMult = damageMult;
        this.spreadDeg = spreadDeg;
        this.minCooldown = minCooldown;
    }

    public static List<String> getSlots(ItemStack stack) {
        List<String> out = new ArrayList<>();
        NbtCompound nbt = stack.getNbt();
        if (nbt != null && nbt.contains("SpellSlots", NbtElement.LIST_TYPE)) {
            NbtList list = nbt.getList("SpellSlots", NbtElement.STRING_TYPE);
            for (int i = 0; i < list.size(); i++) {
                out.add(list.getString(i));
            }
        }
        return out;
    }

    public static void setSlots(ItemStack stack, List<String> slots) {
        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putInt("SchemaVersion", 1);
        NbtList list = new NbtList();
        for (String s : slots) {
            list.add(NbtString.of(s));
        }
        nbt.put("SpellSlots", list);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient || !(world instanceof ServerWorld sw) || !(user instanceof ServerPlayerEntity sp)) {
            return TypedActionResult.success(stack, world.isClient());
        }

        // Sneak + Right-Click: slot management (offhand scroll/modifier -> push; empty offhand -> pop)
        if (sp.isSneaking() && hand == Hand.MAIN_HAND) {
            ItemStack off = sp.getOffHandStack();
            List<String> slots = getSlots(stack);
            if (off.getItem() instanceof SpellScrollItem scroll) {
                if (slots.size() >= maxSlots) {
                    sp.sendMessage(Text.literal("§c法杖槽位已满 (" + maxSlots + "/" + maxSlots + ")！空副手潜行右键可移除末槽。"), true);
                    return TypedActionResult.fail(stack);
                }
                slots.add(scroll.getSpellId());
                setSlots(stack, slots);
                sw.playSound(null, sp.getBlockPos(), SoundEvents.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.8f, 1.3f);
                SpellRegistry.SpellEntry se = SpellRegistry.getSpell(scroll.getSpellId());
                sp.sendMessage(Text.literal("§b[法杖编排] §f已写入法术【" + (se != null ? se.displayName : scroll.getSpellId()) + "】 (" + slots.size() + "/" + maxSlots + ")"), true);
                return TypedActionResult.success(stack);
            } else if (off.getItem() instanceof SpellModifierItem modItem) {
                if (slots.size() >= maxSlots) {
                    sp.sendMessage(Text.literal("§c法杖槽位已满 (" + maxSlots + "/" + maxSlots + ")！"), true);
                    return TypedActionResult.fail(stack);
                }
                slots.add(modItem.getModifierId());
                setSlots(stack, slots);
                sw.playSound(null, sp.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_PLACE, SoundCategory.PLAYERS, 0.8f, 1.4f);
                SpellRegistry.ModifierEntry me = SpellRegistry.getModifier(modItem.getModifierId());
                sp.sendMessage(Text.literal("§d[法杖编排] §f已写入修饰符【" + (me != null ? me.displayName : modItem.getModifierId()) + "】 (" + slots.size() + "/" + maxSlots + ")"), true);
                return TypedActionResult.success(stack);
            } else if (off.isEmpty() && !slots.isEmpty()) {
                String removed = slots.remove(slots.size() - 1);
                setSlots(stack, slots);
                sw.playSound(null, sp.getBlockPos(), SoundEvents.UI_BUTTON_CLICK.value(), SoundCategory.PLAYERS, 0.7f, 0.9f);
                sp.sendMessage(Text.literal("§7[法杖编排] §f已清除末槽 (" + removed + ")，剩余 " + slots.size() + "/" + maxSlots), true);
                return TypedActionResult.success(stack);
            }
        }

        // Normal Right-Click: compile & cast Noita sequence!
        List<String> slots = getSlots(stack);
        if (slots.isEmpty()) {
            sp.sendMessage(Text.literal("§7法杖尚无符文槽位！副手持法术卷轴或修饰符，潜行+右键写入。"), true);
            return TypedActionResult.fail(stack);
        }

        ArcaneManaState manaState = ArcaneManaState.get(sw);
        float pendingManaMult = 1.0f;
        int pendingExtraProj = 0;
        float pendingRangeMult = 1.0f;
        float pendingCdMult = 1.0f;
        boolean pendingTriggerEmber = false;

        // First pass: calculate total mana & verify at least 1 spell exists
        float totalMana = 0.0f;
        int totalCd = 0;
        int spellCount = 0;
        float tmpManaMult = 1.0f;
        for (String id : slots) {
            if (SpellRegistry.isModifier(id)) {
                SpellRegistry.ModifierEntry mod = SpellRegistry.getModifier(id);
                if (mod != null) tmpManaMult *= mod.manaMult;
            } else {
                SpellRegistry.SpellEntry spell = SpellRegistry.getSpell(id);
                if (spell != null) {
                    boolean learned = manaState.isLearned(sp.getUuid(), id);
                    float unlearnedPenalty = learned ? 1.0f : 1.20f;
                    totalMana += spell.manaCost * manaMult * tmpManaMult * unlearnedPenalty;
                    totalCd += spell.cooldownTicks;
                    spellCount++;
                    tmpManaMult = 1.0f;
                }
            }
        }

        if (spellCount == 0) {
            sp.sendMessage(Text.literal("§c法杖中只有修饰符，缺少主法术！"), true);
            return TypedActionResult.fail(stack);
        }
        if (!manaState.consumeMana(sp, totalMana)) {
            return TypedActionResult.fail(stack);
        }

        // Second pass: execute sequence (trigger capped strictly at 1 layer per spell)
        int finalCd = 0;
        for (String id : slots) {
            if (SpellRegistry.isModifier(id)) {
                SpellRegistry.ModifierEntry mod = SpellRegistry.getModifier(id);
                if (mod != null) {
                    pendingManaMult *= mod.manaMult;
                    pendingExtraProj = Math.min(2, pendingExtraProj + mod.extraProjectiles);
                    pendingRangeMult = Math.min(1.6f, pendingRangeMult * mod.rangeMult);
                    pendingCdMult = Math.max(0.65f, pendingCdMult * mod.cdMult);
                    if (mod.triggerEmber) pendingTriggerEmber = true;
                }
            } else {
                SpellRegistry.SpellEntry spell = SpellRegistry.getSpell(id);
                if (spell != null) {
                    boolean learned = manaState.isLearned(sp.getUuid(), id);
                    float actualSpread = spell.ignoreAccuracy ? 0.0f : (spreadDeg + (learned ? 0.0f : 2.5f));
                    boolean effective = SpellRegistry.castSpell(sw, sp, id, damageMult, actualSpread,
                            pendingExtraProj, pendingRangeMult, pendingTriggerEmber);
                    if (!learned && effective) {
                        manaState.addMastery(sp, id, 5, true);
                    }
                    finalCd += Math.round(spell.cooldownTicks * pendingCdMult);
                    pendingManaMult = 1.0f;
                    pendingExtraProj = 0;
                    pendingRangeMult = 1.0f;
                    pendingCdMult = 1.0f;
                    pendingTriggerEmber = false;
                }
            }
        }

        stack.damage(1, sp, p -> p.sendToolBreakStatus(hand));
        sp.getItemCooldownManager().set(this, Math.max(minCooldown, finalCd));
        return TypedActionResult.success(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal(String.format("§b槽位:%d §7| §a耗蓝:%.0f%% §7| §c伤害:%.0f%% §7| §e散射:%.1f°",
                maxSlots, manaMult * 100f, damageMult * 100f, spreadDeg)));
        List<String> slots = getSlots(stack);
        if (slots.isEmpty()) {
            tooltip.add(Text.literal("§8[空槽位] 副手持卷轴/修饰符，潜行+右键装填"));
        } else {
            StringBuilder sb = new StringBuilder("§d回路: ");
            for (int i = 0; i < slots.size(); i++) {
                String id = slots.get(i);
                String name = SpellRegistry.isModifier(id)
                        ? "§d[" + SpellRegistry.getModifier(id).displayName + "]"
                        : "§b[" + (SpellRegistry.getSpell(id) != null ? SpellRegistry.getSpell(id).displayName : id) + "]";
                if (i > 0) sb.append(" §7→ ");
                sb.append(name);
            }
            tooltip.add(Text.literal(sb.toString()));
            tooltip.add(Text.literal("§7空副手潜行+右键可卸下末槽；未学会法术有效施法 +5% 领悟度(1.5s冷却)"));
            tooltip.add(Text.literal("§8未学会法术暂受 +20% 耗蓝与 +2.5° 散射惩罚，领悟至 100% 后解除"));
        }
    }
}
