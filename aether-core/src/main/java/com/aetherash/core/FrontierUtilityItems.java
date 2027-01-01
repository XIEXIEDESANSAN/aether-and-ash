package com.aetherash.core;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.ScreenHandlerContext;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class FrontierUtilityItems {

    // 1. Portable Workbench: Right-click opens Crafting Table GUI anywhere!
    public static class PortableWorkbenchItem extends Item {
        public PortableWorkbenchItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient) {
                user.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                        (syncId, inv, player) -> new CraftingScreenHandler(syncId, inv, ScreenHandlerContext.create(world, player.getBlockPos())) {
                            @Override public boolean canUse(PlayerEntity p) { return true; }
                        },
                        Text.literal("随身魔导工匠包")
                ));
                world.playSound(null, user.getBlockPos(), SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, SoundCategory.PLAYERS, 0.8f, 1.2f);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("随身工具：右键在野外随时打开 3x3 工作台界面").formatted(Formatting.GOLD));
        }
    }

    // 2. Aether Recall Stone: Reusable 8-charge Waystone teleporter (repairable on Repair Pedestal!)
    public static class AetherRecallStoneItem extends Item {
        public AetherRecallStoneItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                if (stack.getDamage() >= stack.getMaxDamage() - 1 && !sp.getAbilities().creativeMode) {
                    sp.sendMessage(Text.literal("§c[以太回城石] 充能耗尽！请放在【魔导修补台】上充能修复。"), true);
                    return TypedActionResult.fail(stack);
                }
                ServerWorld overworld = sw.getServer().getOverworld();
                if (overworld == null) return TypedActionResult.fail(stack);
                BlockPos target = WaystoneState.get(overworld).getBound(sp.getUuid());
                if (target == null || !overworld.getBlockState(target).isOf(AetherCoreMod.AETHER_WAYSTONE)) {
                    sp.sendMessage(Text.literal("§c[以太回城石] 请先右键一座【以太传送碑】绑定传送锚点！"), true);
                    return TypedActionResult.fail(stack);
                }
                sw.spawnParticles(ParticleTypes.PORTAL, sp.getX(), sp.getY() + 1.0, sp.getZ(), 28, 0.4, 0.6, 0.4, 0.08);
                sp.teleport(overworld, target.getX() + 0.5, target.getY() + 1.1, target.getZ() + 0.5, sp.getYaw(), sp.getPitch());
                overworld.spawnParticles(ParticleTypes.END_ROD, target.getX() + 0.5, target.getY() + 1.2, target.getZ() + 0.5, 25, 0.5, 0.8, 0.5, 0.05);
                overworld.playSound(null, target, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1.0f, 1.2f);
                sp.sendMessage(Text.literal("§b[以太回城石] §a已安全回传至以太传送碑！"), true);
                if (!sp.getAbilities().creativeMode) stack.setDamage(stack.getDamage() + 1);
                sp.getItemCooldownManager().set(this, 80);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("可充能传送神器：右键回传绑定的以太传送碑（可用魔导修补台充能）").formatted(Formatting.AQUA));
        }
    }

    // 3. Cinder Shortbow: Rapid-fire flaming ember bolt ranged weapon
    public static class CinderShortbowItem extends Item {
        public CinderShortbowItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                int arrowSlot = -1;
                for (int i = 0; i < user.getInventory().size(); i++) {
                    if (user.getInventory().getStack(i).isOf(Items.ARROW)) {
                        arrowSlot = i;
                        break;
                    }
                }
                if (arrowSlot == -1 && !user.getAbilities().creativeMode) {
                    user.sendMessage(Text.literal("§c[烬火短弓] 背包需要至少 1 支箭矢！"), true);
                    return TypedActionResult.fail(stack);
                }
                if (arrowSlot != -1 && !user.getAbilities().creativeMode) {
                    user.getInventory().getStack(arrowSlot).decrement(1);
                }
                Vec3d start = user.getEyePos();
                Vec3d dir = user.getRotationVector();
                BlockPos.Mutable mut = new BlockPos.Mutable();
                for (int i = 1; i <= 22; i++) {
                    Vec3d p = start.add(dir.multiply(i));
                    mut.set(Math.floor(p.x), Math.floor(p.y), Math.floor(p.z));
                    if (!sw.getBlockState(mut).getCollisionShape(sw, mut).isEmpty()) {
                        sw.spawnParticles(ParticleTypes.LAVA, p.x, p.y, p.z, 4, 0.1, 0.1, 0.1, 0.05);
                        break;
                    }
                    sw.spawnParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.01);
                    List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class, new Box(p.x - 0.85, p.y - 0.85, p.z - 0.85, p.x + 0.85, p.y + 0.85, p.z + 0.85), LivingEntity::isAlive);
                    if (!hits.isEmpty()) {
                        HostileEntity mob = hits.get(0);
                        mob.damage(sw.getDamageSources().playerAttack(user), 8.5f);
                        mob.setOnFireFor(4);
                        sw.spawnParticles(ParticleTypes.FLAME, mob.getX(), mob.getY() + 1.0, mob.getZ(), 10, 0.3, 0.4, 0.3, 0.05);
                        break;
                    }
                }
                world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 1.0f, 1.35f);
                stack.damage(1, user, p -> p.sendToolBreakStatus(hand));
                user.getItemCooldownManager().set(this, 20);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("速射远程武器：消耗1支箭右键瞬发22格烬火穿甲箭，造成8.5伤害并点燃 (1秒CD)").formatted(Formatting.RED));
        }
    }
}
