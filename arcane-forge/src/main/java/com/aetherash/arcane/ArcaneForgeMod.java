package com.aetherash.arcane;

import com.aetherash.core.AetherCoreMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ArcaneForgeMod implements ModInitializer {
    public static final String MOD_ID = "arcane_forge";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final Block RUNIC_ALTAR = regBlock("runic_altar",
            new RunicAltarBlock(FabricBlockSettings.create().strength(12.0f, 30.0f).requiresTool().nonOpaque().luminance(8).sounds(BlockSoundGroup.STONE)));
    public static final Block ARCANE_PEDESTAL = regBlock("arcane_pedestal",
            new ArcanePedestalBlock(FabricBlockSettings.create().strength(10.0f, 25.0f).requiresTool().nonOpaque().luminance(4).sounds(BlockSoundGroup.STONE)));

    public static final BlockEntityType<RunicAltarBlockEntity> ALTAR_BE = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "runic_altar"),
            FabricBlockEntityTypeBuilder.create(RunicAltarBlockEntity::new, RUNIC_ALTAR).build());
    public static final BlockEntityType<ArcanePedestalBlockEntity> PEDESTAL_BE = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "arcane_pedestal"),
            FabricBlockEntityTypeBuilder.create(ArcanePedestalBlockEntity::new, ARCANE_PEDESTAL).build());

    public static final Item ARCANE_WAND = regItem("arcane_wand", new ArcaneSpellItems.ArcaneWandItem(new FabricItemSettings().maxCount(1)));
    public static final Item GRAVITY_STAFF = regItem("gravity_staff", new ArcaneSpellItems.GravityStaffItem(new FabricItemSettings().maxCount(1)));
    public static final Item CHRONOS_BLINK_RELIC = regItem("chronos_blink_relic", new ArcaneSpellItems.ChronosBlinkRelicItem(new FabricItemSettings().maxCount(1)));
    public static final Item AEGIS_WARD_TOTEM = regItem("aegis_ward_totem", new ArcaneSpellItems.AegisWardTotemItem(new FabricItemSettings().maxCount(1)));
    public static final Item STORM_CALLER_STAFF = regItem("storm_caller_staff", new StormCallerStaffItem(new FabricItemSettings().maxDamage(256)));
    public static final Item EMBER_LANCE_GRIMOIRE = regItem("ember_lance_grimoire", new ArcaneSpellItems.EmberLanceGrimoireItem(new FabricItemSettings().maxCount(1)));
    public static final Item RUNIC_CATALYST = regItem("runic_catalyst", new Item(new FabricItemSettings()));
    public static final Item AETHER_FOCUS = regItem("aether_focus", new Item(new FabricItemSettings()));

    // v6.4.0 Modular Noita-style Wands (2 / 3 / 4 slots)
    public static final Item IRONWOOD_WAND = regItem("ironwood_wand", new ModularWandItem(2, 0.90f, 1.05f, 4.0f, 22, new FabricItemSettings().maxDamage(220)));
    public static final Item ASH_IRON_WAND = regItem("ash_iron_wand", new ModularWandItem(3, 0.80f, 1.15f, 2.0f, 18, new FabricItemSettings().maxDamage(420)));
    public static final Item AETHER_ARCHWAND = regItem("aether_archwand", new ModularWandItem(4, 0.70f, 1.28f, 0.8f, 15, new FabricItemSettings().maxDamage(850)));

    // v6.4.0 Decipherable Spell Scrolls (6 tactical medieval spells)
    public static final Item SCROLL_LUMOS_ORB = regItem("scroll_lumos_orb", new SpellScrollItem("lumos_orb", new FabricItemSettings().maxCount(1)));
    public static final Item SCROLL_FROST_BIND = regItem("scroll_frost_bind", new SpellScrollItem("frost_bind", new FabricItemSettings().maxCount(1)));
    public static final Item SCROLL_EMBER_BOLT = regItem("scroll_ember_bolt", new SpellScrollItem("ember_bolt", new FabricItemSettings().maxCount(1)));
    public static final Item SCROLL_AEGIS_PULSE = regItem("scroll_aegis_pulse", new SpellScrollItem("aegis_pulse", new FabricItemSettings().maxCount(1)));
    public static final Item SCROLL_PURIFY_WAVE = regItem("scroll_purify_wave", new SpellScrollItem("purify_wave", new FabricItemSettings().maxCount(1)));
    public static final Item SCROLL_PHASE_STEP = regItem("scroll_phase_step", new SpellScrollItem("phase_step", new FabricItemSettings().maxCount(1)));

    // v6.4.0 Wand Modifiers (Noita-style sequence modifiers, 1-layer trigger cap)
    public static final Item MOD_DOUBLE_CAST = regItem("mod_double_cast", new SpellModifierItem("mod_double_cast", new FabricItemSettings().maxCount(16)));
    public static final Item MOD_SWIFT_BOLT = regItem("mod_swift_bolt", new SpellModifierItem("mod_swift_bolt", new FabricItemSettings().maxCount(16)));
    public static final Item MOD_EMBER_TRIGGER = regItem("mod_ember_trigger", new SpellModifierItem("mod_ember_trigger", new FabricItemSettings().maxCount(16)));

    public static final Enchantment SOUL_SIPHON = Registry.register(Registries.ENCHANTMENT,
            new Identifier(MOD_ID, "soul_siphon"), new ArcaneEnchantments.SoulSiphonEnchantment());
    public static final Enchantment ARMOR_PIERCER = Registry.register(Registries.ENCHANTMENT,
            new Identifier(MOD_ID, "armor_piercer"), new ArcaneEnchantments.ArmorPiercerEnchantment());
    public static final Enchantment AETHER_GUARD = Registry.register(Registries.ENCHANTMENT,
            new Identifier(MOD_ID, "aether_guard"), new ArcaneEnchantments.AetherGuardEnchantment());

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
        ItemGroupEvents.modifyEntriesEvent(AetherCoreMod.AETHER_TAB_KEY).register(entries -> {
            entries.add(RUNIC_ALTAR);
            entries.add(ARCANE_PEDESTAL);
            entries.add(ARCANE_WAND);
            entries.add(RUNIC_CATALYST);
            entries.add(AETHER_FOCUS);
            entries.add(CHRONOS_BLINK_RELIC);
            entries.add(GRAVITY_STAFF);
            entries.add(AEGIS_WARD_TOTEM);
            entries.add(EMBER_LANCE_GRIMOIRE);
            entries.add(STORM_CALLER_STAFF);
            entries.add(IRONWOOD_WAND);
            entries.add(ASH_IRON_WAND);
            entries.add(AETHER_ARCHWAND);
            entries.add(SCROLL_LUMOS_ORB);
            entries.add(SCROLL_FROST_BIND);
            entries.add(SCROLL_EMBER_BOLT);
            entries.add(SCROLL_AEGIS_PULSE);
            entries.add(SCROLL_PURIFY_WAVE);
            entries.add(SCROLL_PHASE_STEP);
            entries.add(MOD_DOUBLE_CAST);
            entries.add(MOD_SWIFT_BOLT);
            entries.add(MOD_EMBER_TRIGGER);
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!entity.getWorld().isClient && source.getAttacker() instanceof PlayerEntity killer) {
                int lvl = EnchantmentHelper.getLevel(SOUL_SIPHON, killer.getMainHandStack());
                if (lvl > 0) {
                    killer.heal(lvl * 1.5f);
                }
            }
        });

        ArcaneNetworking.registerServerReceivers();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 10 != 0) return;
            ArcaneManaState mana = ArcaneManaState.get(server.getOverworld());
            for (ServerPlayerEntity sp : server.getPlayerManager().getPlayerList()) {
                mana.tickRegen(sp, server.getTicks());
            }
        });

        LOGGER.info("[Arcane Forge v6.4] Initialized successfully.");
    }
}
