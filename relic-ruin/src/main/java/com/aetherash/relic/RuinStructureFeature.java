package com.aetherash.relic;

import com.aetherash.arcane.ArcaneForgeMod;
import com.aetherash.core.AetherCoreMod;
import com.aetherash.tech.AetherTechMod;
import com.aetherash.wilds.WildsPerilMod;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

import java.util.ArrayList;
import java.util.List;

public class RuinStructureFeature extends Feature<DefaultFeatureConfig> {
    public RuinStructureFeature() {
        super(DefaultFeatureConfig.CODEC);
    }

    /**
     * Scatters loot stacks naturally across all 27 chest slots with Fisher-Yates shuffle,
     * splitting some multi-item stacks organically so chests never look rigidly stacked in slots 0..N.
     */
    public static void scatterLoot(ChestBlockEntity chest, List<ItemStack> rawItems, Random rand) {
        List<ItemStack> expanded = new ArrayList<>();
        for (ItemStack stack : rawItems) {
            if (stack.isEmpty()) continue;
            if (stack.getCount() >= 4 && rand.nextBoolean()) {
                int half = stack.getCount() / 2;
                expanded.add(new ItemStack(stack.getItem(), half));
                expanded.add(new ItemStack(stack.getItem(), stack.getCount() - half));
            } else {
                expanded.add(stack);
            }
        }
        int[] slots = new int[27];
        for (int i = 0; i < 27; i++) slots[i] = i;
        for (int i = 26; i > 0; i--) {
            int j = rand.nextInt(i + 1);
            int tmp = slots[i];
            slots[i] = slots[j];
            slots[j] = tmp;
        }
        int count = Math.min(expanded.size(), 27);
        for (int i = 0; i < count; i++) {
            chest.setStack(slots[i], expanded.get(i));
        }
    }

    // Finds true ground ignoring tree canopies, logs, and rejecting water/lava/ice
    private int findGroundY(StructureWorldAccess world, int x, int z) {
        int top = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, x, z);
        if (top < 63 || top > 140) return -1;
        BlockPos.Mutable m = new BlockPos.Mutable(x, top - 1, z);
        while (m.getY() > 60) {
            BlockState bs = world.getBlockState(m);
            if (!bs.isAir() && !bs.isIn(BlockTags.LEAVES) && !bs.isIn(BlockTags.LOGS) && !bs.isIn(BlockTags.REPLACEABLE)) {
                if (bs.isOf(Blocks.WATER) || bs.isOf(Blocks.LAVA) || bs.isOf(Blocks.ICE) || bs.isOf(Blocks.PACKED_ICE)) {
                    return -1;
                }
                if (bs.isSolidBlock(world, m)) {
                    return m.getY() + 1;
                }
                return -1;
            }
            m.move(Direction.DOWN);
        }
        return -1;
    }

    // Reject placement inside or right beside vanilla villages so dark ruins never overlap village houses!
    private boolean isNearVillage(StructureWorldAccess world, BlockPos base) {
        int villageMarkers = 0;
        for (int dx = -16; dx <= 16; dx += 4) {
            for (int dz = -16; dz <= 16; dz += 4) {
                for (int dy = -2; dy <= 5; dy += 2) {
                    BlockState bs = world.getBlockState(base.add(dx, dy, dz));
                    if (bs.isOf(Blocks.BELL) || bs.isOf(Blocks.DIRT_PATH) || bs.isOf(Blocks.FARMLAND)
                            || bs.isOf(Blocks.COMPOSTER) || bs.isOf(Blocks.HAY_BLOCK)
                            || bs.isOf(Blocks.SMOOTH_SANDSTONE) || bs.isOf(Blocks.CUT_SANDSTONE)
                            || bs.isIn(BlockTags.BEDS) || bs.isIn(BlockTags.DOORS)) {
                        villageMarkers++;
                        if (villageMarkers >= 2) return true;
                    }
                }
            }
        }
        return false;
    }

    // Builds a solid foundation pillar downward up to 8 blocks so buildings NEVER float on slopes!
    private void buildFoundation(StructureWorldAccess world, BlockPos floorPos, Block foundationBlock) {
        world.setBlockState(floorPos, foundationBlock.getDefaultState(), 2);
        for (int dy = 1; dy <= 8; dy++) {
            BlockPos below = floorPos.down(dy);
            BlockState bs = world.getBlockState(below);
            if (bs.isSolidBlock(world, below) && !bs.isIn(BlockTags.LEAVES) && !bs.isIn(BlockTags.LOGS)) {
                break;
            }
            world.setBlockState(below, foundationBlock.getDefaultState(), 2);
        }
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
        StructureWorldAccess world = context.getWorld();
        Random rand = context.getRandom();
        BlockPos origin = context.getOrigin();
        int y = findGroundY(world, origin.getX(), origin.getZ());
        if (y < 63 || y > 135) return false;
        BlockPos base = new BlockPos(origin.getX(), y, origin.getZ());
        if (isNearVillage(world, base)) return false;

        // Weighted toward intact frontier settlements, border watchposts, wrecked caravans & ruined hamlets
        int variant = rand.nextInt(14);
        switch (variant) {
            case 0 -> buildFrontierTavern(world, base, rand);
            case 1 -> buildArtificerWorkshop(world, base, rand);
            case 2 -> buildScholarObservatory(world, base, rand);
            case 3 -> buildRangerCamp(world, base, rand);
            case 4 -> buildFrontierOutpost(world, base, rand);
            case 5 -> buildRuinedHamlet(world, base, rand);
            case 6 -> buildWreckedCaravan(world, base, rand);
            case 7 -> buildBorderWatchpost(world, base, rand);
            case 8 -> buildWatchtower(world, base, rand);
            case 9 -> buildArcaneSanctum(world, base, rand);
            case 10 -> buildAshenCrypt(world, base, rand);
            case 11 -> buildAncientVault(world, base, rand);
            case 12 -> buildBountyPlaza(world, base, rand);
            default -> buildCitadelAltar(world, base, rand);
        }
        return true;
    }

    private void fillEarlyChest(StructureWorldAccess world, BlockPos pos, Random rand) {
        world.setBlockState(pos, Blocks.CHEST.getDefaultState(), 2);
        if (world.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            List<ItemStack> items = new ArrayList<>();
            items.add(new ItemStack(AetherCoreMod.TEMPERED_COPPER_INGOT, 2 + rand.nextInt(4)));
            items.add(new ItemStack(AetherCoreMod.ASH_IRON_INGOT, 2 + rand.nextInt(3)));
            items.add(new ItemStack(WildsPerilMod.SPICED_JERKY, 3 + rand.nextInt(4)));
            items.add(new ItemStack(WildsPerilMod.BLEED_BANDAGE, 2 + rand.nextInt(3)));
            if (rand.nextFloat() < 0.65f) items.add(new ItemStack(AetherCoreMod.ARCANE_AMBER, 1 + rand.nextInt(3)));
            if (rand.nextFloat() < 0.55f) items.add(new ItemStack(Items.EMERALD, 3 + rand.nextInt(5)));
            if (rand.nextFloat() < 0.30f) items.add(new ItemStack(AetherCoreMod.FRONTIER_COMPASS, 1));
            if (rand.nextFloat() < 0.25f) items.add(new ItemStack(AetherCoreMod.EXPLORER_LANTERN, 1));
            if (rand.nextFloat() < 0.015f) items.add(new ItemStack(AetherCoreMod.NEON_CAT_BELL, 1)); // Rare 1.5%
            if (rand.nextFloat() < 0.24f) {
                String[] earlyScrolls = { "scroll_lumos_orb", "scroll_frost_bind", "scroll_purify_wave", "mod_swift_bolt" };
                net.minecraft.item.Item sc = net.minecraft.registry.Registries.ITEM.get(new net.minecraft.util.Identifier("arcane_forge", earlyScrolls[rand.nextInt(earlyScrolls.length)]));
                if (sc != net.minecraft.item.Items.AIR) items.add(new ItemStack(sc, 1));
            }
            scatterLoot(chest, items, rand);
        }
    }

    private void fillMidChest(StructureWorldAccess world, BlockPos pos, Random rand) {
        world.setBlockState(pos, Blocks.CHEST.getDefaultState(), 2);
        if (world.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            List<ItemStack> items = new ArrayList<>();
            items.add(new ItemStack(AetherCoreMod.AETHER_SHARD, 3 + rand.nextInt(5)));
            items.add(new ItemStack(AetherCoreMod.RUNIC_BRASS_INGOT, 2 + rand.nextInt(3)));
            items.add(new ItemStack(WildsPerilMod.AMBER_TONIC, 1 + rand.nextInt(3)));
            if (rand.nextFloat() < 0.55f) items.add(new ItemStack(AetherCoreMod.CINDERSTEEL_INGOT, 1 + rand.nextInt(3)));
            if (rand.nextFloat() < 0.40f) items.add(new ItemStack(AetherCoreMod.VOIDGLASS_SHARD, 1 + rand.nextInt(2)));
            if (rand.nextFloat() < 0.35f) items.add(new ItemStack(Items.EMERALD, 4 + rand.nextInt(6)));
            if (rand.nextFloat() < 0.03f) items.add(new ItemStack(AetherCoreMod.NEON_CAT_BELL, 1)); // Rare 3.0%
            if (rand.nextFloat() < 0.32f) {
                String[] midScrolls = { "scroll_ember_bolt", "scroll_aegis_pulse", "scroll_phase_step", "mod_double_cast", "mod_ember_trigger" };
                net.minecraft.item.Item sc = net.minecraft.registry.Registries.ITEM.get(new net.minecraft.util.Identifier("arcane_forge", midScrolls[rand.nextInt(midScrolls.length)]));
                if (sc != net.minecraft.item.Items.AIR) items.add(new ItemStack(sc, 1));
            }
            scatterLoot(chest, items, rand);
        }
    }

    private void spawnNpc(StructureWorldAccess world, EntityType<? extends FrontierNpcEntities.BaseFrontierNpc> type, BlockPos pos) {
        var npc = type.create(world.toServerWorld());
        if (npc != null) {
            npc.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
            npc.setHomePos(pos);
            world.spawnEntity(npc);
        }
    }

    // 1. Frontier Tavern (边境冒险者酒馆)
    private void buildFrontierTavern(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), Blocks.COBBLESTONE);
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                for (int dy = 0; dy <= 3; dy++) {
                    if (corner) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.SPRUCE_LOG.getDefaultState(), 2);
                    } else if (wall) {
                        boolean win = dy == 1 && (dx == 0 || dz == 0);
                        world.setBlockState(base.add(dx, dy, dz), win ? Blocks.GLASS_PANE.getDefaultState() : (dy == 0 ? Blocks.COBBLESTONE : Blocks.OAK_PLANKS).getDefaultState(), 2);
                    } else {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
            }
        }
        for (int dz = -4; dz <= 4; dz++) {
            for (int dx = -4; dx <= 4; dx++) {
                int adx = Math.abs(dx);
                if (adx == 4) {
                    world.setBlockState(base.add(dx, 3, dz), Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, dx < 0 ? Direction.EAST : Direction.WEST), 2);
                } else if (adx == 3) {
                    world.setBlockState(base.add(dx, 4, dz), Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, dx < 0 ? Direction.EAST : Direction.WEST), 2);
                } else if (adx == 2) {
                    world.setBlockState(base.add(dx, 5, dz), Blocks.SPRUCE_STAIRS.getDefaultState().with(StairsBlock.FACING, dx < 0 ? Direction.EAST : Direction.WEST), 2);
                } else if (adx <= 1) {
                    world.setBlockState(base.add(dx, 6, dz), Blocks.SPRUCE_SLAB.getDefaultState(), 2);
                }
            }
        }
        for (int dy = 0; dy <= 6; dy++) {
            world.setBlockState(base.add(2, dy, 2), Blocks.BRICKS.getDefaultState(), 2);
        }
        world.setBlockState(base.add(2, 7, 2), Blocks.CAMPFIRE.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, -3), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(0, 1, -3), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(0, 2, -4), Blocks.LANTERN.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, 2), Blocks.BARREL.getDefaultState(), 2);
        world.setBlockState(base.add(-1, 0, 2), Blocks.SMOKER.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, 0), Blocks.CRAFTING_TABLE.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, 1), Blocks.OAK_FENCE.getDefaultState(), 2);
        world.setBlockState(base.add(0, 1, 1), Blocks.OAK_PRESSURE_PLATE.getDefaultState(), 2);
        world.setBlockState(base.add(0, 4, 0), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        fillEarlyChest(world, base.add(-2, 0, 1), rand);
        spawnNpc(world, RelicRuinMod.FRONTIER_RANGER, base.add(0, 0, -1));
    }

    // 2. Artificer's Steam Workshop (工匠蒸汽工坊 — now includes Quenching Trough!)
    private void buildArtificerWorkshop(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), AetherCoreMod.ASH_BRICK_BLOCK);
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 2;
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 2;
                for (int dy = 0; dy <= 3; dy++) {
                    if (corner) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.POLISHED_DEEPSLATE.getDefaultState(), 2);
                    } else if (wall) {
                        boolean win = dy == 1 && (dx == 0 || dz == 0);
                        world.setBlockState(base.add(dx, dy, dz), win ? Blocks.IRON_BARS.getDefaultState() : (dy == 0 ? Blocks.DEEPSLATE_BRICKS : Blocks.CUT_COPPER).getDefaultState(), 2);
                    } else {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
                world.setBlockState(base.add(dx, 4, dz), Blocks.DEEPSLATE_TILE_SLAB.getDefaultState(), 2);
            }
        }
        for (int dy = 4; dy <= 6; dy++) {
            world.setBlockState(base.add(2, dy, 1), Blocks.DEEPSLATE_BRICKS.getDefaultState(), 2);
        }
        world.setBlockState(base.add(2, 7, 1), Blocks.CAMPFIRE.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, -2), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(0, 1, -2), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, 1), Blocks.BLAST_FURNACE.getDefaultState(), 2);
        world.setBlockState(base.add(1, 0, 1), Blocks.ANVIL.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, 1), AetherCoreMod.QUENCHING_TROUGH.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, 1), AetherTechMod.REPAIR_PEDESTAL.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, -1), Blocks.SMITHING_TABLE.getDefaultState(), 2);
        world.setBlockState(base.add(0, 3, 0), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        fillEarlyChest(world, base.add(2, 0, -1), rand);
        spawnNpc(world, RelicRuinMod.WANDERING_ARTIFICER, base.add(0, 0, 0));
    }

    // 3. Scholar's Arcane Observatory (学者魔导观测塔)
    private void buildScholarObservatory(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), Blocks.STONE_BRICKS);
                boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int dy = 0; dy <= 6; dy++) {
                    if (wall) {
                        boolean amethystWin = (dy == 2 || dy == 5) && (dx == 0 || dz == 0);
                        world.setBlockState(base.add(dx, dy, dz), amethystWin ? Blocks.AMETHYST_BLOCK.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState(), 2);
                    } else {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
                world.setBlockState(base.add(dx, 7, dz), Blocks.PURPUR_SLAB.getDefaultState(), 2);
            }
        }
        world.setBlockState(base.add(0, 8, 0), Blocks.AMETHYST_BLOCK.getDefaultState(), 2);
        world.setBlockState(base.add(0, 9, 0), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, -2), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(0, 1, -2), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(-1, 0, 1), Blocks.BOOKSHELF.getDefaultState(), 2);
        world.setBlockState(base.add(-1, 1, 1), Blocks.BOOKSHELF.getDefaultState(), 2);
        world.setBlockState(base.add(1, 0, 1), Blocks.BOOKSHELF.getDefaultState(), 2);
        world.setBlockState(base.add(1, 1, 1), Blocks.BOOKSHELF.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, 1), Blocks.LECTERN.getDefaultState(), 2);
        world.setBlockState(base.add(1, 0, -1), Blocks.BREWING_STAND.getDefaultState(), 2);
        world.setBlockState(base.add(0, 5, 0), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        fillMidChest(world, base.add(-1, 0, -1), rand);
        spawnNpc(world, RelicRuinMod.ARCANE_SCHOLAR, base.add(0, 0, 0));
    }

    // 4. Overgrown Ranger Camp (林间斥候营地)
    private void buildRangerCamp(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx * dx + dz * dz <= 11) {
                    buildFoundation(world, base.add(dx, -1, dz), Blocks.COARSE_DIRT);
                    for (int dy = 0; dy <= 3; dy++) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
            }
        }
        world.setBlockState(base, Blocks.CAMPFIRE.getDefaultState(), 2);
        world.setBlockState(base.add(-1, 0, 2), Blocks.OAK_LOG.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, -2), Blocks.OAK_LOG.getDefaultState(), 2);
        for (int dz = -1; dz <= 1; dz++) {
            world.setBlockState(base.add(2, 0, dz), Blocks.GREEN_WOOL.getDefaultState(), 2);
            world.setBlockState(base.add(2, 1, dz), Blocks.GREEN_WOOL.getDefaultState(), 2);
            world.setBlockState(base.add(3, 0, dz), Blocks.GREEN_WOOL.getDefaultState(), 2);
            world.setBlockState(base.add(1, 2, dz), Blocks.GREEN_CARPET.getDefaultState(), 2);
        }
        world.setBlockState(base.add(-2, 0, 1), Blocks.HAY_BLOCK.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, 0), Blocks.CRAFTING_TABLE.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 1, 1), Blocks.LANTERN.getDefaultState(), 2);
        fillEarlyChest(world, base.add(-2, 0, -1), rand);
        spawnNpc(world, RelicRuinMod.FRONTIER_RANGER, base.add(-1, 0, 0));
    }

    // 5. Frontier Supply Outpost (边境补给驿站)
    private void buildFrontierOutpost(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), (Math.abs(dx) == 4 || Math.abs(dz) == 4) ? AetherCoreMod.ASH_BRICK_BLOCK : Blocks.COBBLESTONE);
                for (int dy = 0; dy <= 4; dy++) {
                    world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                }
                boolean edge = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                boolean gate = (dx == 0 || dz == 0);
                if (edge && !gate) {
                    world.setBlockState(base.add(dx, 0, dz), Blocks.OAK_FENCE.getDefaultState(), 2);
                }
            }
        }
        for (int[] c : new int[][]{{4, 4}, {-4, 4}, {4, -4}, {-4, -4}}) {
            for (int dy = 0; dy <= 3; dy++) {
                world.setBlockState(base.add(c[0], dy, c[1]), Blocks.SPRUCE_LOG.getDefaultState(), 2);
            }
            world.setBlockState(base.add(c[0], 4, c[1]), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                world.setBlockState(base.add(dx, 3, dz), Blocks.SPRUCE_SLAB.getDefaultState(), 2);
            }
        }
        world.setBlockState(base.add(0, 0, 0), AetherTechMod.REPAIR_PEDESTAL.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, 2), Blocks.ANVIL.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, 2), Blocks.BLAST_FURNACE.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, -2), AetherCoreMod.AETHER_WAYSTONE.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, -2), WildsPerilMod.FRONTIER_BRAZIER.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, 2), AetherCoreMod.BOUNTY_BOARD.getDefaultState(), 2);
        fillEarlyChest(world, base.add(-2, 0, -2), rand);
        spawnNpc(world, RelicRuinMod.WANDERING_ARTIFICER, base.add(1, 0, 0));
        spawnNpc(world, RelicRuinMod.FRONTIER_RANGER, base.add(-1, 0, 0));
    }

    // 6. NEW v6.1: Ruined Frontier Hamlet (荒废边陲村落聚集地) — Cohesive ruined medieval cluster!
    private void buildRuinedHamlet(StructureWorldAccess world, BlockPos base, Random rand) {
        // Central dried stone well + courtyard cobble
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                if (dx * dx + dz * dz <= 28) {
                    Block floor = rand.nextFloat() < 0.35f ? Blocks.MOSSY_COBBLESTONE : (rand.nextFloat() < 0.6f ? Blocks.COBBLESTONE : Blocks.COARSE_DIRT);
                    buildFoundation(world, base.add(dx, -1, dz), floor);
                    for (int dy = 0; dy <= 4; dy++) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
            }
        }
        // Central well
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) {
                    world.setBlockState(base.add(0, -1, 0), Blocks.WATER.getDefaultState(), 2);
                } else {
                    world.setBlockState(base.add(dx, 0, dz), Blocks.MOSSY_COBBLESTONE.getDefaultState(), 2);
                }
            }
        }
        // Ruined cottage A (west side) + Ruined smithy B (east side)
        for (int offsetX : new int[]{-4, 4}) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 0; dy <= 2; dy++) {
                    if (rand.nextFloat() > 0.25f) {
                        world.setBlockState(base.add(offsetX, dy, dz), (dy == 0 ? Blocks.COBBLESTONE : Blocks.OAK_PLANKS).getDefaultState(), 2);
                    }
                }
            }
            world.setBlockState(base.add(offsetX, 0, -2), Blocks.SPRUCE_LOG.getDefaultState(), 2);
            world.setBlockState(base.add(offsetX, 1, -2), Blocks.SPRUCE_LOG.getDefaultState(), 2);
            world.setBlockState(base.add(offsetX, 0, 2), Blocks.SPRUCE_LOG.getDefaultState(), 2);
            world.setBlockState(base.add(offsetX, 1, 2), Blocks.SPRUCE_LOG.getDefaultState(), 2);
        }
        world.setBlockState(base.add(3, 0, 0), Blocks.COBWEB.getDefaultState(), 2);
        world.setBlockState(base.add(-3, 0, 1), Blocks.BARREL.getDefaultState(), 2);
        world.setBlockState(base.add(3, 0, -1), Blocks.ANVIL.getDefaultState(), 2);
        fillEarlyChest(world, base.add(-3, 0, -1), rand);
        fillMidChest(world, base.add(3, 0, 1), rand);
    }

    // 7. Ruined Aether Watchtower (苍穹废墟哨塔)
    private void buildWatchtower(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), RelicRuinMod.RUIN_STONE_BRICKS);
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int dy = 0; dy <= 7; dy++) {
                    world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                }
                if (edge) {
                    int h = 5 + rand.nextInt(3);
                    for (int dy = 0; dy < h; dy++) {
                        if (rand.nextFloat() > 0.14f) {
                            world.setBlockState(base.add(dx, dy, dz), RelicRuinMod.RUIN_STONE_BRICKS.getDefaultState(), 2);
                        }
                    }
                }
            }
        }
        world.setBlockState(base.add(0, 0, -2), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(0, 1, -2), Blocks.AIR.getDefaultState(), 2);
        fillMidChest(world, base.add(0, 0, 0), rand);
        world.setBlockState(base.add(1, 0, 1), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
    }

    // 8. Sunken Arcane Sanctum (沉没魔导圣殿)
    private void buildArcaneSanctum(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx * dx + dz * dz <= 11) {
                    buildFoundation(world, base.add(dx, -1, dz), RelicRuinMod.RUIN_STONE_BRICKS);
                    for (int dy = 0; dy <= 4; dy++) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
            }
        }
        world.setBlockState(base, ArcaneForgeMod.RUNIC_ALTAR.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, 0), ArcaneForgeMod.ARCANE_PEDESTAL.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, 0), ArcaneForgeMod.ARCANE_PEDESTAL.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, 2), ArcaneForgeMod.ARCANE_PEDESTAL.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, -2), ArcaneForgeMod.ARCANE_PEDESTAL.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, -2), Blocks.SOUL_LANTERN.getDefaultState(), 2);
        fillMidChest(world, base.add(2, 0, 2), rand);
    }

    // 9. Obsidian Citadel Boss Arena (黑曜石大型征召竞技场 — 19x19 圆形场地 + 4座高耸攻击石柱)
    private void buildCitadelAltar(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -9; dx <= 9; dx++) {
            for (int dz = -9; dz <= 9; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq <= 85) {
                    Block floor = (distSq <= 9 || distSq >= 68) ? Blocks.OBSIDIAN : RelicRuinMod.RUIN_STONE_BRICKS;
                    buildFoundation(world, base.add(dx, -1, dz), floor);
                    for (int dy = 0; dy <= 8; dy++) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                    // Low crenellated rim around outer perimeter
                    if (distSq >= 72 && (Math.abs(dx) + Math.abs(dz)) % 2 == 0) {
                        world.setBlockState(base.add(dx, 0, dz), Blocks.POLISHED_BLACKSTONE_BRICK_WALL.getDefaultState(), 2);
                    }
                }
            }
        }
        // 4 towering Obelisk Pillars at (±7, ±7) — protected & attacking during Boss fights!
        for (int[] c : new int[][]{{7, 7}, {-7, 7}, {7, -7}, {-7, -7}}) {
            for (int dy = 0; dy < 5; dy++) {
                Block b = (dy == 0 || dy == 4) ? Blocks.CRYING_OBSIDIAN : RelicRuinMod.RUIN_STONE_BRICKS;
                world.setBlockState(base.add(c[0], dy, c[1]), b.getDefaultState(), 2);
            }
            world.setBlockState(base.add(c[0], 5, c[1]), Blocks.OBSIDIAN.getDefaultState(), 2);
            world.setBlockState(base.add(c[0], 6, c[1]), Blocks.SOUL_LANTERN.getDefaultState(), 2);
        }
        world.setBlockState(base, RelicRuinMod.BOSS_SUMMON_ALTAR.getDefaultState(), 2);
        fillMidChest(world, base.add(5, 0, 0), rand);
    }

    // 10. Ashen Knight's Crypt (焦炎骑士古墓 — Dormant Boss anchored to crypt!)
    private void buildAshenCrypt(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), Blocks.POLISHED_BASALT);
                boolean wall = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                for (int dy = 0; dy <= 4; dy++) {
                    if (wall) {
                        world.setBlockState(base.add(dx, dy, dz), (dy == 0 ? Blocks.BLACKSTONE : AetherCoreMod.ASH_BRICK_BLOCK).getDefaultState(), 2);
                    } else {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
                if (Math.abs(dx) == 4 || Math.abs(dz) == 4 || (Math.abs(dx) <= 1 && Math.abs(dz) <= 1)) {
                    world.setBlockState(base.add(dx, 5, dz), Blocks.BLACKSTONE_SLAB.getDefaultState(), 2);
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            world.setBlockState(base.add(dx, 0, -4), Blocks.AIR.getDefaultState(), 2);
            world.setBlockState(base.add(dx, 1, -4), Blocks.AIR.getDefaultState(), 2);
            world.setBlockState(base.add(dx, 2, -4), Blocks.AIR.getDefaultState(), 2);
        }
        world.setBlockState(base.add(-3, 1, 3), Blocks.SOUL_LANTERN.getDefaultState(), 2);
        world.setBlockState(base.add(3, 1, 3), Blocks.SOUL_LANTERN.getDefaultState(), 2);
        fillMidChest(world, base.add(-3, 0, 3), rand);
        fillMidChest(world, base.add(3, 0, 3), rand);
        var knight = RelicRuinMod.ASHEN_KNIGHT.create(world.toServerWorld());
        if (knight != null) {
            BlockPos spawnPos = base.add(0, 0, 1);
            knight.refreshPositionAndAngles(spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5, 0, 0);
            knight.setHomePos(spawnPos);
            world.spawnEntity(knight);
        }
    }

    // 11. Ancient Aether Vault (古代魔导宝库)
    private void buildAncientVault(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), Blocks.DEEPSLATE_BRICKS);
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                for (int dy = 0; dy <= 4; dy++) {
                    if (wall) {
                        world.setBlockState(base.add(dx, dy, dz), (dy == 2 && (dx == 0 || dz == 0) ? Blocks.IRON_BARS : Blocks.DEEPSLATE_BRICKS).getDefaultState(), 2);
                    } else {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
                world.setBlockState(base.add(dx, 5, dz), Blocks.DEEPSLATE_TILE_SLAB.getDefaultState(), 2);
            }
        }
        world.setBlockState(base.add(0, 0, -3), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(0, 1, -3), Blocks.AIR.getDefaultState(), 2);
        world.setBlockState(base.add(0, 4, 0), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, 2), AetherTechMod.REPAIR_PEDESTAL.getDefaultState(), 2);
        fillMidChest(world, base.add(-2, 0, 2), rand);
        fillMidChest(world, base.add(2, 0, 2), rand);
        for (int sx : new int[]{-1, 1}) {
            var guard = WildsPerilMod.RUSTED_AUTOMATON.create(world.toServerWorld());
            if (guard != null) {
                guard.setPersistent();
                guard.refreshPositionAndAngles(base.getX() + sx + 0.5, base.getY(), base.getZ() + 0.5, 0, 0);
                world.spawnEntity(guard);
            }
        }
    }

    // 12. Frontier Bounty Plaza (荒野悬赏广场)
    private void buildBountyPlaza(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                if (dx * dx + dz * dz <= 20) {
                    buildFoundation(world, base.add(dx, -1, dz), (Math.abs(dx) + Math.abs(dz)) % 2 == 0 ? Blocks.STONE_BRICKS : AetherCoreMod.ASH_BRICK_BLOCK);
                    for (int dy = 0; dy <= 4; dy++) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
            }
        }
        for (int[] c : new int[][]{{3, 3}, {-3, 3}, {3, -3}, {-3, -3}}) {
            world.setBlockState(base.add(c[0], 0, c[1]), Blocks.STONE_BRICK_WALL.getDefaultState(), 2);
            world.setBlockState(base.add(c[0], 1, c[1]), Blocks.STONE_BRICK_WALL.getDefaultState(), 2);
            world.setBlockState(base.add(c[0], 2, c[1]), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        }
        world.setBlockState(base.add(0, 0, 0), WildsPerilMod.FRONTIER_BRAZIER.getDefaultState(), 2);
        world.setBlockState(base.add(0, 0, -3), AetherCoreMod.AETHER_WAYSTONE.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, 2), AetherTechMod.AETHER_MAGNET_PEDESTAL.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, -2), AetherCoreMod.BOUNTY_BOARD.getDefaultState(), 2);
        fillEarlyChest(world, base.add(2, 0, 1), rand);
        spawnNpc(world, RelicRuinMod.WANDERING_ARTIFICER, base.add(-2, 0, 0));
        spawnNpc(world, RelicRuinMod.FRONTIER_RANGER, base.add(2, 0, 0));
        spawnNpc(world, RelicRuinMod.ARCANE_SCHOLAR, base.add(0, 0, 2));
    }

    // 13. NEW v6.3: Roadside Wrecked Caravan (野外失事商队/废弃马车)
    private void buildWreckedCaravan(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), rand.nextFloat() < 0.5f ? Blocks.COARSE_DIRT : Blocks.GRAVEL);
                for (int dy = 0; dy <= 3; dy++) {
                    world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
        // Wooden wagon bed & wheels
        for (int dx = -2; dx <= 2; dx++) {
            world.setBlockState(base.add(dx, 0, 0), Blocks.DARK_OAK_SLAB.getDefaultState(), 2);
            world.setBlockState(base.add(dx, 0, 1), Blocks.SPRUCE_PLANKS.getDefaultState(), 2);
        }
        world.setBlockState(base.add(-2, 0, -1), Blocks.DARK_OAK_FENCE.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, -1), Blocks.DARK_OAK_FENCE.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, 2), Blocks.DARK_OAK_FENCE.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, 2), Blocks.DARK_OAK_FENCE.getDefaultState(), 2);
        // Broken canvas canopy & spilled cargo
        world.setBlockState(base.add(-1, 1, 1), Blocks.WHITE_WOOL.getDefaultState(), 2);
        world.setBlockState(base.add(0, 2, 1), Blocks.WHITE_WOOL.getDefaultState(), 2);
        world.setBlockState(base.add(1, 1, 1), Blocks.COBWEB.getDefaultState(), 2);
        world.setBlockState(base.add(-3, 0, 1), Blocks.BARREL.getDefaultState(), 2);
        world.setBlockState(base.add(3, 0, 0), Blocks.HAY_BLOCK.getDefaultState(), 2);
        world.setBlockState(base.add(-3, 1, 1), Blocks.LANTERN.getDefaultState(), 2);
        fillEarlyChest(world, base.add(0, 1, 0), rand);
        var raider = WildsPerilMod.ASH_STALKER.create(world.toServerWorld());
        if (raider != null) {
            raider.refreshPositionAndAngles(base.getX() + 2.5, base.getY(), base.getZ() - 1.5, 0, 0);
            world.spawnEntity(raider);
        }
    }

    // 14. NEW v6.3: Fortified Border Watchpost (边防石木哨卡)
    private void buildBorderWatchpost(StructureWorldAccess world, BlockPos base, Random rand) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                buildFoundation(world, base.add(dx, -1, dz), Blocks.COBBLESTONE);
                boolean edge = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                for (int dy = 0; dy <= 5; dy++) {
                    if (corner) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.SPRUCE_LOG.getDefaultState(), 2);
                    } else if (dy == 4) {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.OAK_PLANKS.getDefaultState(), 2);
                    } else if (dy == 5 && edge) {
                        world.setBlockState(base.add(dx, dy, dz), (Math.abs(dx) + Math.abs(dz)) % 2 == 0 ? Blocks.COBBLESTONE_WALL.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
                    } else if (edge && dy <= 3) {
                        boolean gate = (dx == 0 && dz == -3 && dy <= 1);
                        boolean win = (dy == 2 && (dx == 0 || dz == 0));
                        world.setBlockState(base.add(dx, dy, dz), gate ? Blocks.AIR.getDefaultState() : (win ? Blocks.OAK_FENCE : Blocks.STONE_BRICKS).getDefaultState(), 2);
                    } else {
                        world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                    }
                }
            }
        }
        world.setBlockState(base.add(3, 6, 3), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        world.setBlockState(base.add(-3, 6, -3), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
        world.setBlockState(base.add(0, 5, 0), AetherCoreMod.WAR_BANNER.getDefaultState(), 2);
        world.setBlockState(base.add(-2, 0, 2), Blocks.CRAFTING_TABLE.getDefaultState(), 2);
        world.setBlockState(base.add(2, 0, 2), Blocks.FURNACE.getDefaultState(), 2);
        fillEarlyChest(world, base.add(0, 0, 2), rand);
        spawnNpc(world, RelicRuinMod.FRONTIER_RANGER, base.add(0, 0, 0));
    }
}
