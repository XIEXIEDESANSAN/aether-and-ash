package com.aetherash.core;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.block.LeveledCauldronBlock;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.ActionResult;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.ExperienceDroppingBlock;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.AxeItem;
import net.minecraft.item.SwordItem;
import net.minecraft.util.Formatting;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.intprovider.UniformIntProvider;
import net.minecraft.world.World;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameRules;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AetherCoreMod implements ModInitializer {
    public static final String MOD_ID = "aether_core";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static java.util.function.BiPredicate<net.minecraft.world.World, net.minecraft.util.math.BlockPos> IS_IN_BOSS_DOMAIN = (w, p) -> false;

    public static final RegistryKey<ItemGroup> AETHER_TAB_KEY = RegistryKey.of(
            RegistryKeys.ITEM_GROUP, new Identifier(MOD_ID, "main")
    );

    public static final RegistryKey<PlacedFeature> AETHERIUM_ORE_PLACED_KEY = RegistryKey.of(
            RegistryKeys.PLACED_FEATURE, new Identifier(MOD_ID, "aetherium_ore")
    );

    // Blocks
    public static final Block AETHERIUM_ORE = registerBlock("aetherium_ore",
            new ExperienceDroppingBlock(FabricBlockSettings.create().strength(3.5f, 4.0f).requiresTool().sounds(BlockSoundGroup.STONE), UniformIntProvider.create(3, 6)));
    public static final Block DEEPSLATE_AETHERIUM_ORE = registerBlock("deepslate_aetherium_ore",
            new ExperienceDroppingBlock(FabricBlockSettings.create().strength(4.8f, 5.0f).requiresTool().sounds(BlockSoundGroup.DEEPSLATE), UniformIntProvider.create(4, 7)));
    public static final Block CINDERSTEEL_BLOCK = registerBlock("cindersteel_block",
            new Block(FabricBlockSettings.create().strength(5.5f, 7.0f).requiresTool().sounds(BlockSoundGroup.METAL)));
    public static final Block AETHERIUM_BLOCK = registerBlock("aetherium_block",
            new Block(FabricBlockSettings.create().strength(7.0f, 10.0f).requiresTool().luminance(6).sounds(BlockSoundGroup.METAL)));
    public static final Block RUNIC_BRASS_BLOCK = registerBlock("runic_brass_block",
            new Block(FabricBlockSettings.create().strength(4.5f, 6.0f).requiresTool().sounds(BlockSoundGroup.METAL)));
    public static final Block AETHER_LANTERN = registerBlock("aether_lantern",
            new Block(FabricBlockSettings.create().strength(2.0f, 4.0f).luminance(15).sounds(BlockSoundGroup.LANTERN)));
    public static final Block ASH_BRICK_BLOCK = registerBlock("ash_brick_block",
            new Block(FabricBlockSettings.create().strength(3.0f, 6.0f).requiresTool().sounds(BlockSoundGroup.STONE)));
    public static final Block AETHER_WAYSTONE = registerBlock("aether_waystone",
            new AetherWaystoneBlock(FabricBlockSettings.create().strength(5.0f, 12.0f).requiresTool().nonOpaque().luminance(10).sounds(BlockSoundGroup.STONE)));
    public static final Block QUENCHING_TROUGH = registerBlock("quenching_trough",
            new QuenchingTroughBlock(FabricBlockSettings.create().strength(3.5f, 6.0f).requiresTool().nonOpaque().sounds(BlockSoundGroup.STONE)));
    public static final Block WAR_BANNER = registerBlock("war_banner",
            new WarBannerBlock(FabricBlockSettings.create().strength(1.5f).nonOpaque().luminance(8).sounds(BlockSoundGroup.WOOD)));
    public static final Block BOUNTY_BOARD = registerBlock("bounty_board",
            new BountyBoardBlock(FabricBlockSettings.create().strength(2.5f).sounds(BlockSoundGroup.WOOD)));
    public static final Item ARCANE_WHETSTONE = registerItem("arcane_whetstone",
            new WhetstoneItem(new FabricItemSettings().maxDamage(16)));
    public static final BlockEntityType<WarBannerBlock.WarBannerBlockEntity> WAR_BANNER_BE = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "war_banner"),
            FabricBlockEntityTypeBuilder.create(WarBannerBlock.WarBannerBlockEntity::new, WAR_BANNER).build());
    public static final Block SOUL_GRAVE = registerBlock("soul_grave",
            new SoulGraveBlock(FabricBlockSettings.create().strength(4.0f, 1200.0f).nonOpaque().luminance(9).sounds(BlockSoundGroup.STONE)));
    public static final BlockEntityType<SoulGraveBlockEntity> SOUL_GRAVE_BE = Registry.register(
            Registries.BLOCK_ENTITY_TYPE, new Identifier(MOD_ID, "soul_grave"),
            FabricBlockEntityTypeBuilder.create(SoulGraveBlockEntity::new, SOUL_GRAVE).build());

    // Core Materials (Early -> Mid -> Endgame)
    public static final Item AETHER_CODEX = registerItem("aether_codex", new AetherCodexItem(new FabricItemSettings().maxCount(1)));
    public static final Item HOT_COPPER_INGOT = registerItem("hot_copper_ingot", new OffhandCharmItems.CharmItem("炽热坯料：手持右键【淬火水槽】或装水的【炼药锅】完成淬火！", Formatting.RED, new FabricItemSettings()));
    public static final Item HOT_ASH_IRON_INGOT = registerItem("hot_ash_iron_ingot", new OffhandCharmItems.CharmItem("炽热坯料：手持右键【淬火水槽】或装水的【炼药锅】锻出灰铁锭！", Formatting.GOLD, new FabricItemSettings()));
    public static final Item ASH_IRON_INGOT = registerItem("ash_iron_ingot", new Item(new FabricItemSettings()));
    public static final Item TEMPERED_COPPER_INGOT = registerItem("tempered_copper_ingot", new Item(new FabricItemSettings()));
    public static final Item ARCANE_AMBER = registerItem("arcane_amber", new Item(new FabricItemSettings()));
    public static final Item HARDENED_LEATHER = registerItem("hardened_leather", new Item(new FabricItemSettings()));
    public static final Item AETHER_SHARD = registerItem("aether_shard", new Item(new FabricItemSettings()));
    public static final Item RAW_AETHERIUM = registerItem("raw_aetherium", new Item(new FabricItemSettings()));
    public static final Item AETHERIUM_INGOT = registerItem("aetherium_ingot", new Item(new FabricItemSettings()));
    public static final Item CINDERSTEEL_INGOT = registerItem("cindersteel_ingot", new Item(new FabricItemSettings()));
    public static final Item RUNIC_BRASS_INGOT = registerItem("runic_brass_ingot", new Item(new FabricItemSettings()));
    public static final Item AETHER_DUST = registerItem("aether_dust", new Item(new FabricItemSettings()));
    public static final Item CRIMSON_SHARD = registerItem("crimson_shard", new Item(new FabricItemSettings()));
    public static final Item VOIDGLASS_SHARD = registerItem("voidglass_shard", new Item(new FabricItemSettings()));
    public static final Item AETHER_CELL = registerItem("aether_cell", new Item(new FabricItemSettings().maxCount(16)));

    // Early & Mid Weapons/Tools
    public static final Item COPPER_GREATAXE = registerItem("copper_greataxe", new FrontierGearItems.CopperGreataxeItem(new FabricItemSettings()));
    public static final Item ASH_IRON_SPEAR = registerItem("ash_iron_spear", new FrontierGearItems.AshIronSpearItem(new FabricItemSettings()));
    public static final Item ASH_IRON_HAMMER = registerItem("ash_iron_hammer",
            new FrontierGearItems.AreaHammerItem(AetherToolMaterials.ASH_IRON, 2, -2.9F, false, new FabricItemSettings()));
    public static final Item EXPLORER_LANTERN = registerItem("explorer_lantern", new FrontierGearItems.ExplorerLanternItem(new FabricItemSettings().maxCount(1)));
    public static final Item FRONTIER_COMPASS = registerItem("frontier_compass", new FrontierGearItems.FrontierCompassItem(new FabricItemSettings().maxCount(1)));
    public static final Item WAYSTONE_SCROLL = registerItem("waystone_scroll", new AetherWaystoneBlock.WaystoneScrollItem(new FabricItemSettings().maxCount(16)));
    public static final Item AETHER_RECALL_STONE = registerItem("aether_recall_stone", new FrontierUtilityItems.AetherRecallStoneItem(new FabricItemSettings().maxDamage(9)));
    public static final Item PORTABLE_WORKBENCH = registerItem("portable_workbench", new FrontierUtilityItems.PortableWorkbenchItem(new FabricItemSettings().maxCount(1)));
    public static final Item RALLY_FLARE = registerItem("rally_flare", new RallyFlareItem(new FabricItemSettings().maxCount(16)));
    public static final Item CINDER_SHORTBOW = registerItem("cinder_shortbow", new FrontierUtilityItems.CinderShortbowItem(new FabricItemSettings().maxDamage(420)));
    public static final Item WIND_AMBER_CHARM = registerItem("wind_amber_charm", new OffhandCharmItems.CharmItem("副手遗物：置于副手时常驻【速度 I】与【跳跃提升 I】", Formatting.YELLOW, new FabricItemSettings().maxCount(1)));
    public static final Item EMBER_HEART_CHARM = registerItem("ember_heart_charm", new OffhandCharmItems.CharmItem("副手遗物：置于副手时常驻【防火】", Formatting.GOLD, new FabricItemSettings().maxCount(1)));
    public static final Item AETHER_WARD_CHARM = registerItem("aether_ward_charm", new OffhandCharmItems.CharmItem("副手遗物：置于副手时每20秒自动刷新【伤害吸收 I】护盾", Formatting.AQUA, new FabricItemSettings().maxCount(1)));
    public static final Item NEON_CAT_BELL = registerItem("neon_cat_bell", new OffhandCharmItems.NeonCatBellItem(new FabricItemSettings().maxCount(1)));
    public static final Item VOID_ANCHOR_CHARM = registerItem("void_anchor_charm", new OffhandCharmItems.CharmItem("跨维度副手遗物：坠入虚空时自动向上传送并给予缓降（90秒冷却）", Formatting.DARK_PURPLE, new FabricItemSettings().maxCount(1)));
    public static final Item NETHER_STRIDE_CHARM = registerItem("nether_stride_charm", new OffhandCharmItems.CharmItem("跨维度副手遗物：在下界或着火时自动赋予【防火】与【速度 I】", Formatting.GOLD, new FabricItemSettings().maxCount(1)));
    public static final Item TEMPERED_COPPER_PICKAXE = registerItem("tempered_copper_pickaxe", new PickaxeItem(AetherToolMaterials.TEMPERED_COPPER, 1, -2.8F, new FabricItemSettings()));
    public static final Item ASH_IRON_SWORD = registerItem("ash_iron_sword", new SwordItem(AetherToolMaterials.ASH_IRON, 3, -2.4F, new FabricItemSettings()));
    public static final Item ASH_IRON_PICKAXE = registerItem("ash_iron_pickaxe", new PickaxeItem(AetherToolMaterials.ASH_IRON, 1, -2.8F, new FabricItemSettings()));
    public static final Item ASH_IRON_AXE = registerItem("ash_iron_axe", new AxeItem(AetherToolMaterials.ASH_IRON, 5.5F, -3.0F, new FabricItemSettings()));
    public static final Item AMBER_SPELLBLADE = registerItem("amber_spellblade", new FrontierGearItems.AmberSpellbladeItem(new FabricItemSettings()));
    public static final Item CINDERSTEEL_HALBERD = registerItem("cindersteel_halberd", new FrontierGearItems.CindersteelHalberdItem(new FabricItemSettings()));
    public static final Item CINDERSTEEL_GREATHAMMER = registerItem("cindersteel_greathammer",
            new FrontierGearItems.AreaHammerItem(AetherToolMaterials.CINDERSTEEL, 3, -3.1F, true, new FabricItemSettings()));

    public static final Item CINDERSTEEL_SWORD = registerItem("cindersteel_sword",
            new SwordItem(AetherToolMaterials.CINDERSTEEL, 3, -2.4F, new FabricItemSettings()));
    public static final Item CINDERSTEEL_PICKAXE = registerItem("cindersteel_pickaxe",
            new PickaxeItem(AetherToolMaterials.CINDERSTEEL, 1, -2.8F, new FabricItemSettings()));
    public static final Item AETHERIUM_SWORD = registerItem("aetherium_sword",
            new SwordItem(AetherToolMaterials.AETHERIUM, 4, -2.3F, new FabricItemSettings()));
    public static final Item AETHERIUM_PICKAXE = registerItem("aetherium_pickaxe",
            new PickaxeItem(AetherToolMaterials.AETHERIUM, 1, -2.7F, new FabricItemSettings()));

    private static Block registerBlock(String name, Block block) {
        Identifier id = new Identifier(MOD_ID, name);
        Registry.register(Registries.BLOCK, id, block);
        Registry.register(Registries.ITEM, id, new BlockItem(block, new FabricItemSettings()));
        return block;
    }

    private static Item registerItem(String name, Item item) {
        return Registry.register(Registries.ITEM, new Identifier(MOD_ID, name), item);
    }

    public static boolean isBloodMoonActive(World world) {
        if (world instanceof ServerWorld sw) {
            ServerWorld overworld = sw.getServer().getOverworld();
            return overworld != null && BloodMoonState.get(overworld).isActive();
        }
        return false;
    }

    @Override
    public void onInitialize() {
        AetherConfig.load();
        Registry.register(Registries.ITEM_GROUP, AETHER_TAB_KEY, FabricItemGroup.builder()
                .icon(() -> new ItemStack(AETHER_CODEX))
                .displayName(Text.translatable("itemGroup.aether_core.main"))
                .entries((ctx, entries) -> {
                    entries.add(AETHER_CODEX);
                    entries.add(QUENCHING_TROUGH);
            entries.add(WAR_BANNER);
            entries.add(BOUNTY_BOARD);
            entries.add(ARCANE_WHETSTONE);
                    entries.add(HOT_COPPER_INGOT);
                    entries.add(HOT_ASH_IRON_INGOT);
                    entries.add(ASH_IRON_INGOT);
                    entries.add(TEMPERED_COPPER_INGOT);
                    entries.add(ARCANE_AMBER);
                    entries.add(HARDENED_LEATHER);
                    entries.add(AETHER_SHARD);
                    entries.add(AETHERIUM_ORE);
                    entries.add(DEEPSLATE_AETHERIUM_ORE);
                    entries.add(RAW_AETHERIUM);
                    entries.add(AETHER_DUST);
                    entries.add(CINDERSTEEL_INGOT);
                    entries.add(RUNIC_BRASS_INGOT);
                    entries.add(AETHERIUM_INGOT);
                    entries.add(CRIMSON_SHARD);
                    entries.add(VOIDGLASS_SHARD);
                    entries.add(AETHER_CELL);
                    entries.add(AETHER_LANTERN);
                    entries.add(ASH_BRICK_BLOCK);
                    entries.add(CINDERSTEEL_BLOCK);
                    entries.add(RUNIC_BRASS_BLOCK);
                    entries.add(AETHERIUM_BLOCK);
                    entries.add(COPPER_GREATAXE);
                    entries.add(ASH_IRON_SPEAR);
                    entries.add(ASH_IRON_HAMMER);
                    entries.add(EXPLORER_LANTERN);
                    entries.add(FRONTIER_COMPASS);
                    entries.add(AETHER_WAYSTONE);
                    entries.add(WAYSTONE_SCROLL);
                    entries.add(AETHER_RECALL_STONE);
                    entries.add(PORTABLE_WORKBENCH);
                    entries.add(RALLY_FLARE);
                    entries.add(SOUL_GRAVE);
                    entries.add(CINDER_SHORTBOW);
                    entries.add(WIND_AMBER_CHARM);
                    entries.add(EMBER_HEART_CHARM);
                    entries.add(AETHER_WARD_CHARM);
                    entries.add(NEON_CAT_BELL);
                    entries.add(VOID_ANCHOR_CHARM);
                    entries.add(NETHER_STRIDE_CHARM);
                    entries.add(TEMPERED_COPPER_PICKAXE);
                    entries.add(ASH_IRON_SWORD);
                    entries.add(ASH_IRON_PICKAXE);
                    entries.add(ASH_IRON_AXE);
                    entries.add(AMBER_SPELLBLADE);
                    entries.add(CINDERSTEEL_HALBERD);
                    entries.add(CINDERSTEEL_GREATHAMMER);
                    entries.add(CINDERSTEEL_SWORD);
                    entries.add(CINDERSTEEL_PICKAXE);
                    entries.add(AETHERIUM_SWORD);
                    entries.add(AETHERIUM_PICKAXE);
                }).build());

        BiomeModifications.addFeature(
                BiomeSelectors.foundInOverworld(),
                GenerationStep.Feature.UNDERGROUND_ORES,
                AETHERIUM_ORE_PLACED_KEY
        );

        // Vanilla Ore Intersection: mining Coal/Copper drops bonus Arcane Amber; Iron drops bonus Aether Shard!
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (world.isClient || player.isCreative()) return;
            Block b = state.getBlock();
            if (b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE || b == Blocks.COPPER_ORE || b == Blocks.DEEPSLATE_COPPER_ORE) {
                if (world.random.nextFloat() < 0.09f) {
                    world.spawnEntity(new ItemEntity(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(ARCANE_AMBER)));
                }
            } else if (b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE) {
                if (world.random.nextFloat() < 0.11f) {
                    world.spawnEntity(new ItemEntity(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(AETHER_SHARD)));
                }
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.player;
            ServerWorld overworld = server.getOverworld();
            if (overworld != null && BloodMoonState.get(overworld).markWelcomedIfNew(player.getUuid())) {
                player.getInventory().offerOrDrop(new ItemStack(AETHER_CODEX));
                player.sendMessage(Text.literal("§b[苍穹铁律 v3.0] §7已发放《苍穹秘典》！挖煤矿/铜矿/铁矿均有概率掉落魔导琥珀与苍穹碎晶。"), false);
            }
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            ItemStack held = player.getStackInHand(hand);
            boolean isHotCu = held.isOf(HOT_COPPER_INGOT);
            boolean isHotFe = held.isOf(HOT_ASH_IRON_INGOT);
            if (!isHotCu && !isHotFe) return ActionResult.PASS;
            BlockPos pos = hitResult.getBlockPos();
            var st = world.getBlockState(pos);
            if (st.isOf(Blocks.WATER_CAULDRON)) {
                int lvl = st.get(LeveledCauldronBlock.LEVEL);
                if (lvl > 0) {
                    if (!world.isClient && world instanceof ServerWorld sw) {
                        if (!player.getAbilities().creativeMode) held.decrement(1);
                        ItemStack out = new ItemStack(isHotCu ? TEMPERED_COPPER_INGOT : ASH_IRON_INGOT, 1);
                        player.getInventory().offerOrDrop(out);
                        if (lvl <= 1) world.setBlockState(pos, Blocks.CAULDRON.getDefaultState(), 3);
                        else world.setBlockState(pos, st.with(LeveledCauldronBlock.LEVEL, lvl - 1), 3);
                        sw.playSound(null, pos, SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.BLOCKS, 0.9f, 1.15f);
                        sw.spawnParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 10, 0.25, 0.2, 0.25, 0.04);
                        player.sendMessage(Text.literal("§a[炼药锅淬火] §f滋啦——锻出 §e" + out.getName().getString()), true);
                    }
                    return ActionResult.SUCCESS;
                }
            }
            return ActionResult.PASS;
        });

        ServerTickEvents.END_WORLD_TICK.register(world -> {
            if (world.getRegistryKey() != World.OVERWORLD) return;
            long timeOfDay = world.getTimeOfDay() % 24000L;
            long day = world.getTimeOfDay() / 24000L;
            BloodMoonState state = BloodMoonState.get(world);

            boolean isNight = timeOfDay >= 13000L && timeOfDay <= 23000L;
            int bmInterval = Math.max(1, AetherConfig.get().bloodMoonIntervalDays);
            boolean isSeventhDay = AetherConfig.get().enableBloodMoon && day > 0 && (day % bmInterval == 0L);

            if (!state.isActive() && isNight && isSeventhDay && state.getLastTriggeredDay() != day) {
                state.setActive(true);
                state.setLastTriggeredDay(day);
                for (ServerPlayerEntity p : world.getServer().getPlayerManager().getPlayerList()) {
                    p.sendMessage(Text.literal("§4§l[猩红蚀月降临] §c今夜怪物获得狂暴强化且无法入眠！击杀敌怪可掉落【猩红结晶】！"), false);
                }
            } else if (state.isActive() && !state.isForced() && !isNight) {
                state.setActive(false);
                int kills = state.getNightKills();
                int req = AetherConfig.get().bloodMoonRewardKills;
                boolean rewarded = kills >= req;
                for (ServerPlayerEntity p : world.getServer().getPlayerManager().getPlayerList()) {
                    if (rewarded && state.getNightParticipants().contains(p.getUuid())) {
                        p.getInventory().offerOrDrop(new ItemStack(CRIMSON_SHARD, 2));
                        p.getInventory().offerOrDrop(new ItemStack(net.minecraft.item.Items.EMERALD, 4));
                        p.sendMessage(Text.literal("§6[猩红守夜凯旋] §f全服共斩杀 §e" + kills + " §f只强化敌怪！已发放守夜补给（2猩红结晶 + 4绿宝石）。"), false);
                    } else {
                        p.sendMessage(Text.literal("§6[猩红蚀月退散] §7黎明破晓，暗夜威胁暂时平息。（今晚守夜斩杀: " + kills + "/" + req + "）"), false);
                    }
                }
                state.resetNightProgress();
            }

            if (state.isActive() && world.getTime() % 40 == 0) {
                for (ServerPlayerEntity p : world.getPlayers()) {
                    world.spawnParticles(ParticleTypes.CRIMSON_SPORE, p.getX(), p.getY() + 2.5, p.getZ(), 10, 6.0, 2.0, 6.0, 0.02);
                }
            }
        });

        EntitySleepEvents.ALLOW_SLEEPING.register((player, sleepingPos) -> {
            if (!player.getWorld().isClient && isBloodMoonActive(player.getWorld())) {
                player.sendMessage(Text.literal("§c猩红蚀月高悬，你无法安然入睡！"), true);
                return PlayerEntity.SleepFailureReason.NOT_SAFE;
            }
            return null;
        });

        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof HostileEntity hostile && isBloodMoonActive(world)) {
                hostile.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 6000, 0, false, true));
                hostile.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 6000, 0, false, true));
                hostile.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 6000, 0, false, false));
            }
            if (entity instanceof HostileEntity hostile) {
                double mult = AetherConfig.get().bossHealthMultiplier;
                if (Math.abs(mult - 1.0) > 0.01 && !hostile.getCommandTags().contains("aether_hp_scaled")) {
                    Identifier eid = Registries.ENTITY_TYPE.getId(hostile.getType());
                    if ("relic_ruin".equals(eid.getNamespace()) && (eid.getPath().contains("knight") || eid.getPath().contains("warden") || eid.getPath().contains("sovereign"))) {
                        var attr = hostile.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
                        if (attr != null) {
                            double newMax = Math.max(20.0, attr.getBaseValue() * mult);
                            attr.setBaseValue(newMax);
                            hostile.setHealth((float) newMax);
                            hostile.addCommandTag("aether_hp_scaled");
                        }
                    }
                }
            }
        });

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, damageAmount) -> {
            if (!entity.getWorld().isClient && entity instanceof ServerPlayerEntity player && AetherConfig.get().enableSoulGrave) {
                ServerWorld sw = player.getServerWorld();
                if (!sw.getGameRules().getBoolean(GameRules.KEEP_INVENTORY)) {
                    List<ItemStack> saved = new ArrayList<>();
                    for (ItemStack s : player.getInventory().main) if (!s.isEmpty()) saved.add(s.copy());
                    for (ItemStack s : player.getInventory().armor) if (!s.isEmpty()) saved.add(s.copy());
                    for (ItemStack s : player.getInventory().offHand) if (!s.isEmpty()) saved.add(s.copy());
                    if (!saved.isEmpty()) {
                        BlockPos target = player.getBlockPos();
                        if (target.getY() <= sw.getBottomY() + 1) {
                            target = new BlockPos(target.getX(), sw.getBottomY() + 2, target.getZ());
                        }
                        for (int dy = 0; dy <= 8; dy++) {
                            BlockPos cand = target.up(dy);
                            if (sw.getBlockState(cand).isAir() || sw.getBlockState(cand).isReplaceable()) {
                                target = cand;
                                break;
                            }
                        }
                        sw.setBlockState(target, SOUL_GRAVE.getDefaultState(), 3);
                        if (sw.getBlockEntity(target) instanceof SoulGraveBlockEntity grave) {
                            grave.setOwner(player.getUuid(), player.getName().getString());
                            grave.storeStacks(saved);
                            player.getInventory().clear();
                            player.sendMessage(Text.literal("§b[以太灵魂碑] §f你的装备已安全封存在 §e(" + target.getX() + ", " + target.getY() + ", " + target.getZ() + ")§f，右键石碑一键取回！"), false);
                        }
                    }
                }
            }
            return true;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!entity.getWorld().isClient && entity instanceof HostileEntity && isBloodMoonActive(entity.getWorld())) {
                if (entity.getRandom().nextFloat() < 0.40f) {
                    entity.dropStack(new ItemStack(CRIMSON_SHARD, 1));
                }
                if (damageSource.getAttacker() instanceof ServerPlayerEntity killer && entity.getWorld().getServer() != null) {
                    BloodMoonState st = BloodMoonState.get(entity.getWorld().getServer().getOverworld());
                    int count = st.recordNightKill(killer.getUuid());
                    int req = AetherConfig.get().bloodMoonRewardKills;
                    if (count <= req) {
                        killer.sendMessage(Text.literal("§c[猩红守夜] §f今晚守夜进度：§e" + count + "/" + req), true);
                    }
                }
            }
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(CommandManager.literal("aether")
                    .then(CommandManager.literal("codex").executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        p.getInventory().offerOrDrop(new ItemStack(AETHER_CODEX));
                        ctx.getSource().sendFeedback(() -> Text.literal("§b已发放《苍穹秘典》。"), false);
                        return 1;
                    }))
                    .then(CommandManager.literal("status").executes(ctx -> {
                        ServerWorld ow = ctx.getSource().getServer().getOverworld();
                        long day = ow.getTimeOfDay() / 24000L;
                        boolean active = BloodMoonState.get(ow).isActive();
                        long bmInt = Math.max(1, AetherConfig.get().bloodMoonIntervalDays);
                        long next = ((day / bmInt) + 1L) * bmInt;
                        ctx.getSource().sendFeedback(() -> Text.literal(
                                "§b[苍穹铁律] §f当前第 §e" + day + " §f天 | 猩红蚀月: " +
                                        (active ? "§4进行中" : "§a未激活") + " §f| 下次蚀月: 第 §c" + next + " §f夜"
                        ), false);
                        return 1;
                    }))
                    .then(CommandManager.literal("perf")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> {
                                var server = ctx.getSource().getServer();
                                float mspt = server.getTickTime();
                                float tps = mspt <= 0.001f ? 20.0f : Math.min(20.0f, 1000.0f / mspt);
                                int chunks = 0;
                                for (ServerWorld w : server.getWorlds()) {
                                    chunks += w.getChunkManager().getLoadedChunkCount();
                                }
                                final int totalChunks = chunks;
                                Runtime rt = Runtime.getRuntime();
                                long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L);
                                long maxMb = rt.maxMemory() / (1024L * 1024L);
                                AetherConfig c = AetherConfig.get();
                                ctx.getSource().sendFeedback(() -> Text.literal(String.format(
                                        "§b[苍穹服况] §fMSPT=§e%.2fms §7(TPS=%.1f) §f| 在线=%d | 已加载区块=%d | 内存=%d/%dMB | 地脉再生=%s 无人休眠=%s",
                                        mspt, tps, server.getCurrentPlayerCount(), totalChunks, usedMb, maxMb,
                                        c.enableTermVeinRegen ? "开" : "关",
                                        c.pauseFrontierWhenEmpty ? "开" : "关"
                                )), false);
                                return 1;
                            }))
                    .then(CommandManager.literal("reload")
                            .requires(src -> src.hasPermissionLevel(2))
                            .executes(ctx -> {
                                AetherConfig.load();
                                AetherConfig c = AetherConfig.get();
                                ctx.getSource().sendFeedback(() -> Text.literal(
                                        "§a[苍穹配置已热重载] §f灵魂碑=" + c.enableSoulGrave
                                                + " | 血月=" + c.enableBloodMoon + "(每" + c.bloodMoonIntervalDays + "天)"
                                                + " | Boss血量倍率=" + c.bossHealthMultiplier + "x"
                                                + " | 地脉再生=" + c.enableTermVeinRegen
                                                + " | 无人休眠=" + c.pauseFrontierWhenEmpty
                                ), true);
                                return 1;
                            }))
                    .then(CommandManager.literal("bloodmoon")
                            .requires(src -> src.hasPermissionLevel(2))
                            .then(CommandManager.argument("action", StringArgumentType.word())
                                    .executes(ctx -> {
                                        String act = StringArgumentType.getString(ctx, "action");
                                        ServerWorld ow = ctx.getSource().getServer().getOverworld();
                                        BloodMoonState st = BloodMoonState.get(ow);
                                        if ("start".equalsIgnoreCase(act)) {
                                            st.setActive(true);
                                            st.setForced(true);
                                            ow.setTimeOfDay((ow.getTimeOfDay() / 24000L) * 24000L + 14000L);
                                            ctx.getSource().sendFeedback(() -> Text.literal("§4已强制开启猩红蚀月！"), true);
                                        } else if ("stop".equalsIgnoreCase(act)) {
                                            st.setActive(false);
                                            st.setForced(false);
                                            ctx.getSource().sendFeedback(() -> Text.literal("§a已结束猩红蚀月。"), true);
                                        } else {
                                            ctx.getSource().sendFeedback(() -> Text.literal("用法: /aether bloodmoon start|stop"), false);
                                        }
                                        return 1;
                                    })))
            );
        });

        
        // Passive Offhand Charm relics
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long t = server.getTicks();
            if (t % 20 != 0) return;
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                ItemStack off = p.getOffHandStack();
                if (off.isOf(WIND_AMBER_CHARM)) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 60, 0, true, false));
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 60, 0, true, false));
                } else if (off.isOf(EMBER_HEART_CHARM)) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 60, 0, true, false));
                } else if (off.isOf(AETHER_WARD_CHARM) && t % 400 == 0) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 420, 0, true, false));
                } else if (off.isOf(NEON_CAT_BELL)) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 260, 0, true, false));
                } else if (off.isOf(NETHER_STRIDE_CHARM)) {
                    if (p.getWorld().getRegistryKey() == World.NETHER || p.isOnFire()) {
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 80, 0, true, false));
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 80, 0, true, false));
                    }
                } else if (off.isOf(VOID_ANCHOR_CHARM)) {
                    if (p.getY() < p.getWorld().getBottomY() - 2 && !p.getItemCooldownManager().isCoolingDown(VOID_ANCHOR_CHARM)) {
                        p.fallDistance = 0f;
                        p.requestTeleport(p.getX(), 82.0, p.getZ());
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 200, 0, true, true));
                        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 100, 1, true, true));
                        p.getItemCooldownManager().set(VOID_ANCHOR_CHARM, 1800);
                        p.sendMessage(Text.literal("§5[虚空锚定护符] §f已将你从虚空深渊拉回安全高度！（冷却90秒）"), true);
                    }
                }
            }
        });

        WeaponInscriptionSystem.registerEvents();
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (!entity.getWorld().isClient && entity.getWorld() instanceof ServerWorld sw && entity instanceof HostileEntity) {
                BountyState bs = BountyState.get(sw);
                bs.addHostileKill();
                if (entity.getMaxHealth() >= 150.0f) {
                    bs.addBossKill();
                }
            }
        });
        LOGGER.info("[Aether Core v6.4] Initialized successfully.");
    }
}
