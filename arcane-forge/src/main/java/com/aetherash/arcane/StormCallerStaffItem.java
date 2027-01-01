package com.aetherash.arcane;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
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
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class StormCallerStaffItem extends Item {
    public StormCallerStaffItem(Settings settings) { super(settings); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && world instanceof ServerWorld sw && user instanceof ServerPlayerEntity sp) {
            if (!ArcaneManaState.get(sw).consumeMana(sp, 24.0f)) return TypedActionResult.fail(stack);
            Vec3d start = user.getEyePos();
            Vec3d dir = user.getRotationVector();
            HostileEntity hitMob = null;
            BlockPos.Mutable mut = new BlockPos.Mutable();
            for (int i = 1; i <= 20; i++) {
                Vec3d p = start.add(dir.multiply(i));
                mut.set(Math.floor(p.x), Math.floor(p.y), Math.floor(p.z));
                if (!sw.getBlockState(mut).getCollisionShape(sw, mut).isEmpty()) break;
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.01);
                List<HostileEntity> hits = sw.getEntitiesByClass(HostileEntity.class, new Box(p.x - 1.1, p.y - 1.1, p.z - 1.1, p.x + 1.1, p.y + 1.1, p.z + 1.1), LivingEntity::isAlive);
                if (!hits.isEmpty()) {
                    hitMob = hits.get(0);
                    break;
                }
            }
            if (hitMob != null) {
                LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(sw);
                if (bolt != null) {
                    bolt.refreshPositionAfterTeleport(hitMob.getX(), hitMob.getY(), hitMob.getZ());
                    bolt.setCosmetic(true);
                    sw.spawnEntity(bolt);
                }
                hitMob.damage(sw.getDamageSources().indirectMagic(user, user), 8.5f);
                hitMob.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 1));
                sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, hitMob.getX(), hitMob.getY() + 1.0, hitMob.getZ(), 18, 0.5, 0.6, 0.5, 0.08);
                world.playSound(null, hitMob.getBlockPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 0.65f, 1.3f);
                stack.damage(2, user, p -> p.sendToolBreakStatus(hand));
                user.getItemCooldownManager().set(this, 100);
            } else {
                user.sendMessage(Text.literal("§b[唤雷风暴法杖] §720格瞄准方向内未锁定敌怪。"), true);
            }
        }
        return TypedActionResult.success(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal("雷电法术遗物：右键召唤天雷劈击20格内瞄准敌怪，造成10.5魔法伤害与减速 (4.5秒CD)").formatted(Formatting.AQUA));
    }
}
