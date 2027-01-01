package com.aetherash.arcane;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ArcaneNetworking {
    public static final Identifier S2C_OPEN_DECIPHER = new Identifier(ArcaneForgeMod.MOD_ID, "open_decipher");
    public static final Identifier C2S_COMPLETE_DECIPHER = new Identifier(ArcaneForgeMod.MOD_ID, "complete_decipher");

    private static final Map<UUID, Long> PENDING_SEEDS = new ConcurrentHashMap<>();

    public static void sendOpenDecipher(ServerPlayerEntity player, String spellId, int currentMastery) {
        long seed = player.getServerWorld().getTime() ^ (player.getUuid().getLeastSignificantBits() & 0xFFFFL) ^ spellId.hashCode();
        PENDING_SEEDS.put(player.getUuid(), seed);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(spellId);
        buf.writeInt(currentMastery);
        buf.writeLong(seed);
        ServerPlayNetworking.send(player, S2C_OPEN_DECIPHER, buf);
    }

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(C2S_COMPLETE_DECIPHER, (server, player, handler, buf, responseSender) -> {
            String spellId = buf.readString(64);
            long seed = buf.readLong();
            server.execute(() -> {
                Long expected = PENDING_SEEDS.remove(player.getUuid());
                if (expected == null || expected != seed) return;
                if (SpellRegistry.getSpell(spellId) == null) return;
                ArcaneManaState.get(player.getServerWorld()).addMastery(player, spellId, 35, false);
            });
        });
    }
}
