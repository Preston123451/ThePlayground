package com.playgroundmod.client;

import com.playgroundmod.Playground;
import com.playgroundmod.entity.DollEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

public class DollRenderer extends MobEntityRenderer<DollEntity, DollModel> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(Playground.id("doll"), "main");
    private static final Identifier TEX = Playground.id("textures/entity/miss_pip.png");
    private static final RenderLayer EYES = RenderLayer.getEyes(Playground.id("textures/entity/miss_pip_eyes.png"));

    public DollRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new DollModel(ctx.getPart(LAYER)), 2.0f);
        addFeature(new FeatureRenderer<>(this) {
            @Override
            public void render(MatrixStack matrices, VertexConsumerProvider vcp, int light, DollEntity e, float limbAngle,
                               float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
                if (MathHelper.lerp(tickDelta, e.prevTurn, e.turn) < 0.6f) return;
                getContextModel().render(matrices, vcp.getBuffer(EYES), 0xF00000, OverlayTexture.DEFAULT_UV);
            }
        });
    }

    @Override
    public void render(DollEntity e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        getModel().turn = MathHelper.lerp(tickDelta, e.prevTurn, e.turn);
        super.render(e, yaw, tickDelta, matrices, vcp, light);
    }

    @Override
    protected void scale(DollEntity e, MatrixStack matrices, float amount) {
        matrices.scale(4.4f, 4.4f, 4.4f);
    }

    @Override
    public Identifier getTexture(DollEntity e) {
        return TEX;
    }
}
