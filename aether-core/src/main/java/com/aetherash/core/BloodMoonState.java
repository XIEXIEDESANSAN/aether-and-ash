package com.aetherash.core;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class BloodMoonState extends PersistentState {
    private static final String STATE_KEY = "aether_core_blood_moon";
    private boolean active = false;
    private boolean forced = false;
    private long lastTriggeredDay = -1;
    private final Set<UUID> welcomedPlayers = new HashSet<>();

    public static BloodMoonState get(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(
                BloodMoonState::fromNbt,
                BloodMoonState::new,
                STATE_KEY
        );
    }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; markDirty(); }
    public boolean isForced() { return forced; }
    public void setForced(boolean forced) { this.forced = forced; markDirty(); }
    public long getLastTriggeredDay() { return lastTriggeredDay; }
    public void setLastTriggeredDay(long day) { this.lastTriggeredDay = day; markDirty(); }

    public boolean markWelcomedIfNew(UUID id) {
        if (welcomedPlayers.add(id)) {
            markDirty();
            return true;
        }
        return false;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putBoolean("active", active);
        nbt.putBoolean("forced", forced);
        nbt.putLong("lastTriggeredDay", lastTriggeredDay);
        NbtList list = new NbtList();
        for (UUID id : welcomedPlayers) {
            list.add(NbtString.of(id.toString()));
        }
        nbt.put("welcomed", list);
        return nbt;
    }

    public static BloodMoonState fromNbt(NbtCompound nbt) {
        BloodMoonState state = new BloodMoonState();
        state.active = nbt.getBoolean("active");
        state.forced = nbt.getBoolean("forced");
        state.lastTriggeredDay = nbt.contains("lastTriggeredDay") ? nbt.getLong("lastTriggeredDay") : -1;
        NbtList list = nbt.getList("welcomed", NbtElement.STRING_TYPE);
        for (int i = 0; i < list.size(); i++) {
            try {
                state.welcomedPlayers.add(UUID.fromString(list.getString(i)));
            } catch (IllegalArgumentException ignored) {}
        }
        return state;
    }
}
