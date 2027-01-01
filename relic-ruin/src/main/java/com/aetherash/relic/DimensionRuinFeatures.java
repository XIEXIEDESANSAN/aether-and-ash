package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import com.aetherash.wilds.WildsPerilMod;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

import java.util.ArrayList;
import java.util.List;

public class DimensionRuinFeatures {
    public static class NetherWatchtowerFeature extends Feature<DefaultFeatureConfig> {
        public NetherWatchtowerFeature() { super(DefaultFeatureConfig.CODEC); }

        @Override
        public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
            StructureWorldAccess world = ctx.getWorld();
            Random rand = ctx.getRandom();
            BlockPos origin = ctx.getOrigin();

            BlockPos base = null;
            for (int y = 36; y <= 92; y++) {
                BlockPos cand = new BlockPos(origin.getX(), y, origin.getZ());
                if (world.getBlockState(cand.down()).isSolidBlock(world, cand.down())
                        && !world.getBlockState(cand.down()).isOf(Blocks.LAVA)
                        && world.getBlockState(cand).isAir()
                        && world.getBlockState(cand.up(4)).isAir()) {
                    base = cand;
                    break;
                }
            }
            if (base == null) return false;

            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    world.setBlockState(base.add(dx, -1, dz), Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState(), 2);
                    boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                    boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    for (int dy = 0; dy <= 5; dy++) {
                        if (corner) {
                            world.setBlockState(base.add(dx, dy, dz), Blocks.NETHER_BRICKS.getDefaultState(), 2);
                        } else if (dy == 5 && wall) {
                            world.setBlockState(base.add(dx, dy, dz), Blocks.NETHER_BRICK_WALL.getDefaultState(), 2);
                        } else if (dy == 4) {
                            world.setBlockState(base.add(dx, dy, dz), Blocks.POLISHED_BLACKSTONE.getDefaultState(), 2);
                        } else if (dy == 0 && wall && dx != 0 && dz != 0) {
                            world.setBlockState(base.add(dx, dy, dz), Blocks.NETHER_BRICKS.getDefaultState(), 2);
                        } else {
                            world.setBlockState(base.add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2);
                        }
                    }
                }
            }
            world.setBlockState(base.add(0, 5, 0), Blocks.SOUL_LANTERN.getDefaultState(), 2);
            world.setBlockState(base.add(0, 0, 0), Blocks.CHEST.getDefaultState(), 2);
            if (world.getBlockEntity(base) instanceof ChestBlockEntity chest) {
                List<ItemStack> items = new ArrayList<>();
                items.add(new ItemStack(AetherCoreMod.CINDERSTEEL_INGOT, 2 + rand.nextInt(3)));
                items.add(new ItemStack(Items.BLAZE_ROD, 2 + rand.nextInt(3)));
                items.add(new ItemStack(WildsPerilMod.AMBER_TONIC, 2));
                if (rand.nextFloat() < 0.45f) items.add(new ItemStack(AetherCoreMod.RALLY_FLARE, 2 + rand.nextInt(3)));
                if (rand.nextFloat() < 0.28f) items.add(new ItemStack(AetherCoreMod.NETHER_STRIDE_CHARM, 1));
                if (rand.nextFloat() < 0.18f) items.add(new ItemStack(Items.NETHERITE_SCRAP, 1));
                RuinStructureFeature.scatterLoot(chest, items, rand);
            }
            return true;
        }
    }

    public static class EndVoidObeliskFeature extends Feature<DefaultFeatureConfig> {
        public EndVoidObeliskFeature() { super(DefaultFeatureConfig.CODEC); }

        @Override
        public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
            StructureWorldAccess world = ctx.getWorld();
            Random rand = ctx.getRandom();
            BlockPos base = ctx.getOrigin();

            long distSq = (long) base.getX() * base.getX() + (long) base.getZ() * base.getZ();
            if (distSq < 260L * 260L || base.getY() < 48) return false;
            if (!world.getBlockState(base.down()).isOf(Blocks.END_STONE)) return false;

            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    world.setBlockState(base.add(dx, -1, dz), Blocks.END_STONE_BRICKS.getDefaultState(), 2);
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                        for (int dy = 0; dy <= 3; dy++) {
                            world.setBlockState(base.add(dx, dy, dz), Blocks.PURPUR_PILLAR.getDefaultState(), 2);
                        }
                        world.setBlockState(base.add(dx, 4, dz), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
                    }
                }
            }
            for (int dy = 0; dy <= 5; dy++) {
                world.setBlockState(base.add(0, dy, 0), Blocks.OBSIDIAN.getDefaultState(), 2);
            }
            world.setBlockState(base.add(0, 6, 0), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);

            BlockPos chestPos = base.add(1, 0, 0);
            world.setBlockState(chestPos, Blocks.CHEST.getDefaultState(), 2);
            if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                List<ItemStack> items = new ArrayList<>();
                items.add(new ItemStack(AetherCoreMod.VOIDGLASS_SHARD, 3 + rand.nextInt(4)));
                items.add(new ItemStack(Items.ENDER_PEARL, 4 + rand.nextInt(5)));
                items.add(new ItemStack(AetherCoreMod.AETHERIUM_INGOT, 1 + rand.nextInt(2)));
                if (rand.nextFloat() < 0.35f) items.add(new ItemStack(AetherCoreMod.VOID_ANCHOR_CHARM, 1));
                if (rand.nextFloat() < 0.25f) items.add(new ItemStack(AetherCoreMod.AETHER_CELL, 2));
                RuinStructureFeature.scatterLoot(chest, items, rand);
            }
            return true;
        }
    }

    // Underground Grotto 1: Aether Crystal Cavern (苍穹晶洞, Y = -38 ~ +9)
    public static class AetherCrystalCavernFeature extends Feature<DefaultFeatureConfig> {
        public AetherCrystalCavernFeature() { super(DefaultFeatureConfig.CODEC); }

        @Override
        public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
            StructureWorldAccess world = ctx.getWorld();
            Random rand = ctx.getRandom();
            BlockPos origin = ctx.getOrigin();
            int y = -38 + rand.nextInt(48);
            BlockPos center = new BlockPos(origin.getX(), y, origin.getZ());

            if (!world.getBlockState(center).isSolidBlock(world, center)) return false;
            if (!world.getBlockState(center.up(5)).isSolidBlock(world, center.up(5))) return false;

            int rx = 4, ry = 3, rz = 4;
            for (int dx = -rx; dx <= rx; dx++) {
                for (int dy = -ry; dy <= ry; dy++) {
                    for (int dz = -rz; dz <= rz; dz++) {
                        double norm = (dx * dx) / (double)(rx * rx)
                                + (dy * dy) / (double)(ry * ry)
                                + (dz * dz) / (double)(rz * rz);
                        BlockPos p = center.add(dx, dy, dz);
                        if (norm <= 0.68) {
                            world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
                        } else if (norm <= 1.05) {
                            float r = rand.nextFloat();
                            if (r < 0.14f) {
                                world.setBlockState(p, y < 0 ? AetherCoreMod.DEEPSLATE_AETHERIUM_ORE.getDefaultState() : AetherCoreMod.AETHERIUM_ORE.getDefaultState(), 2);
                            } else if (r < 0.36f) {
                                world.setBlockState(p, Blocks.AMETHYST_BLOCK.getDefaultState(), 2);
                            } else if (r < 0.55f) {
                                world.setBlockState(p, Blocks.CALCITE.getDefaultState(), 2);
                            } else {
                                world.setBlockState(p, Blocks.COBBLED_DEEPSLATE.getDefaultState(), 2);
                            }
                        }
                    }
                }
            }
            world.setBlockState(center.down(2), Blocks.POLISHED_DEEPSLATE.getDefaultState(), 2);
            world.setBlockState(center.up(2), AetherCoreMod.AETHER_LANTERN.getDefaultState(), 2);
            BlockPos chestPos = center.down(1);
            world.setBlockState(chestPos, Blocks.CHEST.getDefaultState(), 2);
            if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                List<ItemStack> items = new ArrayList<>();
                items.add(new ItemStack(AetherCoreMod.AETHER_SHARD, 3 + rand.nextInt(5)));
                items.add(new ItemStack(AetherCoreMod.ARCANE_AMBER, 2 + rand.nextInt(4)));
                items.add(new ItemStack(Items.AMETHYST_SHARD, 4 + rand.nextInt(6)));
                if (rand.nextFloat() < 0.50f) items.add(new ItemStack(AetherCoreMod.WAYSTONE_SCROLL, 1 + rand.nextInt(2)));
                if (rand.nextFloat() < 0.30f) items.add(new ItemStack(AetherCoreMod.EXPLORER_LANTERN, 1));
                if (rand.nextFloat() < 0.025f) items.add(new ItemStack(AetherCoreMod.NEON_CAT_BELL, 1)); // Rare 2.5%
                RuinStructureFeature.scatterLoot(chest, items, rand);
            }
            return true;
        }
    }

    // Underground Grotto 2: Ashen Mine Vault (灰烬矿道秘窟, Y = 6 ~ 33)
    public static class AshenMineVaultFeature extends Feature<DefaultFeatureConfig> {
        public AshenMineVaultFeature() { super(DefaultFeatureConfig.CODEC); }

        @Override
        public boolean generate(FeatureContext<DefaultFeatureConfig> ctx) {
            StructureWorldAccess world = ctx.getWorld();
            Random rand = ctx.getRandom();
            BlockPos origin = ctx.getOrigin();
            int y = 6 + rand.nextInt(28);
            BlockPos base = new BlockPos(origin.getX(), y, origin.getZ());

            if (!world.getBlockState(base).isSolidBlock(world, base)) return false;
            if (!world.getBlockState(base.up(5)).isSolidBlock(world, base.up(5))) return false;

            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    for (int dy = -1; dy <= 4; dy++) {
                        BlockPos p = base.add(dx, dy, dz);
                        boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                        boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                        if (dy == -1) {
                            world.setBlockState(p, Blocks.COBBLESTONE.getDefaultState(), 2);
                        } else if (dy == 4) {
                            world.setBlockState(p, (dx == 0 || dz == 0) ? Blocks.SPRUCE_PLANKS.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState(), 2);
                        } else if (corner) {
                            world.setBlockState(p, Blocks.SPRUCE_LOG.getDefaultState(), 2);
                        } else if (wall) {
                            float r = rand.nextFloat();
                            if (r < 0.12f) world.setBlockState(p, Blocks.IRON_ORE.getDefaultState(), 2);
                            else if (r < 0.24f) world.setBlockState(p, Blocks.COPPER_ORE.getDefaultState(), 2);
                            else world.setBlockState(p, Blocks.STONE_BRICKS.getDefaultState(), 2);
                        } else {
                            world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
                        }
                    }
                }
            }
            world.setBlockState(base.add(0, 3, 0), Blocks.LANTERN.getDefaultState(), 2);
            world.setBlockState(base.add(-2, 0, -2), Blocks.CRAFTING_TABLE.getDefaultState(), 2);
            world.setBlockState(base.add(-2, 0, 2), Blocks.FURNACE.getDefaultState(), 2);
            BlockPos chestPos = base.add(2, 0, 0);
            world.setBlockState(chestPos, Blocks.CHEST.getDefaultState(), 2);
            if (world.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
                List<ItemStack> items = new ArrayList<>();
                items.add(new ItemStack(AetherCoreMod.TEMPERED_COPPER_INGOT, 3 + rand.nextInt(4)));
                items.add(new ItemStack(AetherCoreMod.ASH_IRON_INGOT, 2 + rand.nextInt(4)));
                items.add(new ItemStack(WildsPerilMod.BLEED_BANDAGE, 2 + rand.nextInt(3)));
                items.add(new ItemStack(Items.TORCH, 12 + rand.nextInt(12)));
                if (rand.nextFloat() < 0.35f) items.add(new ItemStack(AetherCoreMod.ASH_IRON_HAMMER, 1));
                if (rand.nextFloat() < 0.30f) items.add(new ItemStack(AetherCoreMod.RALLY_FLARE, 2 + rand.nextInt(3)));
                RuinStructureFeature.scatterLoot(chest, items, rand);
            }
            return true;
        }
    }
}
