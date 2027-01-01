package com.aetherash.wilds;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

public class WildsPerilClient implements ClientModInitializer {
    private static final Identifier ASH_TEX = new Identifier(WildsPerilMod.MOD_ID, "textures/entity/ash_stalker.png");
    private static final Identifier GOLEM_TEX = new Identifier(WildsPerilMod.MOD_ID, "textures/entity/cinder_golem.png");
    private static final Identifier WEAVER_TEX = new Identifier(WildsPerilMod.MOD_ID, "textures/entity/blight_weaver.png");
    private static final Identifier AUTOMATON_TEX = new Identifier(WildsPerilMod.MOD_ID, "textures/entity/rusted_automaton.png");
    private static final Identifier WISP_TEX = new Identifier(WildsPerilMod.MOD_ID, "textures/entity/void_wisp.png");

    @Override
    public void onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(WildsPerilMod.FRONTIER_BRAZIER, RenderLayer.getCutout());

        EntityRendererRegistry.register(WildsPerilMod.ASH_STALKER, ctx ->
                new BipedEntityRenderer<WildsEntities.AshStalkerEntity, BipedEntityModel<WildsEntities.AshStalkerEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.5f) {
                    @Override public Identifier getTexture(WildsEntities.AshStalkerEntity entity) { return ASH_TEX; }
                });

        EntityRendererRegistry.register(WildsPerilMod.CINDER_GOLEM, ctx ->
                new BipedEntityRenderer<WildsEntities.CinderGolemEntity, BipedEntityModel<WildsEntities.CinderGolemEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.7f) {
                    @Override public Identifier getTexture(WildsEntities.CinderGolemEntity entity) { return GOLEM_TEX; }
                    @Override protected void scale(WildsEntities.CinderGolemEntity entity, MatrixStack matrices, float amount) {
                        matrices.scale(1.25f, 1.25f, 1.25f);
                    }
                });

        EntityRendererRegistry.register(WildsPerilMod.BLIGHT_WEAVER, ctx ->
                new BipedEntityRenderer<WildsEntities.BlightWeaverEntity, BipedEntityModel<WildsEntities.BlightWeaverEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.5f) {
                    @Override public Identifier getTexture(WildsEntities.BlightWeaverEntity entity) { return WEAVER_TEX; }
                });

        EntityRendererRegistry.register(WildsPerilMod.RUSTED_AUTOMATON, ctx ->
                new BipedEntityRenderer<WildsExtraEntities.RustedAutomatonEntity, BipedEntityModel<WildsExtraEntities.RustedAutomatonEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.65f) {
                    @Override public Identifier getTexture(WildsExtraEntities.RustedAutomatonEntity entity) { return AUTOMATON_TEX; }
                    @Override protected void scale(WildsExtraEntities.RustedAutomatonEntity entity, MatrixStack matrices, float amount) {
                        matrices.scale(1.15f, 1.15f, 1.15f);
                    }
                });

        EntityRendererRegistry.register(WildsPerilMod.VOID_WISP, ctx ->
                new BipedEntityRenderer<WildsExtraEntities.VoidWispEntity, BipedEntityModel<WildsExtraEntities.VoidWispEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.4f) {
                    @Override public Identifier getTexture(WildsExtraEntities.VoidWispEntity entity) { return WISP_TEX; }
                    @Override protected void scale(WildsExtraEntities.VoidWispEntity entity, MatrixStack matrices, float amount) {
                        matrices.scale(0.85f, 0.85f, 0.85f);
                    }
                });
    }
}
