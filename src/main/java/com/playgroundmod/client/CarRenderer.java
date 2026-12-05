package com.playgroundmod.client;

import com.playgroundmod.Playground;
import com.playgroundmod.entity.CarEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

public class CarRenderer extends MobEntityRenderer<CarEntity, CarModel> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(Playground.id("car"), "main");
    private static final Identifier TEX = Playground.id("textures/entity/car.png");

    public CarRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new CarModel(ctx.getPart(LAYER)), 1.2f);
    }

    @Override
    public void render(CarEntity e, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        getModel().spin = MathHelper.lerp(tickDelta, e.prevWheelSpin, e.wheelSpin);
        super.render(e, yaw, tickDelta, matrices, vcp, light);
    }

    @Override
    protected boolean hasLabel(CarEntity e) { return false; }

    @Override
    public Identifier getTexture(CarEntity e) { return TEX; }
}
