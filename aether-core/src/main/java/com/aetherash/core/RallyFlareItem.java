package com.aetherash.core;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class RallyFlareItem extends Item {
    public RallyFlareItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && world instanceof ServerWorld sw) {
            BlockPos pos = user.getBlockPos();
            double radius = AetherConfig.get().flareBuffRadius;
            double radiusSq = radius * radius;
            int buffTicks = AetherConfig.get().flareBuffSeconds * 20;

            for (int y = 1; y <= 34; y += 2) {
                sw.spawnParticles(ParticleTypes.END_ROD, user.getX(), user.getY() + y, user.getZ(), 4, 0.25, 0.4, 0.25, 0.01);
                if (y % 4 == 1) {
                    sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, user.getX(), user.getY() + y, user.getZ(), 3, 0.2, 0.2, 0.2, 0.02);
                }
            }
            sw.spawnParticles(ParticleTypes.FIREWORK, user.getX(), user.getY() + 34, user.getZ(), 24, 1.2, 1.2, 1.2, 0.12);
            sw.playSound(null, pos, SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.PLAYERS, 1.4f, 1.1f);
            sw.playSound(null, pos, SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1.2f, 1.25f);

            int buffed = 0;
            String msg = "§b[集结信号弹] §e" + user.getName().getString() + " §f在 §a(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ") §f发射了集结信号！";
            for (ServerPlayerEntity p : sw.getPlayers()) {
                p.sendMessage(Text.literal(msg), false);
                if (p.squaredDistanceTo(user) <= radiusSq) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, buffTicks, 0, true, true));
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, buffTicks, 0, true, true));
                    buffed++;
                }
            }
            user.sendMessage(Text.literal("§a信号弹已升空！已鼓舞范围内 " + buffed + " 名同伴。"), true);
            if (!user.getAbilities().creativeMode) {
                stack.decrement(1);
            }
            user.getItemCooldownManager().set(this, 100);
        }
        return TypedActionResult.success(stack, world.isClient());
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal("右键发射 34 格高空光柱并向同维度队友广播坐标").formatted(Formatting.AQUA));
        tooltip.add(Text.literal("同时为附近队友施加【抗性提升 I】与【速度 I】鼓舞").formatted(Formatting.YELLOW));
    }
}
