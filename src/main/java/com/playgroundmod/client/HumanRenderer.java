package com.playgroundmod.client;

import com.playgroundmod.Playground;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.entity.StaffEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.util.Identifier;

/** Contestants, guards and staff all use the player shape with their own 64x64 skins. */
public class HumanRenderer<T extends MobEntity> extends BipedEntityRenderer<T, HumanModel<T>> {
    private static final Identifier[] CONTESTANT = new Identifier[16];
    private static final Identifier[] GUARD = new Identifier[3];
    private static final Identifier[] STAFF = new Identifier[4];

    static {
        for (int i = 0; i < CONTESTANT.length; i++) CONTESTANT[i] = Playground.id("textures/entity/contestant_" + i + ".png");
        String[] g = {"guard_spade", "guard_club", "guard_diamond"};
        for (int i = 0; i < GUARD.length; i++) GUARD[i] = Playground.id("textures/entity/" + g[i] + ".png");
        String[] st = {"conductor", "gentleman", "vip", "driver"};
        for (int i = 0; i < STAFF.length; i++) STAFF[i] = Playground.id("textures/entity/" + st[i] + ".png");
    }

    public HumanRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new HumanModel<>(ctx.getPart(EntityModelLayers.PLAYER)), 0.5f);
    }

    @Override
    public void render(T entity, float yaw, float tickDelta, MatrixStack matrices, VertexConsumerProvider vcp, int light) {
        HumanModel<T> m = getModel();
        if (entity instanceof GuardEntity g) {
            m.rightArmPose = g.isAiming() ? BipedEntityModel.ArmPose.CROSSBOW_HOLD : BipedEntityModel.ArmPose.ITEM;
            m.leftArmPose = BipedEntityModel.ArmPose.EMPTY;
        } else {
            m.rightArmPose = entity.getMainHandStack().isEmpty() ? BipedEntityModel.ArmPose.EMPTY : BipedEntityModel.ArmPose.ITEM;
            m.leftArmPose = BipedEntityModel.ArmPose.EMPTY;
        }
        super.render(entity, yaw, tickDelta, matrices, vcp, light);
    }

    @Override
    protected void scale(T entity, MatrixStack matrices, float amount) {
        matrices.scale(0.9375f, 0.9375f, 0.9375f);
    }

    @Override
    public Identifier getTexture(T entity) {
        if (entity instanceof ContestantEntity c) return CONTESTANT[Math.floorMod(c.getVariant(), CONTESTANT.length)];
        if (entity instanceof GuardEntity g) return GUARD[Math.floorMod(g.getVariant(), GUARD.length)];
        if (entity instanceof StaffEntity s) return STAFF[Math.floorMod(s.getRole(), STAFF.length)];
        return CONTESTANT[0];
    }
}
