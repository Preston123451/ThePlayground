package com.playgroundmod.client;

import com.playgroundmod.entity.ContestantEntity;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;

/** Player-shaped model with extra poses: hands up, pulling a rope, cowering. */
public class HumanModel<T extends LivingEntity> extends PlayerEntityModel<T> {
    public HumanModel(ModelPart root) {
        super(root, false);
    }

    @Override
    public void setAngles(T entity, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
        super.setAngles(entity, limbAngle, limbDistance, age, headYaw, headPitch);
        if (entity instanceof ContestantEntity c) {
            switch (c.getPoseId()) {
                case 1 -> { // hands up
                    rightArm.pitch = -2.9f + MathHelper.sin(age * 0.3f) * 0.1f;
                    leftArm.pitch = -2.9f + MathHelper.cos(age * 0.3f) * 0.1f;
                    rightArm.roll = 0.25f;
                    leftArm.roll = -0.25f;
                }
                case 2 -> { // pulling a rope, leaning back
                    float pull = MathHelper.sin(age * 0.5f) * 0.15f;
                    rightArm.pitch = -1.35f + pull;
                    leftArm.pitch = -1.35f + pull;
                    rightArm.yaw = -0.15f;
                    leftArm.yaw = 0.15f;
                    body.pitch = -0.25f;
                }
                case 3 -> { // cowering
                    rightArm.pitch = -2.2f;
                    leftArm.pitch = -2.2f;
                    rightArm.yaw = -0.6f;
                    leftArm.yaw = 0.6f;
                    head.pitch = 0.6f;
                }
                default -> {}
            }
            rightSleeve.copyTransform(rightArm);
            leftSleeve.copyTransform(leftArm);
            jacket.copyTransform(body);
            hat.copyTransform(head);
        }
    }
}
