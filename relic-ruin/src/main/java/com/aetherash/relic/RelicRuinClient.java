package com.aetherash.relic;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.Identifier;

public class RelicRuinClient implements ClientModInitializer {
    private static final Identifier WARDEN_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/cinder_warden.png");
    private static final Identifier SOVEREIGN_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/sovereign_ash_aether.png");
    private static final Identifier KNIGHT_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/ashen_knight.png");
    private static final Identifier ARTIFICER_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/wandering_artificer.png");
    private static final Identifier RANGER_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/frontier_ranger.png");
    private static final Identifier VANGUARD_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/frontier_vanguard.png");
    private static final Identifier DWARF_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/deepforge_vanguard.png");
    private static final Identifier ELF_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/starwood_ranger.png");
    private static final Identifier RAIDER_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/ash_raider.png");
    private static final Identifier SCHOLAR_TEX = new Identifier(RelicRuinMod.MOD_ID, "textures/entity/arcane_scholar.png");

    private static <T extends MobEntity> BipedEntityRenderer<T, BipedEntityModel<T>> createArmoredRenderer(
            EntityRendererFactory.Context ctx, Identifier texture, float shadowRadius, float scale) {
        return new BipedEntityRenderer<T, BipedEntityModel<T>>(
                ctx, new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER)), shadowRadius) {
            {
                this.addFeature(new ArmorFeatureRenderer<>(
                        this,
                        new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_INNER_ARMOR)),
                        new BipedEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER_OUTER_ARMOR)),
                        ctx.getModelManager()));
            }

            @Override
            public Identifier getTexture(T entity) {
                return texture;
            }

            @Override
            protected void scale(T entity, MatrixStack matrices, float amount) {
                if (scale != 1.0f) {
                    matrices.scale(scale, scale, scale);
                }
            }
        };
    }

    @Override
    public void onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(RelicRuinMod.BOSS_SUMMON_ALTAR, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(RelicRuinMod.ASHEN_KNIGHT_TROPHY, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(RelicRuinMod.CINDER_WARDEN_TROPHY, RenderLayer.getCutout());
        BlockRenderLayerMap.INSTANCE.putBlock(RelicRuinMod.SOVEREIGN_TROPHY, RenderLayer.getCutout());

        EntityRendererRegistry.register(RelicRuinMod.CINDER_WARDEN, ctx ->
                createArmoredRenderer(ctx, WARDEN_TEX, 0.8f, 1.45f));

        EntityRendererRegistry.register(RelicRuinMod.SOVEREIGN, ctx ->
                createArmoredRenderer(ctx, SOVEREIGN_TEX, 0.9f, 1.6f));

        EntityRendererRegistry.register(RelicRuinMod.ASHEN_KNIGHT, ctx ->
                createArmoredRenderer(ctx, KNIGHT_TEX, 0.65f, 1.25f));

        EntityRendererRegistry.register(RelicRuinMod.WANDERING_ARTIFICER, ctx ->
                createArmoredRenderer(ctx, ARTIFICER_TEX, 0.5f, 1.0f));

        EntityRendererRegistry.register(RelicRuinMod.FRONTIER_RANGER, ctx ->
                createArmoredRenderer(ctx, RANGER_TEX, 0.5f, 1.0f));

        EntityRendererRegistry.register(RelicRuinMod.FRONTIER_VANGUARD, ctx -> createArmoredRenderer(ctx, VANGUARD_TEX, 0.5f, 1.0f));
        EntityRendererRegistry.register(RelicRuinMod.DEEPFORGE_VANGUARD, ctx -> createArmoredRenderer(ctx, DWARF_TEX, 0.52f, 0.90f));
        EntityRendererRegistry.register(RelicRuinMod.STARWOOD_RANGER, ctx -> createArmoredRenderer(ctx, ELF_TEX, 0.45f, 1.02f));
        EntityRendererRegistry.register(RelicRuinMod.ASH_RAIDER, ctx -> createArmoredRenderer(ctx, RAIDER_TEX, 0.5f, 1.0f));
        EntityRendererRegistry.register(RelicRuinMod.ARCANE_SCHOLAR, ctx ->
                createArmoredRenderer(ctx, SCHOLAR_TEX, 0.5f, 1.0f));
    }
}
