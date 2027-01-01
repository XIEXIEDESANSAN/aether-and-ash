package com.aetherash.tech;

import com.aetherash.core.AetherCoreMod;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.recipe.Ingredient;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class TechGadgetItems {

    public enum ThrusterArmorMaterial implements ArmorMaterial {
        INSTANCE;
        @Override public int getDurability(ArmorItem.Type type) { return 420; }
        @Override public int getProtection(ArmorItem.Type type) { return 6; }
        @Override public int getEnchantability() { return 12; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ITEM_ARMOR_EQUIP_IRON; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.ofItems(AetherCoreMod.CINDERSTEEL_INGOT); }
        @Override public String getName() { return "aether_tech:thruster"; }
        @Override public float getToughness() { return 1.0f; }
        @Override public float getKnockbackResistance() { return 0.05f; }
    }

    public static class GrapplingHookItem extends Item {
        public GrapplingHookItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                HitResult hit = user.raycast(28.0, 0.0f, false);
                if (hit.getType() == HitResult.Type.BLOCK) {
                    Vec3d start = user.getEyePos();
                    Vec3d target = hit.getPos();
                    Vec3d delta = target.subtract(start);
                    for (int i = 1; i <= 14; i++) {
                        Vec3d p = start.add(delta.multiply(i / 14.0));
                        sw.spawnParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                    }
                    Vec3d vel = delta.normalize().multiply(1.45).add(0, 0.42, 0);
                    user.setVelocity(vel);
                    user.velocityModified = true;
                    user.fallDistance = 0.0f;
                    world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_FISHING_BOBBER_RETRIEVE, SoundCategory.PLAYERS, 1.0f, 1.2f);
                    user.getItemCooldownManager().set(this, 50);
                } else {
                    user.sendMessage(Text.literal("§7钩索未命中 28 格内的方块！"), true);
                }
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("右键向28格内方块发射蒸汽钩索并高速牵引 (2.5秒CD)").formatted(Formatting.GOLD));
        }
    }

    public static class OreScannerItem extends Item {
        public OreScannerItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient) {
                BlockPos center = user.getBlockPos();
                BlockPos nearest = null;
                String nearestName = null;
                double bestDist = Double.MAX_VALUE;
                int count = 0;

                for (int dx = -16; dx <= 16; dx++) {
                    for (int dy = -12; dy <= 12; dy++) {
                        for (int dz = -16; dz <= 16; dz++) {
                            BlockPos p = center.add(dx, dy, dz);
                            Block b = world.getBlockState(p).getBlock();
                            String label = null;
                            if (b == AetherCoreMod.AETHERIUM_ORE || b == AetherCoreMod.DEEPSLATE_AETHERIUM_ORE) label = "苍穹矿石";
                            else if (b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE) label = "钻石矿石";
                            else if (b == Blocks.ANCIENT_DEBRIS) label = "远古残骸";
                            if (label != null) {
                                count++;
                                double d = center.getSquaredDistance(p);
                                if (d < bestDist) {
                                    bestDist = d;
                                    nearest = p;
                                    nearestName = label;
                                }
                            }
                        }
                    }
                }
                if (nearest != null) {
                    int dist = (int) Math.sqrt(bestDist);
                    int dy = nearest.getY() - center.getY();
                    String vert = dy > 2 ? "上方" : (dy < -2 ? "下方" : "同层");
                    user.sendMessage(Text.literal("§b[矿脉探测仪] §a发现 " + count + " 处高阶矿脉！最近: §e" + nearestName +
                            " §f(" + dist + "格, " + vert + ", X:" + nearest.getX() + " Y:" + nearest.getY() + " Z:" + nearest.getZ() + ")"), false);
                    world.playSound(null, center, SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), SoundCategory.PLAYERS, 1.0f, 1.6f);
                } else {
                    user.sendMessage(Text.literal("§b[矿脉探测仪] §7周围 16 格内未检测到苍穹/钻石/残骸矿脉。"), true);
                    world.playSound(null, center, SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), SoundCategory.PLAYERS, 0.8f, 0.7f);
                }
                user.getItemCooldownManager().set(this, 60);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("右键扫描半径16格内的苍穹矿、钻石矿与远古残骸坐标 (3秒CD)").formatted(Formatting.AQUA));
        }
    }

    public static class PulseCrossbowItem extends Item {
        public PulseCrossbowItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                boolean usedCell = false;
                if (!user.getAbilities().creativeMode) {
                    for (int i = 0; i < user.getInventory().size(); i++) {
                        ItemStack s = user.getInventory().getStack(i);
                        if (s.isOf(AetherCoreMod.AETHER_CELL)) {
                            s.decrement(1);
                            usedCell = true;
                            break;
                        }
                    }
                    if (!usedCell) {
                        boolean usedArrow = false;
                        for (int i = 0; i < user.getInventory().size(); i++) {
                            ItemStack s = user.getInventory().getStack(i);
                            if (s.isOf(Items.ARROW)) {
                                s.decrement(1);
                                usedArrow = true;
                                break;
                            }
                        }
                        if (!usedArrow) {
                            user.sendMessage(Text.literal("§c缺少弹药！需要【苍穹能量电池】或【箭矢】。"), true);
                            return TypedActionResult.fail(stack);
                        }
                    }
                } else {
                    usedCell = true;
                }

                float dmg = usedCell ? 10.5f : 7.0f;
                Vec3d start = user.getEyePos();
                Vec3d dir = user.getRotationVector();
                for (int i = 1; i <= 24; i++) {
                    Vec3d p = start.add(dir.multiply(i));
                    sw.spawnParticles(usedCell ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.CRIT, p.x, p.y, p.z, 2, 0.05, 0.05, 0.05, 0.01);
                    List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class,
                            new Box(p.x - 0.85, p.y - 0.85, p.z - 0.85, p.x + 0.85, p.y + 0.85, p.z + 0.85), LivingEntity::isAlive);
                    for (HostileEntity mob : hits) {
                        mob.damage(sw.getDamageSources().playerAttack(user), dmg);
                        mob.addVelocity(dir.x * 0.6, 0.25, dir.z * 0.6);
                        mob.velocityModified = true;
                    }
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ITEM_CROSSBOW_SHOOT, SoundCategory.PLAYERS, 1.0f, 1.4f);
                user.getItemCooldownManager().set(this, 50);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("消耗苍穹电池(10.5贯穿伤)或箭矢(7贯穿伤)发射24格脉冲射线").formatted(Formatting.AQUA));
        }
    }

    public static class AetherThrusterPackItem extends ArmorItem {
        public AetherThrusterPackItem(Settings settings) {
            super(ThrusterArmorMaterial.INSTANCE, Type.CHESTPLATE, settings);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("穿戴后在空中按住潜行(Shift)即可启动苍穹喷射推进与缓降").formatted(Formatting.GOLD));
        }
    }
}
