package com.claudex;

import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.Identifier;

public class HelperRenderer extends MobEntityRenderer<HelperEntity, PlayerEntityModel<HelperEntity>> {
    private static final Identifier TEXTURE = Identifier.ofVanilla("textures/entity/player/wide/steve.png");

    public HelperRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new HelperModel(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
        addFeature(new HeldItemFeatureRenderer<>(this, ctx.getHeldItemRenderer()));
    }

    @Override
    public Identifier getTexture(HelperEntity entity) { return TEXTURE; }
}
