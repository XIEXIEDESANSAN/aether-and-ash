package com.aetherash.arcane;

import net.minecraft.block.Block;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ArcaneManaState extends PersistentState {
    public static final int SCHEMA_VERSION = 1;
    public static final String STATE_KEY = "aether_arcane_mana";
    public static final float MAX_MANA = 100.0f;

    public static class PlayerData {
        public float mana = MAX_MANA;
        public long lastCombatGainTick = -100L;
        public final Map<String, Integer> mastery = new HashMap<>();
    }

    private final Map<UUID, PlayerData> players = new HashMap<>();

    public static ArcaneManaState get(ServerWorld world) {
        ServerWorld overworld = world.getServer().getOverworld();
        return overworld.getPersistentStateManager().getOrCreate(
                ArcaneManaState::fromNbt, ArcaneManaState::new, STATE_KEY);
    }

    public PlayerData getOrCreate(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerData());
    }

    public float getMana(UUID id) {
        return getOrCreate(id).mana;
    }

    public int getMastery(UUID id, String spellId) {
        return getOrCreate(id).mastery.getOrDefault(spellId, 0);
    }

    public boolean isLearned(UUID id, String spellId) {
        return getMastery(id, spellId) >= 100;
    }

    public boolean consumeMana(ServerPlayerEntity player, float cost) {
        if (player.getAbilities().creativeMode) {
            return true;
        }
        PlayerData data = getOrCreate(player.getUuid());
        if (data.mana < cost) {
            player.sendMessage(Text.literal(String.format("§c魔力不足！需要 %.0f，当前 %.0f/%.0f", cost, data.mana, MAX_MANA)), true);
            return false;
        }
        data.mana = Math.max(0.0f, data.mana - cost);
        markDirty();
        sendManaActionBar(player, data.mana);
        return true;
    }

    public void restoreMana(ServerPlayerEntity player, float amount) {
        PlayerData data = getOrCreate(player.getUuid());
        data.mana = Math.min(MAX_MANA, data.mana + amount);
        markDirty();
        sendManaActionBar(player, data.mana);
    }

    public void tickRegen(ServerPlayerEntity player, long serverTick) {
        PlayerData data = getOrCreate(player.getUuid());
        if (data.mana >= MAX_MANA) return;

        float regen = 2.25f; // +4.5/s default (called every 10 ticks)
        BlockPos pos = player.getBlockPos();
        ServerWorld sw = player.getServerWorld();
        boolean nearPedestal = false;
        outer:
        for (int dx = -5; dx <= 5; dx += 2) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -5; dz <= 5; dz += 2) {
                    Block b = sw.getBlockState(pos.add(dx, dy, dz)).getBlock();
                    if (b == ArcaneForgeMod.ARCANE_PEDESTAL || b == ArcaneForgeMod.RUNIC_ALTAR) {
                        nearPedestal = true;
                        break outer;
                    }
                }
            }
        }
        if (nearPedestal) {
            regen = 4.5f; // +9.0/s near Runic Altar / Pedestal
        }
        data.mana = Math.min(MAX_MANA, data.mana + regen);
        markDirty();
        if (serverTick % 20 == 0 || data.mana >= MAX_MANA) {
            sendManaActionBar(player, data.mana);
        }
    }

    public void addMastery(ServerPlayerEntity player, String spellId, int delta, boolean combatSource) {
        PlayerData data = getOrCreate(player.getUuid());
        int prev = data.mastery.getOrDefault(spellId, 0);
        if (prev >= 100) return;

        long now = player.getServerWorld().getTime();
        if (combatSource && now - data.lastCombatGainTick < 30L) {
            return;
        }
        if (combatSource) {
            data.lastCombatGainTick = now;
        }

        int next = Math.min(100, prev + delta);
        data.mastery.put(spellId, next);
        markDirty();

        SpellRegistry.SpellEntry entry = SpellRegistry.getSpell(spellId);
        String name = entry != null ? entry.displayName : spellId;
        int actualGain = next - prev;
        int remain = 100 - next;
        if (next >= 100) {
            player.getServerWorld().playSound(null, player.getBlockPos(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.85f, 1.15f);
            player.sendMessage(Text.literal("§d✨ 彻底领悟法术【" + name + "】！(+" + actualGain + "% → 100%) 已解锁徒手直放与法杖全效施法！"), false);
        } else if (!combatSource) {
            int solvesLeft = (int) Math.ceil(remain / 35.0);
            player.getServerWorld().playSound(null, player.getBlockPos(),
                    SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.9f, 1.25f);
            player.sendMessage(Text.literal("§b[符文解密] §f【" + name + "】§a+" + actualGain + "% §7(" + prev + "% → §e" + next + "%§7/100%，再解密约 " + solvesLeft + " 次满级；或借杖实战 +5%/次)"), false);
        } else {
            int castsLeft = (int) Math.ceil(remain / 5.0);
            player.sendMessage(Text.literal("§b[借杖顿悟] §f【" + name + "】§a+" + actualGain + "% §e(" + next + "%/100%，下次有效施法 +5%，还需约 " + castsLeft + " 次)"), true);
        }
    }

    public static void sendManaActionBar(ServerPlayerEntity player, float mana) {
        int filled = Math.round((mana / MAX_MANA) * 10.0f);
        StringBuilder bar = new StringBuilder("§b魔力 ");
        for (int i = 0; i < 10; i++) {
            bar.append(i < filled ? "§b█" : "§8░");
        }
        bar.append(String.format(" §f%.0f/%.0f", mana, MAX_MANA));
        player.sendMessage(Text.literal(bar.toString()), true);
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        nbt.putInt("SchemaVersion", SCHEMA_VERSION);
        NbtList list = new NbtList();
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            NbtCompound pTag = new NbtCompound();
            pTag.putUuid("UUID", e.getKey());
            pTag.putFloat("Mana", e.getValue().mana);
            NbtCompound mTag = new NbtCompound();
            for (Map.Entry<String, Integer> me : e.getValue().mastery.entrySet()) {
                mTag.putInt(me.getKey(), me.getValue());
            }
            pTag.put("Mastery", mTag);
            list.add(pTag);
        }
        nbt.put("Players", list);
        return nbt;
    }

    public static ArcaneManaState fromNbt(NbtCompound nbt) {
        ArcaneManaState state = new ArcaneManaState();
        if (nbt.contains("Players", NbtElement.LIST_TYPE)) {
            NbtList list = nbt.getList("Players", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < list.size(); i++) {
                NbtCompound pTag = list.getCompound(i);
                if (!pTag.containsUuid("UUID")) continue;
                UUID id = pTag.getUuid("UUID");
                PlayerData data = new PlayerData();
                if (pTag.contains("Mana", NbtElement.FLOAT_TYPE)) {
                    data.mana = Math.max(0.0f, Math.min(MAX_MANA, pTag.getFloat("Mana")));
                }
                if (pTag.contains("Mastery", NbtElement.COMPOUND_TYPE)) {
                    NbtCompound mTag = pTag.getCompound("Mastery");
                    for (String key : mTag.getKeys()) {
                        data.mastery.put(key, mTag.getInt(key));
                    }
                }
                state.players.put(id, data);
            }
        }
        return state;
    }
}
