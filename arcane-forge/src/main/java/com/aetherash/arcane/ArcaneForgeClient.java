package com.aetherash.arcane;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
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
    }
}
