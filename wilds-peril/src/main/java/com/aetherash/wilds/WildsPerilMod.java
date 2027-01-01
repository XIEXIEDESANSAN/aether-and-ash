package com.aetherash.wilds;

import com.aetherash.core.AetherCoreMod;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.entity.*;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.FoodComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class WildsPerilMod implements ModInitializer {
    public static final String MOD_ID = "wilds_peril";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final StatusEffect MIASMA = Registry.register(Registries.STATUS_EFFECT,
            new Identifier(MOD_ID, "miasma"), new WildsStatusEffect(StatusEffectCategory.HARMFUL, 0x4CA84A, 60, 1.0f, false));
    public static final StatusEffect BLEEDING = Registry.register(Registries.STATUS_EFFECT,
            new Identifier(MOD_ID, "bleeding"), new WildsStatusEffect(StatusEffectCategory.HARMFUL, 0xC4203A, 35, 1.5f, true));
    public static final StatusEffect THERMAL_STRESS = Registry.register(Registries.STATUS_EFFECT,
            new Identifier(MOD_ID, "thermal_stress"), new WildsStatusEffect(StatusEffectCategory.HARMFUL, 0xFFA43A, 50, 1.0f, false));

    public static final Item SHADOW_SINEW = reg("shadow_sinew", new Item(new FabricItemSettings()));
    public static final Item CINDER_CORE = reg("cinder_core", new Item(new FabricItemSettings()));
    public static final Item VENOMOUS_GLAND = reg("venomous_gland", new Item(new FabricItemSettings()));

    // Early-game Explorer Armor Set
    public static final Item EXPLORER_HOOD = reg("explorer_hood",
            new ArmorItem(WildsArmorMaterials.EXPLORER, ArmorItem.Type.HELMET, new FabricItemSettings()));
    public static final Item EXPLORER_TUNIC = reg("explorer_tunic",
            new ArmorItem(WildsArmorMaterials.EXPLORER, ArmorItem.Type.CHESTPLATE, new FabricItemSettings()));
    public static final Item EXPLORER_TROUSERS = reg("explorer_trousers",
            new ArmorItem(WildsArmorMaterials.EXPLORER, ArmorItem.Type.LEGGINGS, new FabricItemSettings()));
    public static BlockEntityType<FrontierBrazierBlock.FrontierBrazierBlockEntity> BRAZIER_BE;
    public static final Block FRONTIER_BRAZIER = regBlock("frontier_brazier",
            new FrontierBrazierBlock(FabricBlockSettings.create().strength(3.0f, 6.0f).requiresTool().nonOpaque().luminance(15).sounds(BlockSoundGroup.METAL)));
    public static final Item ASH_IRON_HELMET = reg("ash_iron_helmet", new ArmorItem(WildsArmorMaterials.ASH_IRON, ArmorItem.Type.HELMET, new FabricItemSettings()));
    public static final Item ASH_IRON_CHESTPLATE = reg("ash_iron_chestplate", new ArmorItem(WildsArmorMaterials.ASH_IRON, ArmorItem.Type.CHESTPLATE, new FabricItemSettings()));
    public static final Item ASH_IRON_LEGGINGS = reg("ash_iron_leggings", new ArmorItem(WildsArmorMaterials.ASH_IRON, ArmorItem.Type.LEGGINGS, new FabricItemSettings()));
    public static final Item ASH_IRON_BOOTS = reg("ash_iron_boots", new ArmorItem(WildsArmorMaterials.ASH_IRON, ArmorItem.Type.BOOTS, new FabricItemSettings()));
    public static final Item EXPLORER_BOOTS = reg("explorer_boots",
            new ArmorItem(WildsArmorMaterials.EXPLORER, ArmorItem.Type.BOOTS, new FabricItemSettings()));

    // Early-game Rations & Tonic
    public static final Item SPICED_JERKY = reg("spiced_jerky", new Item(new FabricItemSettings().food(
            new FoodComponent.Builder().hunger(7).saturationModifier(0.8f).meat()
                    .statusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 200, 0), 1.0f).build())));
    public static final Item AMBER_TONIC = reg("amber_tonic", new Item(new FabricItemSettings().maxCount(16)) {
        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient) {
                user.heal(6.0f);
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, 400, 0));
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 400, 0));
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.PLAYERS, 1.0f, 1.2f);
                if (!user.getAbilities().creativeMode) stack.decrement(1);
                user.getItemCooldownManager().set(this, 60);
            }
            return TypedActionResult.success(stack);
        }
    });

    public static final Item RESPIRATOR_HELMET = reg("respirator_helmet",
            new ArmorItem(WildsArmorMaterials.RESPIRATOR, ArmorItem.Type.HELMET, new FabricItemSettings()));
    public static final Item FROSTWEAVE_CLOAK = reg("frostweave_cloak",
            new ArmorItem(WildsArmorMaterials.FROSTWEAVE, ArmorItem.Type.CHESTPLATE, new FabricItemSettings()));

    public static final Item CINDERSTEEL_HELMET = reg("cindersteel_helmet",
            new ArmorItem(WildsArmorMaterials.CINDERSTEEL, ArmorItem.Type.HELMET, new FabricItemSettings()));
    public static final Item CINDERSTEEL_CHESTPLATE = reg("cindersteel_chestplate",
            new ArmorItem(WildsArmorMaterials.CINDERSTEEL, ArmorItem.Type.CHESTPLATE, new FabricItemSettings()));
    public static final Item CINDERSTEEL_LEGGINGS = reg("cindersteel_leggings",
            new ArmorItem(WildsArmorMaterials.CINDERSTEEL, ArmorItem.Type.LEGGINGS, new FabricItemSettings()));
    public static final Item CINDERSTEEL_BOOTS = reg("cindersteel_boots",
            new ArmorItem(WildsArmorMaterials.CINDERSTEEL, ArmorItem.Type.BOOTS, new FabricItemSettings()));

    public static final Item PURIFYING_TALISMAN = reg("purifying_talisman", new Item(new FabricItemSettings().maxCount(1)));
    public static final Item BLEED_BANDAGE = reg("bleed_bandage", new WildsConsumableItems.BleedBandageItem(new FabricItemSettings().maxCount(16)));
    public static final Item AETHER_FLASK = reg("aether_flask", new WildsConsumableItems.AetherFlaskItem(new FabricItemSettings().maxDamage(4)));

    public static final EntityType<WildsEntities.AshStalkerEntity> ASH_STALKER = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "ash_stalker"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, WildsEntities.AshStalkerEntity::new)
                    .dimensions(EntityDimensions.fixed(0.65f, 1.95f)).build());

    public static final EntityType<WildsEntities.CinderGolemEntity> CINDER_GOLEM = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "cinder_golem"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, WildsEntities.CinderGolemEntity::new)
                    .dimensions(EntityDimensions.fixed(0.95f, 2.35f)).fireImmune().build());

    public static final EntityType<WildsEntities.BlightWeaverEntity> BLIGHT_WEAVER = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "blight_weaver"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, WildsEntities.BlightWeaverEntity::new)
                    .dimensions(EntityDimensions.fixed(0.65f, 1.95f)).build());

    public static final EntityType<WildsExtraEntities.RustedAutomatonEntity> RUSTED_AUTOMATON = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "rusted_automaton"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, WildsExtraEntities.RustedAutomatonEntity::new)
                    .dimensions(EntityDimensions.fixed(0.85f, 2.2f)).build());
    public static final EntityType<WildsExtraEntities.VoidWispEntity> VOID_WISP = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "void_wisp"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, WildsExtraEntities.VoidWispEntity::new)
                    .dimensions(EntityDimensions.fixed(0.55f, 1.6f)).build());

    private static Block regBlock(String name, Block b) {
        Identifier id = new Identifier(MOD_ID, name);
        Registry.register(Registries.BLOCK, id, b);
        Registry.register(Registries.ITEM, id, new BlockItem(b, new FabricItemSettings()));
        return b;
    }

    private static Item reg(String name, Item item) {
        return Registry.register(Registries.ITEM, new Identifier(MOD_ID, name), item);
    }

    private static boolean hasTalisman(ServerPlayerEntity p) {
        for (int i = 0; i < p.getInventory().size(); i++) {
            if (p.getInventory().getStack(i).isOf(PURIFYING_TALISMAN)) return true;
        }
        return false;
    }

    private static boolean hasFullCindersteel(ServerPlayerEntity p) {
        return p.getEquippedStack(EquipmentSlot.HEAD).isOf(CINDERSTEEL_HELMET)
                && p.getEquippedStack(EquipmentSlot.CHEST).isOf(CINDERSTEEL_CHESTPLATE)
                && p.getEquippedStack(EquipmentSlot.LEGS).isOf(CINDERSTEEL_LEGGINGS)
                && p.getEquippedStack(EquipmentSlot.FEET).isOf(CINDERSTEEL_BOOTS);
    }

    private static boolean hasFullExplorer(ServerPlayerEntity p) {
        return p.getEquippedStack(EquipmentSlot.HEAD).isOf(EXPLORER_HOOD)
                && p.getEquippedStack(EquipmentSlot.CHEST).isOf(EXPLORER_TUNIC)
                && p.getEquippedStack(EquipmentSlot.LEGS).isOf(EXPLORER_TROUSERS)
                && p.getEquippedStack(EquipmentSlot.FEET).isOf(EXPLORER_BOOTS);
    }

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(ASH_STALKER, WildsEntities.AshStalkerEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(CINDER_GOLEM, WildsEntities.CinderGolemEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(BLIGHT_WEAVER, WildsEntities.BlightWeaverEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(RUSTED_AUTOMATON, WildsExtraEntities.RustedAutomatonEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(VOID_WISP, WildsExtraEntities.VoidWispEntity.createAttributes());
        BRAZIER_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "frontier_brazier"),
                FabricBlockEntityTypeBuilder.create(FrontierBrazierBlock.FrontierBrazierBlockEntity::new, FRONTIER_BRAZIER).build());
        SpawnRestriction.register(RUSTED_AUTOMATON, SpawnRestriction.Location.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, HostileEntity::canSpawnInDark);
        SpawnRestriction.register(VOID_WISP, SpawnRestriction.Location.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, HostileEntity::canSpawnInDark);
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), SpawnGroup.MONSTER, RUSTED_AUTOMATON, 16, 1, 2);
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), SpawnGroup.MONSTER, VOID_WISP, 18, 1, 2);

        SpawnRestriction.register(ASH_STALKER, SpawnRestriction.Location.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, HostileEntity::canSpawnInDark);
        SpawnRestriction.register(CINDER_GOLEM, SpawnRestriction.Location.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, HostileEntity::canSpawnInDark);
        SpawnRestriction.register(BLIGHT_WEAVER, SpawnRestriction.Location.ON_GROUND, Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, HostileEntity::canSpawnInDark);

        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), SpawnGroup.MONSTER, ASH_STALKER, 14, 1, 2);
        BiomeModifications.addSpawn(BiomeSelectors.foundInTheNether(), SpawnGroup.MONSTER, CINDER_GOLEM, 16, 1, 1);
        BiomeModifications.addSpawn(BiomeSelectors.includeByKey(BiomeKeys.SWAMP, BiomeKeys.MANGROVE_SWAMP, BiomeKeys.DARK_FOREST, BiomeKeys.DEEP_DARK),
                SpawnGroup.MONSTER, BLIGHT_WEAVER, 22, 1, 2);

        ItemGroupEvents.modifyEntriesEvent(AetherCoreMod.AETHER_TAB_KEY).register(entries -> {
            entries.add(EXPLORER_HOOD);
            entries.add(EXPLORER_TUNIC);
            entries.add(EXPLORER_TROUSERS);
            entries.add(EXPLORER_BOOTS);
            entries.add(ASH_IRON_HELMET);
            entries.add(ASH_IRON_CHESTPLATE);
            entries.add(ASH_IRON_LEGGINGS);
            entries.add(ASH_IRON_BOOTS);
            entries.add(FRONTIER_BRAZIER);
            entries.add(SPICED_JERKY);
            entries.add(AMBER_TONIC);
            entries.add(SHADOW_SINEW);
            entries.add(CINDER_CORE);
            entries.add(VENOMOUS_GLAND);
            entries.add(RESPIRATOR_HELMET);
            entries.add(FROSTWEAVE_CLOAK);
            entries.add(CINDERSTEEL_HELMET);
            entries.add(CINDERSTEEL_CHESTPLATE);
            entries.add(CINDERSTEEL_LEGGINGS);
            entries.add(CINDERSTEEL_BOOTS);
            entries.add(PURIFYING_TALISMAN);
            entries.add(BLEED_BANDAGE);
            entries.add(AETHER_FLASK);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 40 != 0) return;
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (p.isCreative() || p.isSpectator()) continue;

                if (p.getEquippedStack(EquipmentSlot.HEAD).isOf(ASH_IRON_HELMET) && p.getEquippedStack(EquipmentSlot.CHEST).isOf(ASH_IRON_CHESTPLATE) && p.getEquippedStack(EquipmentSlot.LEGS).isOf(ASH_IRON_LEGGINGS) && p.getEquippedStack(EquipmentSlot.FEET).isOf(ASH_IRON_BOOTS)) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 80, 0, true, false));
                }
                if (hasFullExplorer(p)) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 80, 0, true, false));
                }

                boolean fullCinder = hasFullCindersteel(p);
                if (fullCinder) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 80, 0, true, false));
                }

                boolean talisman = hasTalisman(p);
                if (talisman) {
                    p.removeStatusEffect(MIASMA);
                    p.removeStatusEffect(StatusEffects.POISON);
                }

                boolean hasRespirator = p.getEquippedStack(EquipmentSlot.HEAD).isOf(RESPIRATOR_HELMET);
                boolean inSwamp = p.getWorld().getBiome(p.getBlockPos()).matchesKey(BiomeKeys.SWAMP)
                        || p.getWorld().getBiome(p.getBlockPos()).matchesKey(BiomeKeys.MANGROVE_SWAMP);
                if (!hasRespirator && !talisman && (p.getY() < -16 || inSwamp)) {
                    p.addStatusEffect(new StatusEffectInstance(MIASMA, 90, 0, true, true));
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 90, 0, true, false));
                }

                boolean hasThermalProt = fullCinder || p.getEquippedStack(EquipmentSlot.CHEST).isOf(FROSTWEAVE_CLOAK);
                boolean inNether = p.getWorld().getRegistryKey() == World.NETHER;
                float temp = p.getWorld().getBiome(p.getBlockPos()).value().getTemperature();
                if (!hasThermalProt && (inNether || temp <= 0.0f)) {
                    p.addStatusEffect(new StatusEffectInstance(THERMAL_STRESS, 90, 0, true, true));
                }
            }
        });

        LOGGER.info("[Wilds & Peril v4.0] Initialized successfully.");
    }
}
