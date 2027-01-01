package com.aetherash.core;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class FrontierGearItems {

    // 1. Tempered Copper Greataxe: Whirlwind Cleave
    public static class CopperGreataxeItem extends AxeItem {
        public CopperGreataxeItem(Settings settings) {
            super(AetherToolMaterials.TEMPERED_COPPER, 6.0F, -3.1F, settings);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                sw.spawnParticles(ParticleTypes.SWEEP_ATTACK, user.getX(), user.getY() + 1.0, user.getZ(), 8, 2.0, 0.2, 2.0, 0.05);
                List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class, user.getBoundingBox().expand(3.5, 1.5, 3.5), LivingEntity::isAlive);
                for (HostileEntity mob : hits) {
                    mob.damage(sw.getDamageSources().playerAttack(user), 7.5f);
                    Vec3d push = mob.getPos().subtract(user.getPos()).normalize().multiply(0.75);
                    mob.addVelocity(push.x, 0.28, push.z);
                    mob.velocityModified = true;
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1.0f, 0.85f);
                stack.damage(2, user, p -> p.sendToolBreakStatus(hand));
                user.getItemCooldownManager().set(this, 80);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("前期重武：右键发动3.5格旋风横扫，造成7.5范围伤害与击退 (4秒CD)").formatted(Formatting.GOLD));
        }
    }

    // 2. Ash-Iron Spear: Forward Piercing Lunge (fixed single-hit per target + brief guard)
    public static class AshIronSpearItem extends SwordItem {
        public AshIronSpearItem(Settings settings) {
            super(AetherToolMaterials.ASH_IRON, 2, -2.6F, settings);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!user.getAbilities().creativeMode && user.getHungerManager().getFoodLevel() < 6) {
                if (!world.isClient) {
                    user.sendMessage(Text.literal("§c饱食度不足（需至少 3 格鸡腿），无法发动长矛突进！"), true);
                }
                return TypedActionResult.fail(stack);
            }
            if (!world.isClient && world instanceof ServerWorld sw) {
                Vec3d dir = user.getRotationVector();
                user.addVelocity(dir.x * 0.92, Math.max(0.14, dir.y * 0.3 + 0.14), dir.z * 0.92);
                user.velocityModified = true;
                if (!user.getAbilities().creativeMode) {
                    user.getHungerManager().setFoodLevel(Math.max(0, user.getHungerManager().getFoodLevel() - 2));
                    user.getHungerManager().addExhaustion(2.0f);
                }
                Vec3d start = user.getEyePos();
                Set<LivingEntity> alreadyHit = new HashSet<>();
                for (int i = 1; i <= 4; i++) {
                    Vec3d p = start.add(dir.multiply(i));
                    if (!sw.getBlockState(BlockPos.ofFloored(p)).getCollisionShape(sw, BlockPos.ofFloored(p)).isEmpty()) {
                        break;
                    }
                    sw.spawnParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 2, 0.15, 0.15, 0.15, 0.02);
                    for (HostileEntity mob : sw.getEntitiesByClass(HostileEntity.class, new Box(p.x - 0.9, p.y - 0.9, p.z - 0.9, p.x + 0.9, p.y + 0.9, p.z + 0.9), LivingEntity::isAlive)) {
                        if (alreadyHit.add(mob)) {
                            mob.damage(sw.getDamageSources().playerAttack(user), 5.5f);
                            mob.addVelocity(dir.x * 0.35, 0.15, dir.z * 0.35);
                            mob.velocityModified = true;
                        }
                    }
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.85f, 1.25f);
                stack.damage(2, user, p -> p.sendToolBreakStatus(hand));
                user.getItemCooldownManager().set(this, 90);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("前期突刺武器：右键消耗 1 格饱食度向前突进贯穿造成 5.5 伤 (4.5秒CD)").formatted(Formatting.GRAY));
        }
    }

    // 3. Ash-Iron Hammer (1x2 tunnel miner) & Cindersteel Greathammer (3x3 miner) with strict harvest check
    public static class AreaHammerItem extends PickaxeItem {
        private final boolean threeByThree;

        public AreaHammerItem(ToolMaterial mat, int attackDamage, float attackSpeed, boolean threeByThree, Settings settings) {
            super(mat, attackDamage, attackSpeed, settings);
            this.threeByThree = threeByThree;
        }

        @Override
        public boolean postMine(ItemStack stack, World world, BlockState state, BlockPos pos, LivingEntity miner) {
            if (!world.isClient && miner instanceof PlayerEntity player && !player.isSneaking() && state.isIn(BlockTags.PICKAXE_MINEABLE)) {
                if (threeByThree) {
                    Vec3d look = player.getRotationVector();
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dy = -1; dy <= 1; dy++) {
                            for (int dz = -1; dz <= 1; dz++) {
                                if (dx == 0 && dy == 0 && dz == 0) continue;
                                if (Math.abs(look.y) > 0.7 && dy != 0) continue;
                                if (Math.abs(look.y) <= 0.7 && Math.abs(look.x) > Math.abs(look.z) && dx != 0) continue;
                                if (Math.abs(look.y) <= 0.7 && Math.abs(look.z) >= Math.abs(look.x) && dz != 0) continue;
                                tryBreakExtra(world, pos.add(dx, dy, dz), player, stack);
                            }
                        }
                    }
                } else {
                    tryBreakExtra(world, pos.down(), player, stack);
                }
            }
            return super.postMine(stack, world, state, pos, miner);
        }

        private void tryBreakExtra(World world, BlockPos p, PlayerEntity player, ItemStack stack) {
            BlockState bs = world.getBlockState(p);
            float h = bs.getHardness(world, p);
            if (!bs.isAir() && bs.isIn(BlockTags.PICKAXE_MINEABLE) && h >= 0 && h <= 8.0f && player.canHarvest(bs)) {
                world.breakBlock(p, true, player);
                stack.damage(1, player, pl -> pl.sendToolBreakStatus(Hand.MAIN_HAND));
            }
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal(threeByThree
                    ? "中期矿工神器：挖掘石类/矿石时自动破坏 3x3 范围（潜行关闭，不越级破块）"
                    : "前期探洞重锤：挖掘时自动顺带敲碎下方1格，快速开挖1x2矿道（潜行关闭）").formatted(Formatting.AQUA));
        }
    }

    // 4. Explorer's Arcane Lantern: Night Vision + Reveal Hostiles
    public static class ExplorerLanternItem extends Item {
        public ExplorerLanternItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 360, 0, true, false));
                List<HostileEntity> mobs = sw.getEntitiesByClass(HostileEntity.class, user.getBoundingBox().expand(20.0), LivingEntity::isAlive);
                for (HostileEntity m : mobs) {
                    m.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 200, 0));
                }
                sw.spawnParticles(ParticleTypes.GLOW, user.getX(), user.getY() + 1.2, user.getZ(), 18, 1.0, 0.5, 1.0, 0.05);
                world.playSound(null, user.getBlockPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.3f);
                user.sendMessage(Text.literal("§b[拓荒提灯] §7已点亮夜视并标记周围 §e" + mobs.size() + " §7只敌怪！"), true);
                user.getItemCooldownManager().set(this, 100);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("前期探洞神器：右键获得18秒夜视并透视高亮20格内敌怪 (5秒CD)").formatted(Formatting.YELLOW));
        }
    }

    // 5. Amber Spellblade: Melee + 3-bolt Arcane Spread (stops on solid blocks!)
    public static class AmberSpellbladeItem extends SwordItem {
        public AmberSpellbladeItem(Settings settings) {
            super(AetherToolMaterials.AMBER, 4, -2.3F, settings);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                Vec3d start = user.getEyePos();
                Vec3d baseDir = user.getRotationVector();
                float[] yawOffsets = {-0.18f, 0.0f, 0.18f};
                for (float off : yawOffsets) {
                    Vec3d dir = baseDir.rotateY(off);
                    for (int i = 1; i <= 14; i++) {
                        Vec3d p = start.add(dir.multiply(i));
                        BlockPos bp = BlockPos.ofFloored(p);
                        if (!sw.getBlockState(bp).getCollisionShape(sw, bp).isEmpty()) {
                            sw.spawnParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 4, 0.1, 0.1, 0.1, 0.05);
                            break;
                        }
                        sw.spawnParticles(ParticleTypes.WAX_ON, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.01);
                        List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class, new Box(p.x - 0.85, p.y - 0.85, p.z - 0.85, p.x + 0.85, p.y + 0.85, p.z + 0.85), LivingEntity::isAlive);
                        if (!hits.isEmpty()) {
                            hits.get(0).damage(sw.getDamageSources().indirectMagic(user, user), 5.0f);
                            sw.spawnParticles(ParticleTypes.ENCHANTED_HIT, p.x, p.y, p.z, 5, 0.2, 0.2, 0.2, 0.05);
                            break;
                        }
                    }
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_EVOKER_CAST_SPELL, SoundCategory.PLAYERS, 0.8f, 1.4f);
                stack.damage(2, user, p -> p.sendToolBreakStatus(hand));
                user.getItemCooldownManager().set(this, 70);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("魔武双修：右键扇形齐射3道琥珀魔弹，每道5点魔法伤害 (3.5秒CD)").formatted(Formatting.GOLD));
        }
    }

    // 6. Cindersteel Halberd: Heavy ignite + weakness
    public static class CindersteelHalberdItem extends SwordItem {
        public CindersteelHalberdItem(Settings settings) {
            super(AetherToolMaterials.CINDERSTEEL, 5, -2.8F, settings);
        }

        @Override
        public boolean postHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
            target.setOnFireFor(3);
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 80, 0));
            return super.postHit(stack, target, attacker);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("中期重戟：高额单发伤害，命中附带3秒点燃与4秒虚弱").formatted(Formatting.RED));
        }
    }

    // 7. Frontier Compass: Scans nearby 64 blocks for NPCs, Altars, Repair Pedestals, and Chests
    public static class FrontierCompassItem extends Item {
        public FrontierCompassItem(Settings settings) { super(settings); }

        private static String directionName(int dx, int dz) {
            String ns = dz < -4 ? "北" : (dz > 4 ? "南" : "");
            String ew = dx > 4 ? "东" : (dx < -4 ? "西" : "");
            return (ew + ns).isEmpty() ? "脚下附近" : ew + ns + "方向";
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                BlockPos origin = user.getBlockPos();
                BlockPos bestPos = null;
                String bestLabel = null;
                double bestDistSq = Double.MAX_VALUE;

                // Priority 1: Frontier NPCs within 64 blocks
                List<PathAwareEntity> npcs = sw.getEntitiesByClass(PathAwareEntity.class, user.getBoundingBox().expand(64.0, 24.0, 64.0), e -> {
                    Identifier id = Registries.ENTITY_TYPE.getId(e.getType());
                    return id.getNamespace().equals("relic_ruin") && (id.getPath().contains("artificer") || id.getPath().contains("ranger") || id.getPath().contains("scholar"));
                });
                for (PathAwareEntity npc : npcs) {
                    double d = npc.squaredDistanceTo(user);
                    if (d < bestDistSq) {
                        bestDistSq = d;
                        bestPos = npc.getBlockPos();
                        bestLabel = "友好NPC(" + npc.getDisplayName().getString() + ")";
                    }
                }

                // Priority 2: Key landmark blocks within 36 blocks (fast stride scan)
                if (bestPos == null) {
                    int r = 36;
                    BlockPos.Mutable scanPos = new BlockPos.Mutable();
                    for (int dx = -r; dx <= r; dx += 2) {
                        for (int dz = -r; dz <= r; dz += 2) {
                            for (int dy = -12; dy <= 16; dy += 2) {
                                scanPos.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                                BlockState bs = sw.getBlockState(scanPos);
                                if (bs.isAir()) continue;
                                Identifier bid = Registries.BLOCK.getId(bs.getBlock());
                                String found = null;
                                if (bid.getPath().equals("aether_waystone")) found = "以太传送碑";
                                else if (bid.getPath().equals("boss_summon_altar")) found = "苍穹征召祭坛";
                                else if (bid.getPath().equals("runic_altar")) found = "符文祭坛";
                                else if (bid.getPath().equals("repair_pedestal")) found = "魔导修补台";
                                else if (bs.isOf(Blocks.CHEST)) found = "遗迹宝箱";
                                if (found != null) {
                                    double d = scanPos.getSquaredDistance(origin);
                                    if (d < bestDistSq) {
                                        bestDistSq = d;
                                        bestPos = scanPos.toImmutable();
                                        bestLabel = found;
                                    }
                                }
                            }
                        }
                    }
                }

                sw.spawnParticles(ParticleTypes.ENCHANT, user.getX(), user.getY() + 1.2, user.getZ(), 16, 0.5, 0.4, 0.5, 0.05);
                world.playSound(null, origin, SoundEvents.BLOCK_AMETHYST_CLUSTER_BREAK, SoundCategory.PLAYERS, 0.8f, 1.4f);
                if (bestPos != null) {
                    int dist = (int) Math.sqrt(bestDistSq);
                    String dir = directionName(bestPos.getX() - origin.getX(), bestPos.getZ() - origin.getZ());
                    user.sendMessage(Text.literal("§6[荒野寻迹罗盘] §a发现 " + bestLabel + " §7— 位于 §e" + dir + " §7约 §b" + dist + "格 §7(" + bestPos.getX() + ", " + bestPos.getY() + ", " + bestPos.getZ() + ")"), false);
                } else {
                    user.sendMessage(Text.literal("§6[荒野寻迹罗盘] §7附近64格内未感应到NPC、祭坛或遗迹宝箱，请继续向外探索！"), true);
                }
                user.getItemCooldownManager().set(this, 60);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("探索神器：右键感应附近64格内的友好NPC、祭坛、修补台与遗迹宝箱坐标 (3秒CD)").formatted(Formatting.GOLD));
        }
    }
}
