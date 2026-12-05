package com.playgroundmod.client;

import com.playgroundmod.entity.DollEntity;
import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;
import net.minecraft.util.math.MathHelper;

/**
 * Miss Pip, a wind-up music-box girl. Model units are pixels; the renderer scales her up 4.4x.
 * Texture (64x64) layout, standard Minecraft box UVs:
 * <pre>
 *  head   12x12x12 at uv (0,0)   -> 48x24   face on the front (-Z) square at (12..24, 12..24)
 *  bun    4x4x4    at uv (48,0)  -> 16x8    (both buns, mirrored)
 *  bow    6x3x1    at uv (48,8)  -> 14x4    ribbon on the back of the head
 *  body   8x8x6    at uv (0,24)  -> 28x14
 *  skirt  14x6x12  at uv (0,38)  -> 52x18
 *  arm    3x12x3   at uv (28,24) -> 12x15   (mirrored for left)
 *  leg    3x12x3   at uv (40,24) -> 12x15   (mirrored for left)
 * </pre>
 */
public class DollModel extends SinglePartEntityModel<DollEntity> {
    private final ModelPart root, head, rightArm, leftArm, skirt;
    public float turn;

    public DollModel(ModelPart root) {
        this.root = root;
        this.head = root.getChild("head");
        this.rightArm = root.getChild("right_arm");
        this.leftArm = root.getChild("left_arm");
        this.skirt = root.getChild("skirt");
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData r = data.getRoot();
        ModelPartData head = r.addChild("head", ModelPartBuilder.create().uv(0, 0).cuboid(-6, -12, -6, 12, 12, 12), ModelTransform.pivot(0, 0, 0));
        head.addChild("bun_r", ModelPartBuilder.create().uv(48, 0).cuboid(-10, -11, -1, 4, 4, 4), ModelTransform.NONE);
        head.addChild("bun_l", ModelPartBuilder.create().uv(48, 0).mirrored().cuboid(6, -11, -1, 4, 4, 4), ModelTransform.NONE);
        head.addChild("bow", ModelPartBuilder.create().uv(48, 8).cuboid(-3, -9, 6, 6, 3, 1), ModelTransform.NONE);
        r.addChild("body", ModelPartBuilder.create().uv(0, 24).cuboid(-4, 0, -3, 8, 8, 6), ModelTransform.pivot(0, 0, 0));
        r.addChild("skirt", ModelPartBuilder.create().uv(0, 38).cuboid(-7, 0, -6, 14, 6, 12, new Dilation(0)), ModelTransform.pivot(0, 7, 0));
        r.addChild("right_arm", ModelPartBuilder.create().uv(28, 24).cuboid(-1.5f, -1, -1.5f, 3, 12, 3), ModelTransform.pivot(-5.5f, 1, 0));
        r.addChild("left_arm", ModelPartBuilder.create().uv(28, 24).mirrored().cuboid(-1.5f, -1, -1.5f, 3, 12, 3), ModelTransform.pivot(5.5f, 1, 0));
        r.addChild("right_leg", ModelPartBuilder.create().uv(40, 24).cuboid(-1.5f, 0, -1.5f, 3, 12, 3), ModelTransform.pivot(-2.2f, 12, 0));
        r.addChild("left_leg", ModelPartBuilder.create().uv(40, 24).mirrored().cuboid(-1.5f, 0, -1.5f, 3, 12, 3), ModelTransform.pivot(2.2f, 12, 0));
        return TexturedModelData.of(data, 64, 64);
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(DollEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
        // Body faces away from the field (towards the tree); the head swings round 180 degrees to watch.
        float eased = turn * turn * (3 - 2 * turn);
        head.yaw = MathHelper.PI * eased;
        head.roll = MathHelper.sin(age * 0.15f) * 0.05f * (1 - eased);
        float sway = (1 - eased);
        rightArm.roll = 0.2f + MathHelper.sin(age * 0.2f) * 0.12f * sway;
        leftArm.roll = -0.2f - MathHelper.sin(age * 0.2f) * 0.12f * sway;
        rightArm.pitch = MathHelper.cos(age * 0.2f) * 0.1f * sway;
        leftArm.pitch = -MathHelper.cos(age * 0.2f) * 0.1f * sway;
        skirt.yaw = MathHelper.sin(age * 0.1f) * 0.04f * sway;
    }
}
