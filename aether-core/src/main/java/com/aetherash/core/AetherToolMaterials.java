package com.aetherash.core;

import net.minecraft.item.ToolMaterial;
import net.minecraft.recipe.Ingredient;

import java.util.function.Supplier;

public enum AetherToolMaterials implements ToolMaterial {
    TEMPERED_COPPER(2, 320, 6.5F, 2.5F, 14, () -> Ingredient.ofItems(AetherCoreMod.TEMPERED_COPPER_INGOT)),
    ASH_IRON(2, 420, 6.8F, 2.8F, 12, () -> Ingredient.ofItems(AetherCoreMod.ASH_IRON_INGOT)),
    AMBER(3, 620, 7.2F, 3.2F, 18, () -> Ingredient.ofItems(AetherCoreMod.ARCANE_AMBER)),
    CINDERSTEEL(3, 780, 7.5F, 3.5F, 14, () -> Ingredient.ofItems(AetherCoreMod.CINDERSTEEL_INGOT)),
    AETHERIUM(4, 2150, 10.0F, 5.0F, 20, () -> Ingredient.ofItems(AetherCoreMod.AETHERIUM_INGOT));

    private final int miningLevel;
    private final int itemDurability;
    private final float miningSpeed;
    private final float attackDamage;
    private final int enchantability;
    private final Supplier<Ingredient> repairIngredient;

    AetherToolMaterials(int miningLevel, int itemDurability, float miningSpeed, float attackDamage, int enchantability, Supplier<Ingredient> repairIngredient) {
        this.miningLevel = miningLevel;
        this.itemDurability = itemDurability;
        this.miningSpeed = miningSpeed;
        this.attackDamage = attackDamage;
        this.enchantability = enchantability;
        this.repairIngredient = repairIngredient;
    }

    @Override public int getDurability() { return itemDurability; }
    @Override public float getMiningSpeedMultiplier() { return miningSpeed; }
    @Override public float getAttackDamage() { return attackDamage; }
    @Override public int getMiningLevel() { return miningLevel; }
    @Override public int getEnchantability() { return enchantability; }
    @Override public Ingredient getRepairIngredient() { return repairIngredient.get(); }
}
