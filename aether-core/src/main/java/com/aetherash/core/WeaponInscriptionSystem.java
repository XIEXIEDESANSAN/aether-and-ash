package com.aetherash.core;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.*;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;

import java.util.List;

/**
 * Single-slot Medieval Weapon Inscriptions + Whetstone Honing System.
 * Sneak + Right-Click an Anvil or Smithing Table with a melee weapon in mainhand
 * and a catalyst in offhand (Arcane Amber / Crimson Shard / Voidglass Shard / Aether Shard).
 */
public class WeaponInscriptionSystem {
    public static final String NBT_INSCRIPTION = "AetherInscription";
    public static final String NBT_HONED_HITS = "AetherHonedHits";
    private static final String NBT_LEECH_CD = "AetherLeechTick";

    public static boolean isInscribableWeapon(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof SwordItem || item instanceof AxeItem || item instanceof TridentItem || item instanceof MiningToolItem;
    }

    public static String getInscriptionDisplay(String id) {
        return switch (id) {
            case "swift" -> "§e[轻灵铭文] §7命中获得短暂迅捷";
            case "ember" -> "§6[余烬铭文] §7命中点燃并附加 +1.5 灼烧伤";
            case "sunder" -> "§5[破甲铭文] §7对高护甲目标附加 +2.0 穿透魔法伤";
            case "leech" -> "§b[汲魂铭文] §7命中回复 0.5 颗心 (3秒冷却)";
            default -> "";
        };
    }

    public static void appendTooltip(ItemStack stack, List<Text> lines) {
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return;
        if (nbt.contains(NBT_INSCRIPTION)) {
            String disp = getInscriptionDisplay(nbt.getString(NBT_INSCRIPTION));
            if (!disp.isEmpty()) lines.add(Text.literal(disp));
        }
        int honed = nbt.getInt(NBT_HONED_HITS);
        if (honed > 0) {
            lines.add(Text.literal("§a[磨砺锋芒] §7剩余 " + honed + " 次攻击 (+1.5 锋利伤害)"));
        }
    }

    public static void registerEvents() {
        // 1. Anvil / Smithing Table single-slot inscription forging
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (hand != Hand.MAIN_HAND || !player.isSneaking()) return ActionResult.PASS;
            BlockState state = world.getBlockState(hit.getBlockPos());
            boolean isForge = state.isOf(Blocks.ANVIL) || state.isOf(Blocks.CHIPPED_ANVIL)
                    || state.isOf(Blocks.DAMAGED_ANVIL) || state.isOf(Blocks.SMITHING_TABLE);
            if (!isForge) return ActionResult.PASS;

            ItemStack main = player.getMainHandStack();
            ItemStack off = player.getOffHandStack();
            if (!isInscribableWeapon(main)) return ActionResult.PASS;

            String newId = null;
            if (off.isOf(AetherCoreMod.ARCANE_AMBER)) newId = "swift";
            else if (off.isOf(AetherCoreMod.CRIMSON_SHARD)) newId = "ember";
            else if (off.isOf(AetherCoreMod.VOIDGLASS_SHARD)) newId = "sunder";
            else if (off.isOf(AetherCoreMod.AETHER_SHARD)) newId = "leech";
            if (newId == null) return ActionResult.PASS;

            if (!world.isClient) {
                main.getOrCreateNbt().putString(NBT_INSCRIPTION, newId);
                if (!player.getAbilities().creativeMode) off.decrement(1);
                world.playSound(null, hit.getBlockPos(), SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 0.9f, 1.15f);
                if (world instanceof ServerWorld sw) {
                    sw.spawnParticles(ParticleTypes.ENCHANT, hit.getBlockPos().getX() + 0.5, hit.getBlockPos().getY() + 1.1, hit.getBlockPos().getZ() + 0.5, 22, 0.4, 0.4, 0.4, 0.2);
                }
                player.sendMessage(Text.literal("§6[铭文锤炼] §f武器已刻录唯一铭文：" + getInscriptionDisplay(newId)), false);
            }
            return ActionResult.SUCCESS;
        });

        // 2. Live combat effects for Inscriptions & Whetstone Honed Hits
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient || hand != Hand.MAIN_HAND || !(entity instanceof LivingEntity target)) {
                return ActionResult.PASS;
            }
            ItemStack stack = player.getMainHandStack();
            NbtCompound nbt = stack.getNbt();
            if (nbt == null) return ActionResult.PASS;

            if (nbt.contains(NBT_INSCRIPTION)) {
                String ins = nbt.getString(NBT_INSCRIPTION);
                switch (ins) {
                    case "swift" -> player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 50, 0, true, false));
                    case "ember" -> {
                        target.setOnFireFor(3);
                        target.damage(world.getDamageSources().onFire(), 1.5f);
                    }
                    case "sunder" -> {
                        if (target.getArmor() >= 6) {
                            target.damage(world.getDamageSources().magic(), 2.0f);
                        }
                    }
                    case "leech" -> {
                        long now = world.getTime();
                        long last = nbt.getLong(NBT_LEECH_CD);
                        if (now - last >= 60L && player.getHealth() < player.getMaxHealth()) {
                            player.heal(1.0f);
                            nbt.putLong(NBT_LEECH_CD, now);
                        }
                    }
                }
            }

            int honed = nbt.getInt(NBT_HONED_HITS);
            if (honed > 0) {
                nbt.putInt(NBT_HONED_HITS, honed - 1);
                target.damage(world.getDamageSources().playerAttack(player), 1.5f);
                if (honed == 1) {
                    player.sendMessage(Text.literal("§7[磨砺消退] 武器锋芒已耗尽，可用魔导磨刀石重新打磨。"), true);
                }
            }
            return ActionResult.PASS;
        });
    }
}
