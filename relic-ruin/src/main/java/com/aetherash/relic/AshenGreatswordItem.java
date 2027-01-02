package com.aetherash.relic;

import com.aetherash.core.AetherConfig;
import com.aetherash.core.AetherToolMaterials;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.particle.ParticleTypes;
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

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AshenGreatswordItem extends SwordItem {
    public AshenGreatswordItem(Settings settings) {
        super(AetherToolMaterials.CINDERSTEEL, 4, -2.7F, settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient && world instanceof ServerWorld sw) {
            // Task 26: Apply overworldPowerScale strictly to this mod's active wave damage in Overworld only
            float scale = sw.getRegistryKey().equals(World.OVERWORLD)
                    ? (float) AetherConfig.get().overworldPowerScale
                    : 1.0f;
            float waveDmg = 8.0f * scale;

            Vec3d start = user.getEyePos();
            Vec3d dir = user.getRotationVector();
            Set<LivingEntity> hitSet = new HashSet<>();
            for (int i = 1; i <= 11; i++) {
                Vec3d p = start.add(dir.multiply(i));
                BlockPos bp = BlockPos.ofFloored(p);
                if (!sw.getBlockState(bp).getCollisionShape(sw, bp).isEmpty()) break;
                sw.spawnParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 5, 0.35, 0.15, 0.35, 0.03);
                sw.spawnParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 1, 0.1, 0.1, 0.1, 0.0);
                for (HostileEntity mob : sw.getEntitiesByClass(HostileEntity.class, new Box(p.x - 1.3, p.y - 1.2, p.z - 1.3, p.x + 1.3, p.y + 1.2, p.z + 1.3), LivingEntity::isAlive)) {
                    if (hitSet.add(mob)) {
                        mob.damage(sw.getDamageSources().playerAttack(user), waveDmg);
                        mob.setOnFireFor(5);
                    }
                }
            }
            world.playSound(null, user.getBlockPos(), SoundEvents.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.9f, 0.85f);
            stack.damage(3, user, p -> p.sendToolBreakStatus(hand));
            user.getItemCooldownManager().set(this, 90);
        }
        return TypedActionResult.success(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.literal("焦炎骑士专属掉落：右键向前斩出11格燃烧剑气波，基础伤害8.0并点燃(主世界受overworldPowerScale调节，4.5秒CD)").formatted(Formatting.GOLD));
    }
}
