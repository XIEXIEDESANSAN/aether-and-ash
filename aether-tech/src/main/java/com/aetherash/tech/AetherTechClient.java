package com.aetherash.tech;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.render.RenderLayer;

public class AetherTechClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        HandledScreens.register(AetherTechMod.MACHINE_SCREEN_HANDLER, TechMachineScreen::new);
        BlockRenderLayerMap.INSTANCE.putBlock(AetherTechMod.AETHER_TURRET, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherTechMod.AETHER_CONDUIT, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherTechMod.AETHER_XP_OBELISK, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherTechMod.AETHER_MAGNET_PEDESTAL, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherTechMod.AETHER_ITEM_CONDUIT, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(AetherTechMod.AETHER_HARVESTER, RenderLayer.getCutout());
    }
}
