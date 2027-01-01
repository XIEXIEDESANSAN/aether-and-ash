package com.aetherash.arcane;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;

public class ArcaneForgeClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(ArcaneForgeMod.RUNIC_ALTAR, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(ArcaneForgeMod.ARCANE_PEDESTAL, RenderLayer.getCutout());

        BlockEntityRendererFactories.register(ArcaneForgeMod.ALTAR_BE,
                ctx -> new FloatingItemBlockEntityRenderer<>(ctx, RunicAltarBlockEntity::getCenterItem, 1.28f));
        BlockEntityRendererFactories.register(ArcaneForgeMod.PEDESTAL_BE,
                ctx -> new FloatingItemBlockEntityRenderer<>(ctx, ArcanePedestalBlockEntity::getHeldItem, 1.15f));

        ClientPlayNetworking.registerGlobalReceiver(ArcaneNetworking.S2C_OPEN_DECIPHER, (client, handler, buf, responseSender) -> {
            String spellId = buf.readString(64);
            int mastery = buf.readInt();
            long seed = buf.readLong();
            client.execute(() -> client.setScreen(new RuneDecipherScreen(spellId, mastery, seed)));
        });
    }
}
