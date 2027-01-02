package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import com.aetherash.wilds.WildsPerilMod;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.entity.*;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.PlacedFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RelicRuinMod implements ModInitializer {
    public static final String MOD_ID = "relic_ruin";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final Block RUIN_STONE_BRICKS = regBlock("ruin_stone_bricks",
            new Block(FabricBlockSettings.create().strength(4.0f, 9.0f).requiresTool().sounds(BlockSoundGroup.STONE)));
    public static final Block BOSS_SUMMON_ALTAR = regBlock("boss_summon_altar",
            new BossSummonAltarBlock(FabricBlockSettings.create().strength(50.0f, 1200.0f).requiresTool().nonOpaque().luminance(9).sounds(BlockSoundGroup.STONE)));

    public static final Block ASHEN_KNIGHT_TROPHY = regBlock("ashen_knight_trophy",
            new BossTrophyBlock(FabricBlockSettings.create().strength(2.5f).nonOpaque().luminance(8).sounds(BlockSoundGroup.METAL),
                    "荒野焦炎骑士战利品雕像", SoundEvents.ENTITY_BLAZE_SHOOT, ParticleTypes.FLAME));
    public static final Block CINDER_WARDEN_TROPHY = regBlock("cinder_warden_trophy",
            new BossTrophyBlock(FabricBlockSettings.create().strength(3.0f).nonOpaque().luminance(10).sounds(BlockSoundGroup.METAL),
                    "余烬典狱长战利品雕像", SoundEvents.ENTITY_WITHER_SPAWN, ParticleTypes.LAVA));
    public static final Block TEMP_SCAFFOLD = regBlock("temp_scaffold",
            new TempScaffoldBlock(FabricBlockSettings.create().strength(0.5f, 0.5f).nonOpaque().sounds(BlockSoundGroup.SCAFFOLDING)));
    public static final Block SOVEREIGN_TROPHY = regBlock("sovereign_trophy",
            new BossTrophyBlock(FabricBlockSettings.create().strength(3.5f).nonOpaque().luminance(12).sounds(BlockSoundGroup.AMETHYST_BLOCK),
                    "灰烬苍穹主宰战利品雕像", SoundEvents.ENTITY_ENDER_DRAGON_GROWL, ParticleTypes.PORTAL));

    public static final Item CINDER_HEART = regItem("cinder_heart", new Item(new FabricItemSettings().maxCount(4)));
    public static final Item WARDEN_CORE = regItem("warden_core", new Item(new FabricItemSettings().maxCount(16)));
    public static final Item AETHER_CROWN = regItem("aether_crown", new Item(new FabricItemSettings().maxCount(4)));
    public static final Item FRONTIER_RIFT_KEY = regItem("frontier_rift_key", new FrontierItems.FrontierRiftKeyItem(new FabricItemSettings().maxCount(1)));
    public static final Item FRONTIER_WAR_MAP = regItem("frontier_war_map", new FrontierItems.FrontierWarMapItem(new FabricItemSettings().maxCount(1)));
    public static final Item SOVEREIGN_HEART = regItem("sovereign_heart", new Item(new FabricItemSettings().maxCount(16)));
    public static final Item AETHERBLADE = regItem("aetherblade", new RelicItems.AetherbladeItem(new FabricItemSettings().fireproof()));
    public static final Item SOVEREIGN_AEGIS = regItem("sovereign_aegis", new RelicItems.SovereignAegisItem(new FabricItemSettings().maxCount(1).fireproof()));
    public static final Item ASHEN_GREATSWORD = regItem("ashen_greatsword", new AshenGreatswordItem(new FabricItemSettings().fireproof()));

    public static final Item AETHERIUM_HELMET = regItem("aetherium_helmet",
            new ArmorItem(RelicItems.AetheriumArmorMaterial.INSTANCE, ArmorItem.Type.HELMET, new FabricItemSettings().fireproof()));
    public static final Item AETHERIUM_CHESTPLATE = regItem("aetherium_chestplate",
            new ArmorItem(RelicItems.AetheriumArmorMaterial.INSTANCE, ArmorItem.Type.CHESTPLATE, new FabricItemSettings().fireproof()));
    public static final Item AETHERIUM_LEGGINGS = regItem("aetherium_leggings",
            new ArmorItem(RelicItems.AetheriumArmorMaterial.INSTANCE, ArmorItem.Type.LEGGINGS, new FabricItemSettings().fireproof()));
    public static final Item AETHERIUM_BOOTS = regItem("aetherium_boots",
            new ArmorItem(RelicItems.AetheriumArmorMaterial.INSTANCE, ArmorItem.Type.BOOTS, new FabricItemSettings().fireproof()));

    // Bosses
    public static final EntityType<RelicBossEntities.CinderWardenEntity> CINDER_WARDEN = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "cinder_warden"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, RelicBossEntities.CinderWardenEntity::new)
                    .dimensions(EntityDimensions.fixed(1.1f, 2.7f)).fireImmune().build());

    public static final EntityType<RelicBossEntities.SovereignEntity> SOVEREIGN = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "sovereign_ash_aether"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, RelicBossEntities.SovereignEntity::new)
                    .dimensions(EntityDimensions.fixed(1.15f, 2.9f)).fireImmune().build());

    public static final EntityType<AshenKnightEntity> ASHEN_KNIGHT = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "ashen_knight"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, AshenKnightEntity::new)
                    .dimensions(EntityDimensions.fixed(0.85f, 2.3f)).fireImmune().build());

    // 3 Friendly Interactive NPCs
    public static final EntityType<FrontierNpcEntities.WanderingArtificerEntity> WANDERING_ARTIFICER = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "wandering_artificer"),
            FabricEntityTypeBuilder.create(SpawnGroup.CREATURE, FrontierNpcEntities.WanderingArtificerEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6f, 1.95f)).build());

    public static final EntityType<FrontierNpcEntities.FrontierRangerEntity> FRONTIER_RANGER = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "frontier_ranger"),
            FabricEntityTypeBuilder.create(SpawnGroup.CREATURE, FrontierNpcEntities.FrontierRangerEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6f, 1.95f)).build());

    public static final EntityType<FrontierNpcEntities.ArcaneScholarEntity> ARCANE_SCHOLAR = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "arcane_scholar"),
            FabricEntityTypeBuilder.create(SpawnGroup.CREATURE, FrontierNpcEntities.ArcaneScholarEntity::new)
                    .dimensions(EntityDimensions.fixed(0.6f, 1.95f)).build());

    // 4 Racial Evolving Tactical Squad Entities
    public static final EntityType<TacticalSquadEntity.FrontierVanguardEntity> FRONTIER_VANGUARD = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "frontier_vanguard"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, TacticalSquadEntity.FrontierVanguardEntity::new)
                    .dimensions(EntityDimensions.fixed(0.7f, 1.95f)).build());
    public static final EntityType<TacticalSquadEntity.DeepforgeDwarfEntity> DEEPFORGE_VANGUARD = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "deepforge_vanguard"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, TacticalSquadEntity.DeepforgeDwarfEntity::new)
                    .dimensions(EntityDimensions.fixed(0.75f, 1.75f)).build());
    public static final EntityType<TacticalSquadEntity.StarwoodElfEntity> STARWOOD_RANGER = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "starwood_ranger"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, TacticalSquadEntity.StarwoodElfEntity::new)
                    .dimensions(EntityDimensions.fixed(0.65f, 1.95f)).build());
    public static final EntityType<TacticalSquadEntity.AshRaiderEntity> ASH_RAIDER = Registry.register(
            Registries.ENTITY_TYPE, new Identifier(MOD_ID, "ash_raider"),
            FabricEntityTypeBuilder.create(SpawnGroup.MONSTER, TacticalSquadEntity.AshRaiderEntity::new)
                    .dimensions(EntityDimensions.fixed(0.7f, 1.95f)).build());

    public static final Feature<DefaultFeatureConfig> RUIN_FEATURE = Registry.register(
            Registries.FEATURE, new Identifier(MOD_ID, "ruin_structure"), new RuinStructureFeature());
    public static final Feature<DefaultFeatureConfig> NETHER_WATCHTOWER_FEATURE = Registry.register(
            Registries.FEATURE, new Identifier(MOD_ID, "nether_watchtower"), new DimensionRuinFeatures.NetherWatchtowerFeature());
    public static final Feature<DefaultFeatureConfig> END_OBELISK_FEATURE = Registry.register(
            Registries.FEATURE, new Identifier(MOD_ID, "end_void_obelisk"), new DimensionRuinFeatures.EndVoidObeliskFeature());
    public static final Feature<DefaultFeatureConfig> AETHER_CAVERN_FEATURE = Registry.register(
            Registries.FEATURE, new Identifier(MOD_ID, "aether_crystal_cavern"), new DimensionRuinFeatures.AetherCrystalCavernFeature());
    public static final Feature<DefaultFeatureConfig> ASHEN_MINE_FEATURE = Registry.register(
            Registries.FEATURE, new Identifier(MOD_ID, "ashen_mine_vault"), new DimensionRuinFeatures.AshenMineVaultFeature());
    public static final RegistryKey<PlacedFeature> RUIN_PLACED_KEY = RegistryKey.of(
            RegistryKeys.PLACED_FEATURE, new Identifier(MOD_ID, "ruin_structure"));
    public static final RegistryKey<PlacedFeature> NETHER_WATCHTOWER_PLACED_KEY = RegistryKey.of(
            RegistryKeys.PLACED_FEATURE, new Identifier(MOD_ID, "nether_watchtower"));
    public static final RegistryKey<PlacedFeature> END_OBELISK_PLACED_KEY = RegistryKey.of(
            RegistryKeys.PLACED_FEATURE, new Identifier(MOD_ID, "end_void_obelisk"));
    public static final RegistryKey<PlacedFeature> AETHER_CAVERN_PLACED_KEY = RegistryKey.of(
            RegistryKeys.PLACED_FEATURE, new Identifier(MOD_ID, "aether_crystal_cavern"));
    public static final RegistryKey<PlacedFeature> ASHEN_MINE_PLACED_KEY = RegistryKey.of(
            RegistryKeys.PLACED_FEATURE, new Identifier(MOD_ID, "ashen_mine_vault"));

    private static Block regBlock(String name, Block b) {
        Identifier id = new Identifier(MOD_ID, name);
        Registry.register(Registries.BLOCK, id, b);
        Registry.register(Registries.ITEM, id, new BlockItem(b, new FabricItemSettings()));
        return b;
    }

    private static Item regItem(String name, Item item) {
        return Registry.register(Registries.ITEM, new Identifier(MOD_ID, name), item);
    }

    @Override
    public void onInitialize() {
        FabricDefaultAttributeRegistry.register(CINDER_WARDEN, RelicBossEntities.CinderWardenEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(SOVEREIGN, RelicBossEntities.SovereignEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(ASHEN_KNIGHT, AshenKnightEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(WANDERING_ARTIFICER, FrontierNpcEntities.BaseFrontierNpc.createNpcAttributes());
        FabricDefaultAttributeRegistry.register(FRONTIER_RANGER, FrontierNpcEntities.BaseFrontierNpc.createNpcAttributes());
        FabricDefaultAttributeRegistry.register(ARCANE_SCHOLAR, FrontierNpcEntities.BaseFrontierNpc.createNpcAttributes());
        FabricDefaultAttributeRegistry.register(FRONTIER_VANGUARD, TacticalSquadEntity.createSquadAttributes());
        FabricDefaultAttributeRegistry.register(DEEPFORGE_VANGUARD, TacticalSquadEntity.createSquadAttributes());
        FabricDefaultAttributeRegistry.register(STARWOOD_RANGER, TacticalSquadEntity.createSquadAttributes());
        FabricDefaultAttributeRegistry.register(ASH_RAIDER, TacticalSquadEntity.createSquadAttributes());

        BiomeModifications.addFeature(
                BiomeSelectors.foundInOverworld(),
                GenerationStep.Feature.SURFACE_STRUCTURES,
                RUIN_PLACED_KEY
        );

        ItemGroupEvents.modifyEntriesEvent(AetherCoreMod.AETHER_TAB_KEY).register(entries -> {
            entries.add(RUIN_STONE_BRICKS);
            entries.add(BOSS_SUMMON_ALTAR);
            entries.add(ASHEN_KNIGHT_TROPHY);
            entries.add(CINDER_WARDEN_TROPHY);
            entries.add(SOVEREIGN_TROPHY);
            entries.add(FRONTIER_RIFT_KEY);
            entries.add(FRONTIER_WAR_MAP);
            entries.add(CINDER_HEART);
            entries.add(WARDEN_CORE);
            entries.add(AETHER_CROWN);
            entries.add(SOVEREIGN_HEART);
            entries.add(ASHEN_GREATSWORD);
            entries.add(AETHERBLADE);
            entries.add(SOVEREIGN_AEGIS);
            entries.add(AETHERIUM_HELMET);
            entries.add(AETHERIUM_CHESTPLATE);
            entries.add(AETHERIUM_LEGGINGS);
            entries.add(AETHERIUM_BOOTS);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 40 != 0) return;
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (p.getEquippedStack(EquipmentSlot.HEAD).isOf(AETHERIUM_HELMET)
                        && p.getEquippedStack(EquipmentSlot.CHEST).isOf(AETHERIUM_CHESTPLATE)
                        && p.getEquippedStack(EquipmentSlot.LEGS).isOf(AETHERIUM_LEGGINGS)
                        && p.getEquippedStack(EquipmentSlot.FEET).isOf(AETHERIUM_BOOTS)) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 80, 0, true, false));
                    p.removeStatusEffect(WildsPerilMod.MIASMA);
                    p.removeStatusEffect(WildsPerilMod.THERMAL_STRESS);
                }
            }
        });

        AetherCoreMod.IS_IN_BOSS_DOMAIN = BossArenaManager::isInsideActiveArena;
        BossArenaManager.registerEvents();
        VillageFortifier.registerEvents();
        FrontierDimensionManager.registerEvents();
        FrontierEncounterManager.registerEvents();
        FrontierCommands.register();
        LOGGER.info("[Relic & Ruin v7.2.0] Initialized successfully (4-Faction Ashen Frontier + 5-Tier Diplomacy + Stronghold Queue + Frontline Encounter).");
    }
}
