package com.aetherash.core;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class AetherWaystoneBlock extends Block {
    public AetherWaystoneBlock(Settings settings) { super(settings); }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient && world instanceof ServerWorld sw && player instanceof ServerPlayerEntity sp) {
            if (sw.getRegistryKey() != World.OVERWORLD) {
                sp.sendMessage(Text.literal("§c[以太传送碑] 仅可在主世界绑定传送锚点！"), true);
                return ActionResult.FAIL;
            }
            WaystoneState.get(sw).setBound(sp.getUuid(), pos);
            sw.spawnParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 30, 0.4, 0.8, 0.4, 0.08);
            sw.spawnParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5, 12, 0.3, 0.5, 0.3, 0.02);
            world.playSound(null, pos, SoundEvents.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, SoundCategory.BLOCKS, 1.0f, 1.2f);
            sp.sendMessage(Text.literal("§b[以太传送碑] §a已绑定个人传送锚点：§e(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")§7，使用【以太归途卷轴】即可随时回传！"), false);
            return ActionResult.CONSUME;
        }
        return ActionResult.SUCCESS;
    }

    public static class WaystoneScrollItem extends Item {
        public WaystoneScrollItem(Settings settings) { super(settings); }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
                ServerWorld overworld = sw.getServer().getOverworld();
                if (overworld == null) return TypedActionResult.fail(stack);
                BlockPos target = WaystoneState.get(overworld).getBound(sp.getUuid());
                if (target == null) {
                    sp.sendMessage(Text.literal("§c[以太归途卷轴] 你还没有绑定过【以太传送碑】！请先在基地或边境驿站右键传送碑。"), true);
                    return TypedActionResult.fail(stack);
                }
                if (!overworld.getBlockState(target).isOf(AetherCoreMod.AETHER_WAYSTONE)) {
                    sp.sendMessage(Text.literal("§c[以太归途卷轴] 你绑定的以太传送碑已被摧毁，请重新绑定一座新的传送碑！"), true);
                    return TypedActionResult.fail(stack);
                }
                sw.spawnParticles(ParticleTypes.PORTAL, sp.getX(), sp.getY() + 1.0, sp.getZ(), 25, 0.4, 0.6, 0.4, 0.08);
                sp.teleport(overworld, target.getX() + 0.5, target.getY() + 1.1, target.getZ() + 0.5, sp.getYaw(), sp.getPitch());
                overworld.spawnParticles(ParticleTypes.END_ROD, target.getX() + 0.5, target.getY() + 1.2, target.getZ() + 0.5, 25, 0.5, 0.8, 0.5, 0.05);
                overworld.playSound(null, target, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1.0f, 1.1f);
                sp.sendMessage(Text.literal("§b[以太归途卷轴] §a已安全传送回以太传送碑！"), true);
                if (!sp.getAbilities().creativeMode) stack.decrement(1);
                sp.getItemCooldownManager().set(this, 60);
            }
            return TypedActionResult.success(stack);
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("右键消耗1张卷轴，跨距离瞬间传回你绑定的【以太传送碑】").formatted(Formatting.AQUA));
        }
    }
}
