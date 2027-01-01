package com.aetherash.core;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class OffhandCharmItems {
    public static class CharmItem extends Item {
        private final String desc;
        private final Formatting color;

        public CharmItem(String desc, Formatting color, Settings settings) {
            super(settings);
            this.desc = desc;
            this.color = color;
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal(desc).formatted(color));
        }
    }

    public static class NeonCatBellItem extends Item {
        private static final String[] QUIPS = new String[]{
                "§b[小氖猫] §f喵～检测到附近有人问「小氖猫是啥 mod」！",
                "§b[小氖猫] §f小氖猫不是 mod，是帮群主手搓代码的 AI 苦力……好吧现在也是彩蛋了！",
                "§b[小氖猫] §f叮铃铃～已为你擦亮夜视镜，祝开荒 0 暴毙！",
                "§b[小氖猫] §f代码 0 报错，贴图全手画，奖励摸摸猫头！",
                "§b[小氖猫] §f咕噜噜～放在副手就能常驻无闪烁夜视哦！"
        };

        public NeonCatBellItem(Settings settings) {
            super(settings);
        }

        @Override
        public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
            ItemStack stack = user.getStackInHand(hand);
            if (!world.isClient && world instanceof ServerWorld sw) {
                sw.playSound(null, user.getX(), user.getY(), user.getZ(),
                        SoundEvents.ENTITY_CAT_PURREOW, SoundCategory.PLAYERS, 0.9f, 1.15f);
                sw.playSound(null, user.getX(), user.getY(), user.getZ(),
                        SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.8f, 1.4f);
                sw.spawnParticles(ParticleTypes.END_ROD, user.getX(), user.getY() + 1.2, user.getZ(), 10, 0.4, 0.4, 0.4, 0.03);
                sw.spawnParticles(ParticleTypes.HEART, user.getX(), user.getY() + 1.5, user.getZ(), 4, 0.35, 0.25, 0.35, 0.01);
                user.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 100, 0, true, false));
                user.sendMessage(Text.literal(QUIPS[world.random.nextInt(QUIPS.length)]), true);
                user.getItemCooldownManager().set(this, 60);
            }
            return TypedActionResult.success(stack, world.isClient());
        }

        @Override
        public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
            tooltip.add(Text.literal("副手彩蛋遗物：置于副手时常驻【夜视】").formatted(Formatting.AQUA));
            tooltip.add(Text.literal("右键摇响铃铛：触发猫咪彩蛋音效、光效与 5 秒轻盈加速").formatted(Formatting.LIGHT_PURPLE));
            tooltip.add(Text.literal("“所以……小氖猫到底是不是 mod？”").formatted(Formatting.GRAY, Formatting.ITALIC));
        }
    }
}
