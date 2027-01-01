package com.aetherash.relic;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

public class RelicRuinClient implements ClientModInitializer {
    private static final Identifier WARDEN_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/cinder_warden.png");
    private static final Identifier SOVEREIGN_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/sovereign_ash_aether.png");
    private static final Identifier KNIGHT_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/ashen_knight.png");
    private static final Identifier ARTIFICER_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/wandering_artificer.png");
    private static final Identifier RANGER_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/frontier_ranger.png");
    private static final Identifier SCHOLAR_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/arcane_scholar.png");

    @Override
    public void onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(RelicRuinMod.BOSS_SUMMON_ALTAR, RenderLayer.getCutout());

        EntityRendererRegistry.register(RelicRuinMod.CINDER_WARDEN, ctx ->
                new BipedEntityRenderer<RelicBossEntities.CinderWardenEntity, BipedEntityModel<RelicBossEntities.CinderWardenEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.8f) {
                    @Override public Identifier getTexture(RelicBossEntities.CinderWardenEntity entity) { return WARDEN_TEX; }
                    @Override protected void scale(RelicBossEntities.CinderWardenEntity entity, MatrixStack matrices, float amount) {
                        matrices.scale(1.45f, 1.45f, 1.45f);
                    }
                });

        EntityRendererRegistry.register(RelicRuinMod.SOVEREIGN, ctx ->
                new BipedEntityRenderer<RelicBossEntities.SovereignEntity, BipedEntityModel<RelicBossEntities.SovereignEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.9f) {
                    @Override public Identifier getTexture(RelicBossEntities.SovereignEntity entity) { return SOVEREIGN_TEX; }
                    @Override protected void scale(RelicBossEntities.SovereignEntity entity, MatrixStack matrices, float amount) {
                        matrices.scale(1.6f, 1.6f, 1.6f);
                    }
                });

        EntityRendererRegistry.register(RelicRuinMod.ASHEN_KNIGHT, ctx ->
                new BipedEntityRenderer<AshenKnightEntity, BipedEntityModel<AshenKnightEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.65f) {
                    @Override public Identifier getTexture(AshenKnightEntity entity) { return KNIGHT_TEX; }
                    @Override protected void scale(AshenKnightEntity entity, MatrixStack matrices, float amount) {
                        matrices.scale(1.22f, 1.22f, 1.22f);
                    }
                });

        EntityRendererRegistry.register(RelicRuinMod.WANDERING_ARTIFICER, ctx ->
                new BipedEntityRenderer<FrontierNpcEntities.WanderingArtificerEntity, BipedEntityModel<FrontierNpcEntities.WanderingArtificerEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.5f) {
                    @Override public Identifier getTexture(FrontierNpcEntities.WanderingArtificerEntity entity) { return ARTIFICER_TEX; }
                });

        EntityRendererRegistry.register(RelicRuinMod.FRONTIER_RANGER, ctx ->
                new BipedEntityRenderer<FrontierNpcEntities.FrontierRangerEntity, BipedEntityModel<FrontierNpcEntities.FrontierRangerEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.5f) {
                    @Override public Identifier getTexture(FrontierNpcEntities.FrontierRangerEntity entity) { return RANGER_TEX; }
                });

        EntityRendererRegistry.register(RelicRuinMod.ARCANE_SCHOLAR, ctx ->
                new BipedEntityRenderer<FrontierNpcEntities.ArcaneScholarEntity, BipedEntityModel<FrontierNpcEntities.ArcaneScholarEntity>>(
                        ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.5f) {
                    @Override public Identifier getTexture(FrontierNpcEntities.ArcaneScholarEntity entity) { return SCHOLAR_TEX; }
                });
    }
}
