package com.aetherash.core;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;

public class AetherCoreClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        AetherCodexItem.CLIENT_OPEN_SCREEN = () ->
                MinecraftClient.getInstance().setScreen(new AetherCodexScreen());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherCoreMod.AETHER_WAYSTONE, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherCoreMod.SOUL_GRAVE, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherCoreMod.QUENCHING_TROUGH, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherCoreMod.WAR_BANNER, RenderLayer.getCutout());
        ItemTooltipCallback.EVENT.register((stack, context, lines) ->
                WeaponInscriptionSystem.appendTooltip(stack, lines));
    }
}
