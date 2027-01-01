package com.aetherash.relic;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.registry.RegistryKey;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BossArenaManager {
    public record ActiveArena(RegistryKey<World> worldKey, BlockPos center, int radius, long lastHeartbeatTick) {}

    private static final Map<UUID, ActiveArena> ACTIVE_ARENAS = new ConcurrentHashMap<>();
    private static long serverTickCounter = 0L;

    public static void updateArena(UUID bossId, World world, BlockPos center, int radius) {
        if (world.isClient || center == null) return;
        ACTIVE_ARENAS.put(bossId, new ActiveArena(world.getRegistryKey(), center.toImmutable(), radius, serverTickCounter));
    }

    public static void removeArena(UUID bossId) {
        ACTIVE_ARENAS.remove(bossId);
    }

    public static boolean isInsideActiveArena(World world, BlockPos pos) {
        if (ACTIVE_ARENAS.isEmpty()) return false;
        RegistryKey<World> key = world.getRegistryKey();
        for (ActiveArena arena : ACTIVE_ARENAS.values()) {
            if (!arena.worldKey.equals(key)) continue;
            int dx = pos.getX() - arena.center.getX();
            int dz = pos.getZ() - arena.center.getZ();
            int dy = pos.getY() - arena.center.getY();
            if (dx * dx + dz * dz <= (arena.radius + 2) * (arena.radius + 2) && dy >= -5 && dy <= 22) {
                return true;
            }
        }
        return false;
    }

    private static boolean isRestrictedArenaItem(Item item) {
        return item instanceof BlockItem
                || item instanceof BoatItem
                || item instanceof MinecartItem
                || item instanceof BucketItem
                || item instanceof PowderSnowBucketItem
                || item instanceof FishingRodItem;
    }

    public static void registerEvents() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            serverTickCounter++;
            if (serverTickCounter % 20 == 0 && !ACTIVE_ARENAS.isEmpty()) {
                Iterator<Map.Entry<UUID, ActiveArena>> it = ACTIVE_ARENAS.entrySet().iterator();
                while (it.hasNext()) {
                    if (serverTickCounter - it.next().getValue().lastHeartbeatTick > 40) {
                        it.remove();
                    }
                }
            }
        });

        // Prevent breaking arena floor, altar, or pillars during an active Boss fight
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (!world.isClient && !player.isCreative() && !player.isSpectator() && isInsideActiveArena(world, pos)) {
                player.sendMessage(Text.literal("§c[Boss领域] §7Boss 存活期间，祭坛与周围柱体受结界保护无法破坏！"), true);
                return false;
            }
            return true;
        });

        // Prevent placing blocks (anti-pillar), boats, minecarts, powder snow, or buckets inside Boss Domain
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClient && !player.isCreative() && !player.isSpectator()) {
                ItemStack stack = player.getStackInHand(hand);
                BlockPos targetPos = hitResult.getBlockPos().offset(hitResult.getSide());
                if (isRestrictedArenaItem(stack.getItem())
                        && (isInsideActiveArena(world, targetPos) || isInsideActiveArena(world, player.getBlockPos()))) {
                    player.sendMessage(Text.literal("§c[Boss领域] §7Boss 结界生效中，领域内禁止搭高、放方块、放船或倒细雪！"), true);
                    return ActionResult.FAIL;
                }
            }
            return ActionResult.PASS;
        });

        // Also block right-click Boat / Bucket / Fishing Rod cheese in air/water inside Boss Domain
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (!world.isClient && !player.isCreative() && !player.isSpectator()) {
                Item item = stack.getItem();
                if ((item instanceof BoatItem || item instanceof PowderSnowBucketItem || item instanceof BucketItem || item instanceof FishingRodItem)
                        && isInsideActiveArena(world, player.getBlockPos())) {
                    player.sendMessage(Text.literal("§c[Boss领域] §7Boss 结界生效中，禁止使用船只、细雪/流体桶或钓鱼竿！"), true);
                    return TypedActionResult.fail(stack);
                }
            }
            return TypedActionResult.pass(stack);
        });
    }
}
