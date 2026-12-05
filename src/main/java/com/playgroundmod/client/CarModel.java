package com.playgroundmod.client;

import com.playgroundmod.entity.CarEntity;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.entity.model.SinglePartEntityModel;

/**
 * A boxy sedan, front at -Z. Texture 256x128:
 * <pre>
 *  body   34x10x70 at uv (0,0)    -> 208x80   (sides, hood, trunk, grille at front -Z face)
 *  cabin  30x12x36 at uv (0,80)   -> 132x48   (windows)
 *  wheel  4x8x8    at uv (140,80) -> 24x16
 *  lamp   6x3x1    at uv (140,96) -> 14x4     (headlights, emissive-looking)
 * </pre>
 */
public class CarModel extends SinglePartEntityModel<CarEntity> {
    private final ModelPart root;
    private final ModelPart[] wheels = new ModelPart[4];
    public float spin;

    public CarModel(ModelPart root) {
        this.root = root;
        for (int i = 0; i < 4; i++) wheels[i] = root.getChild("wheel" + i);
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData r = data.getRoot();
        r.addChild("body", ModelPartBuilder.create().uv(0, 0).cuboid(-17, 8, -35, 34, 10, 70), ModelTransform.NONE);
        r.addChild("cabin", ModelPartBuilder.create().uv(0, 80).cuboid(-15, -4, -14, 30, 12, 36), ModelTransform.NONE);
        r.addChild("lamp_l", ModelPartBuilder.create().uv(140, 96).cuboid(8, 10, -35.6f, 6, 3, 1), ModelTransform.NONE);
        r.addChild("lamp_r", ModelPartBuilder.create().uv(140, 96).cuboid(-14, 10, -35.6f, 6, 3, 1), ModelTransform.NONE);
        float[][] pos = {{-17, 20, -22}, {17, 20, -22}, {-17, 20, 22}, {17, 20, 22}};
        for (int i = 0; i < 4; i++) {
            r.addChild("wheel" + i, ModelPartBuilder.create().uv(140, 80).cuboid(-2, -4, -4, 4, 8, 8),
                    ModelTransform.pivot(pos[i][0], pos[i][1], pos[i][2]));
        }
        return TexturedModelData.of(data, 256, 128);
    }

    @Override
    public ModelPart getPart() {
        return root;
    }

    @Override
    public void setAngles(CarEntity e, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
        for (ModelPart w : wheels) w.pitch = spin;
    }
}
