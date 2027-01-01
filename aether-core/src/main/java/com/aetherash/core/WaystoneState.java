package com.aetherash.core;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class WaystoneState extends PersistentState {
    private static final String KEY = "aether_core_waystones";
    private final Map<UUID, BlockPos> boundWaystones = new HashMap<>();

    public static WaystoneState get(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(
                WaystoneState::fromNbt,
                WaystoneState::new,
                KEY
        );
    }

    public static WaystoneState fromNbt(NbtCompound nbt) {
        WaystoneState state = new WaystoneState();
        NbtCompound map = nbt.getCompound("Waystones");
        for (String key : map.getKeys()) {
            try {
                UUID id = UUID.fromString(key);
                int[] arr = map.getIntArray(key);
                if (arr.length == 3) {
                    state.boundWaystones.put(id, new BlockPos(arr[0], arr[1], arr[2]));
                }
            } catch (IllegalArgumentException ignored) {}
        }
        return state;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtCompound map = new NbtCompound();
        for (var e : boundWaystones.entrySet()) {
            BlockPos p = e.getValue();
            map.putIntArray(e.getKey().toString(), new int[]{p.getX(), p.getY(), p.getZ()});
        }
        nbt.putInt("SchemaVersion", 1);
        nbt.put("Waystones", map);
        return nbt;
    }

    public void setBound(UUID playerId, BlockPos pos) {
        boundWaystones.put(playerId, pos.toImmutable());
        markDirty();
    }

    public BlockPos getBound(UUID playerId) {
        return boundWaystones.get(playerId);
    }
}
