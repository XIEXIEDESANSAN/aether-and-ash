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

/**
 * Server-wide shared Bounty Board state (SchemaVersion = 1).
 * Refreshes every 3 Minecraft days (72,000 ticks) with 3 cooperative server goals:
 * 1) Slay 10 Hostile Mobs  2) Quench 6 Hot Ingots  3) Slay 1 Boss / Mini-Boss
 */
public class BountyState extends PersistentState {
    private static final int SCHEMA_VERSION = 1;
    private static final String DATA_NAME = "aether_core_bounties";

    public static final int TARGET_HOSTILES = 10;
    public static final int TARGET_QUENCH = 6;
    public static final int TARGET_BOSS = 1;

    private long cycleIndex = -1L;
    private int hostileKills = 0;
    private int quenchCount = 0;
    private int bossKills = 0;
    private final Set<String> claimedKeys = new HashSet<>(); // "<uuid>:<bountyId>"

    public static BountyState get(ServerWorld world) {
        ServerWorld ow = world.getServer().getOverworld();
        BountyState state = ow.getPersistentStateManager().getOrCreate(BountyState::fromNbt, BountyState::new, DATA_NAME);
        state.ensureCycle(ow.getTimeOfDay() / 72000L);
        return state;
    }

    public void ensureCycle(long currentCycle) {
        if (this.cycleIndex != currentCycle) {
            this.cycleIndex = currentCycle;
            this.hostileKills = 0;
            this.quenchCount = 0;
            this.bossKills = 0;
            this.claimedKeys.clear();
            markDirty();
        }
    }

    public void addHostileKill() {
        if (hostileKills < TARGET_HOSTILES) {
            hostileKills++;
            markDirty();
        }
    }

    public void addQuench(int amount) {
        if (quenchCount < TARGET_QUENCH) {
            quenchCount = Math.min(TARGET_QUENCH, quenchCount + amount);
            markDirty();
        }
    }

    public void addBossKill() {
        if (bossKills < TARGET_BOSS) {
            bossKills++;
            markDirty();
        }
    }

    public int getHostileKills() { return hostileKills; }
    public int getQuenchCount() { return quenchCount; }
    public int getBossKills() { return bossKills; }
    public long getCycleIndex() { return cycleIndex; }

    public boolean canClaim(UUID playerId, int bountyId) {
        boolean completed = switch (bountyId) {
            case 1 -> hostileKills >= TARGET_HOSTILES;
            case 2 -> quenchCount >= TARGET_QUENCH;
            case 3 -> bossKills >= TARGET_BOSS;
            default -> false;
        };
        return completed && !claimedKeys.contains(playerId + ":" + bountyId);
    }

    public void markClaimed(UUID playerId, int bountyId) {
        claimedKeys.add(playerId + ":" + bountyId);
        markDirty();
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putInt("SchemaVersion", SCHEMA_VERSION);
        nbt.putLong("CycleIndex", cycleIndex);
        nbt.putInt("HostileKills", hostileKills);
        nbt.putInt("QuenchCount", quenchCount);
        nbt.putInt("BossKills", bossKills);
        NbtList list = new NbtList();
        for (String k : claimedKeys) list.add(NbtString.of(k));
        nbt.put("Claimed", list);
        return nbt;
    }

    public static BountyState fromNbt(NbtCompound nbt) {
        BountyState st = new BountyState();
        if (nbt.contains("CycleIndex")) st.cycleIndex = nbt.getLong("CycleIndex");
        if (nbt.contains("HostileKills")) st.hostileKills = nbt.getInt("HostileKills");
        if (nbt.contains("QuenchCount")) st.quenchCount = nbt.getInt("QuenchCount");
        if (nbt.contains("BossKills")) st.bossKills = nbt.getInt("BossKills");
        if (nbt.contains("Claimed", NbtElement.LIST_TYPE)) {
            NbtList list = nbt.getList("Claimed", NbtElement.STRING_TYPE);
            for (int i = 0; i < list.size(); i++) st.claimedKeys.add(list.getString(i));
        }
        return st;
    }
}
