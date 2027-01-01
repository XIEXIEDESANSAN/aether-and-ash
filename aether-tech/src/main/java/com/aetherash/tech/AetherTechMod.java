package com.aetherash.tech;

import com.aetherash.core.AetherCoreMod;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AetherTechMod implements ModInitializer {
    public static final String MOD_ID = "aether_tech";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final ScreenHandlerType<TechMachineScreenHandler> MACHINE_SCREEN_HANDLER = Registry.register(
            Registries.SCREEN_HANDLER, new Identifier(MOD_ID, "machine_terminal"),
            new ScreenHandlerType<>(TechMachineScreenHandler::new, FeatureFlags.VANILLA_FEATURES));

    public static BlockEntityType<TechMachineBlockEntity> DYNAMO_BE;
    public static BlockEntityType<TechMachineBlockEntity> CRUSHER_BE;
    public static BlockEntityType<TechMachineBlockEntity> SMELTER_BE;
    public static BlockEntityType<AetherTurretBlock.AetherTurretBlockEntity> TURRET_BE;
    public static BlockEntityType<AetherXpObeliskBlock.XpObeliskBlockEntity> XP_OBELISK_BE;
    public static BlockEntityType<AetherMagnetPedestalBlock.MagnetPedestalBlockEntity> MAGNET_BE;
    public static BlockEntityType<AetherItemConduitBlock.ItemConduitBlockEntity> ITEM_CONDUIT_BE;
    public static BlockEntityType<AetherHarvesterBlock.HarvesterBlockEntity> HARVESTER_BE;
    public static BlockEntityType<MedievalKineticBlock.KineticBlockEntity> KINETIC_BE;
    public static BlockEntityType<WaystoneSignpostBlock.SignpostBlockEntity> SIGNPOST_BE;

    public static final Block KINETIC_WATERWHEEL = regBlock("kinetic_waterwheel",
            new MedievalKineticBlock(true, FabricBlockSettings.create().strength(3.0f, 6.0f).sounds(BlockSoundGroup.WOOD)));
    public static final Block WINDMILL_SAIL = regBlock("windmill_sail",
            new MedievalKineticBlock(false, FabricBlockSettings.create().strength(3.0f, 6.0f).sounds(BlockSoundGroup.WOOD)));
    public static final Block FRONTIER_MAILBOX = regBlock("frontier_mailbox",
            new FrontierMailboxBlock(FabricBlockSettings.create().strength(2.5f, 5.0f).nonOpaque().sounds(BlockSoundGroup.WOOD)));
    public static final Block WAYSTONE_SIGNPOST = regBlock("waystone_signpost",
            new WaystoneSignpostBlock(FabricBlockSettings.create().strength(2.0f, 4.0f).nonOpaque().sounds(BlockSoundGroup.WOOD)));

    public static final Block AETHER_DYNAMO = regBlock("aether_dynamo",
            new TechMachineBlock(FabricBlockSettings.create().strength(4.5f, 8.0f).requiresTool().luminance(6).sounds(BlockSoundGroup.METAL),
                    TechMachineBlockEntity::createDynamo, () -> DYNAMO_BE));
    public static final Block ARCANE_CRUSHER = regBlock("arcane_crusher",
            new TechMachineBlock(FabricBlockSettings.create().strength(4.5f, 8.0f).requiresTool().sounds(BlockSoundGroup.METAL),
                    TechMachineBlockEntity::createCrusher, () -> CRUSHER_BE));
    public static final Block ALLOY_SMELTER = regBlock("alloy_smelter",
            new TechMachineBlock(FabricBlockSettings.create().strength(5.0f, 9.0f).requiresTool().luminance(6).sounds(BlockSoundGroup.METAL),
                    TechMachineBlockEntity::createSmelter, () -> SMELTER_BE));
    public static final Block AETHER_TURRET = regBlock("aether_turret",
            new AetherTurretBlock(FabricBlockSettings.create().strength(5.0f, 10.0f).requiresTool().nonOpaque().luminance(5).sounds(BlockSoundGroup.METAL)));
    public static final Block REPAIR_PEDESTAL = regBlock("repair_pedestal",
            new RepairPedestalBlock(FabricBlockSettings.create().strength(4.0f, 8.0f).requiresTool().luminance(5).sounds(BlockSoundGroup.METAL)));
    public static final Block AETHER_XP_OBELISK = regBlock("aether_xp_obelisk",
            new AetherXpObeliskBlock(FabricBlockSettings.create().strength(4.5f, 10.0f).requiresTool().nonOpaque().luminance(7).sounds(BlockSoundGroup.STONE)));
    public static final Block AETHER_MAGNET_PEDESTAL = regBlock("aether_magnet_pedestal",
            new AetherMagnetPedestalBlock(FabricBlockSettings.create().strength(4.0f, 8.0f).requiresTool().nonOpaque().luminance(6).sounds(BlockSoundGroup.METAL)));
    public static final Block AETHER_CONDUIT = regBlock("aether_conduit",
            new Block(FabricBlockSettings.create().strength(2.0f, 4.0f).requiresTool().nonOpaque().sounds(BlockSoundGroup.METAL)));
    public static final Block AETHER_ITEM_CONDUIT = regBlock("aether_item_conduit",
            new AetherItemConduitBlock(FabricBlockSettings.create().strength(2.5f, 5.0f).requiresTool().nonOpaque().sounds(BlockSoundGroup.METAL)));
    public static final Block AETHER_HARVESTER = regBlock("aether_harvester",
            new AetherHarvesterBlock(FabricBlockSettings.create().strength(4.0f, 8.0f).requiresTool().nonOpaque().luminance(5).sounds(BlockSoundGroup.METAL)));

    public static final Item CRUSHED_IRON = regItem("crushed_iron", new Item(new FabricItemSettings()));
    public static final Item CRUSHED_GOLD = regItem("crushed_gold", new Item(new FabricItemSettings()));
    public static final Item CRUSHED_COPPER = regItem("crushed_copper", new Item(new FabricItemSettings()));
    public static final Item CRUSHED_AETHERIUM = regItem("crushed_aetherium", new Item(new FabricItemSettings()));
    public static final Item TECH_FRAME = regItem("tech_frame", new Item(new FabricItemSettings()));
    public static final Item ARCANE_COIL = regItem("arcane_coil", new Item(new FabricItemSettings()));
    public static final Item GRAPPLING_HOOK = regItem("grappling_hook", new TechGadgetItems.GrapplingHookItem(new FabricItemSettings().maxCount(1)));
    public static final Item AETHER_THRUSTER_PACK = regItem("aether_thruster_pack", new TechGadgetItems.AetherThrusterPackItem(new FabricItemSettings().maxCount(1)));
    public static final Item ORE_SCANNER = regItem("ore_scanner", new TechGadgetItems.OreScannerItem(new FabricItemSettings().maxCount(1)));
    public static final Item PULSE_CROSSBOW = regItem("pulse_crossbow", new TechGadgetItems.PulseCrossbowItem(new FabricItemSettings().maxCount(1)));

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
        DYNAMO_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "aether_dynamo"),
                FabricBlockEntityTypeBuilder.create(TechMachineBlockEntity::createDynamo, AETHER_DYNAMO).build());
        CRUSHER_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "arcane_crusher"),
                FabricBlockEntityTypeBuilder.create(TechMachineBlockEntity::createCrusher, ARCANE_CRUSHER).build());
        SMELTER_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "alloy_smelter"),
                FabricBlockEntityTypeBuilder.create(TechMachineBlockEntity::createSmelter, ALLOY_SMELTER).build());
        TURRET_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "aether_turret"),
                FabricBlockEntityTypeBuilder.create(AetherTurretBlock.AetherTurretBlockEntity::new, AETHER_TURRET).build());
        XP_OBELISK_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "aether_xp_obelisk"),
                FabricBlockEntityTypeBuilder.create(AetherXpObeliskBlock.XpObeliskBlockEntity::new, AETHER_XP_OBELISK).build());
        MAGNET_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "aether_magnet_pedestal"),
                FabricBlockEntityTypeBuilder.create(AetherMagnetPedestalBlock.MagnetPedestalBlockEntity::new, AETHER_MAGNET_PEDESTAL).build());
        ITEM_CONDUIT_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "aether_item_conduit"),
                FabricBlockEntityTypeBuilder.create(AetherItemConduitBlock.ItemConduitBlockEntity::new, AETHER_ITEM_CONDUIT).build());
        KINETIC_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "kinetic_wheel"),
                FabricBlockEntityTypeBuilder.create(MedievalKineticBlock.KineticBlockEntity::new, KINETIC_WATERWHEEL, WINDMILL_SAIL).build());
        SIGNPOST_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "waystone_signpost"),
                FabricBlockEntityTypeBuilder.create(WaystoneSignpostBlock.SignpostBlockEntity::new, WAYSTONE_SIGNPOST).build());
        HARVESTER_BE = Registry.register(Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "aether_harvester"),
                FabricBlockEntityTypeBuilder.create(AetherHarvesterBlock.HarvesterBlockEntity::new, AETHER_HARVESTER).build());

        ItemGroupEvents.modifyEntriesEvent(AetherCoreMod.AETHER_TAB_KEY).register(entries -> {
            entries.add(TECH_FRAME);
            entries.add(ARCANE_COIL);
            entries.add(AETHER_DYNAMO);
            entries.add(ARCANE_CRUSHER);
            entries.add(ALLOY_SMELTER);
            entries.add(AETHER_CONDUIT);
            entries.add(AETHER_TURRET);
            entries.add(REPAIR_PEDESTAL);
            entries.add(AETHER_XP_OBELISK);
            entries.add(AETHER_MAGNET_PEDESTAL);
            entries.add(AETHER_ITEM_CONDUIT);
            entries.add(AETHER_HARVESTER);
            entries.add(CRUSHED_IRON);
            entries.add(CRUSHED_GOLD);
            entries.add(CRUSHED_COPPER);
            entries.add(CRUSHED_AETHERIUM);
            entries.add(GRAPPLING_HOOK);
            entries.add(AETHER_THRUSTER_PACK);
            entries.add(ORE_SCANNER);
            entries.add(PULSE_CROSSBOW);
            entries.add(KINETIC_WATERWHEEL);
            entries.add(WINDMILL_SAIL);
            entries.add(FRONTIER_MAILBOX);
            entries.add(WAYSTONE_SIGNPOST);
        });

        // Thruster Pack flight boost when sneaking in midair
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (p.getEquippedStack(EquipmentSlot.CHEST).isOf(AETHER_THRUSTER_PACK) && !p.isOnGround() && p.isSneaking()) {
                    Vec3d look = p.getRotationVector();
                    Vec3d vel = p.getVelocity();
                    p.setVelocity(vel.x * 0.8 + look.x * 0.16, Math.min(0.45, vel.y + 0.14), vel.z * 0.8 + look.z * 0.16);
                    p.velocityModified = true;
                    p.fallDistance = 0.0f;
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 25, 0, true, false));
                    if (p.getWorld() instanceof ServerWorld sw && server.getTicks() % 2 == 0) {
                        sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 0.4, p.getZ(), 2, 0.15, 0.05, 0.15, 0.02);
                    }
                }
            }
        });

        LOGGER.info("[Aether Tech v6.5] Initialized successfully.");
    }
}
