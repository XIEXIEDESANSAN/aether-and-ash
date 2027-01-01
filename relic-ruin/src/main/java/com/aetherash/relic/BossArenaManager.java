package com.aetherash.relic;

import com.aetherash.core.AetherCoreMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.entity.Entity;
import net.minecraft.item.*;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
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
        // Allow planting the tactical Camp War Banner during Boss fights!
        if (item == AetherCoreMod.WAR_BANNER.asItem()) return false;
        return item instanceof BlockItem
                || item instanceof BoatItem
                || item instanceof MinecartItem
                || item instanceof BucketItem
                || item instanceof PowderSnowBucketItem
                || item instanceof FishingRodItem
                || item instanceof EnderPearlItem;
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

        // Striking an arena Obelisk Pillar during a Boss fight overloads it (15s disable + 3.5s Boss stagger!)
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (!world.isClient && world instanceof ServerWorld sw && !ACTIVE_ARENAS.isEmpty()) {
                RegistryKey<World> key = world.getRegistryKey();
                for (Map.Entry<UUID, ActiveArena> entry : ACTIVE_ARENAS.entrySet()) {
                    ActiveArena arena = entry.getValue();
                    if (!arena.worldKey.equals(key)) continue;
                    Entity e = sw.getEntity(entry.getKey());
                    if (e instanceof BaseRelicBossEntity boss && boss.tryStrikePillar(sw, pos, player)) {
                        return ActionResult.SUCCESS;
                    }
                }
            }
            return ActionResult.PASS;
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
                    player.sendMessage(Text.literal("§c[Boss领域] §7Boss 结界生效中，禁止搭高、放方块、放船、倒细雪或扔珍珠（营地战旗除外）！"), true);
                    return ActionResult.FAIL;
                }
            }
            return ActionResult.PASS;
        });

        // Block right-click Boat / Bucket / Fishing Rod / Ender Pearl cheese inside Boss Domain
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (!world.isClient && !player.isCreative() && !player.isSpectator()) {
                Item item = stack.getItem();
                if ((item instanceof BoatItem || item instanceof PowderSnowBucketItem || item instanceof BucketItem
                        || item instanceof FishingRodItem || item instanceof EnderPearlItem)
                        && isInsideActiveArena(world, player.getBlockPos())) {
                    player.sendMessage(Text.literal("§c[Boss领域] §7Boss 结界封锁了空间，禁止使用末影珍珠、船只、细雪/流体桶或钓鱼竿！"), true);
                    return TypedActionResult.fail(stack);
                }
            }
            return TypedActionResult.pass(stack);
        });
    }
}
