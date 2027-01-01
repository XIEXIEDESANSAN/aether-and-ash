package com.aetherash.wilds;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ArmorMaterial;
import net.minecraft.item.Items;
import net.minecraft.recipe.Ingredient;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

import java.util.function.Supplier;

public enum WildsArmorMaterials implements ArmorMaterial {
    EXPLORER("wilds_peril:explorer", 14, new int[]{2, 4, 5, 2}, 15, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 0.5F, 0.0F,
            () -> Ingredient.ofItems(AetherCoreMod.HARDENED_LEATHER)),
    ASH_IRON("wilds_peril:ash_iron", 20, new int[]{2, 5, 6, 2}, 13, SoundEvents.ITEM_ARMOR_EQUIP_IRON, 1.0F, 0.05F,
            () -> Ingredient.ofItems(AetherCoreMod.ASH_IRON_INGOT)),
    RESPIRATOR("wilds_peril:respirator", 16, new int[]{2, 4, 5, 2}, 12, SoundEvents.ITEM_ARMOR_EQUIP_IRON, 0.5F, 0.0F,
            () -> Ingredient.ofItems(AetherCoreMod.RUNIC_BRASS_INGOT)),
    FROSTWEAVE("wilds_peril:frostweave", 18, new int[]{2, 5, 6, 2}, 14, SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 0.5F, 0.0F,
            () -> Ingredient.ofItems(Items.LEATHER)),
    CINDERSTEEL("wilds_peril:cindersteel", 28, new int[]{3, 5, 7, 3}, 14, SoundEvents.ITEM_ARMOR_EQUIP_NETHERITE, 1.5F, 0.08F,
            () -> Ingredient.ofItems(AetherCoreMod.CINDERSTEEL_INGOT));

    private static final int[] BASE_DURABILITY = new int[]{13, 15, 16, 11};
    private final String name;
    private final int durabilityMultiplier;
    private final int[] protectionAmounts;
    private final int enchantability;
    private final SoundEvent equipSound;
    private final float toughness;
    private final float knockbackResistance;
    private final Supplier<Ingredient> repairIngredient;

    WildsArmorMaterials(String name, int durabilityMultiplier, int[] protectionAmounts, int enchantability,
                        SoundEvent equipSound, float toughness, float knockbackResistance, Supplier<Ingredient> repairIngredient) {
        this.name = name;
        this.durabilityMultiplier = durabilityMultiplier;
        this.protectionAmounts = protectionAmounts;
        this.enchantability = enchantability;
        this.equipSound = equipSound;
        this.toughness = toughness;
        this.knockbackResistance = knockbackResistance;
        this.repairIngredient = repairIngredient;
    }

    @Override public int getDurability(ArmorItem.Type type) { return BASE_DURABILITY[type.getEquipmentSlot().getEntitySlotId()] * durabilityMultiplier; }
    @Override public int getProtection(ArmorItem.Type type) { return protectionAmounts[type.getEquipmentSlot().getEntitySlotId()]; }
    @Override public int getEnchantability() { return enchantability; }
    @Override public SoundEvent getEquipSound() { return equipSound; }
    @Override public Ingredient getRepairIngredient() { return repairIngredient.get(); }
    @Override public String getName() { return name; }
    @Override public float getToughness() { return toughness; }
    @Override public float getKnockbackResistance() { return knockbackResistance; }
}
