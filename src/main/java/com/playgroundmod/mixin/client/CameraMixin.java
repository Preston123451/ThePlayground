package com.playgroundmod.mixin.client;

import com.playgroundmod.client.Cinematic;
import com.playgroundmod.client.Effects;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Takes the camera over during cutscenes; adds screen shake. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean thirdPerson;
    @Shadow protected abstract void setPos(Vec3d pos);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow public abstract Vec3d getPos();
    @Shadow public abstract float getYaw();
    @Shadow public abstract float getPitch();

    @Inject(method = "update", at = @At("TAIL"))
    private void playground$cinematic(BlockView area, Entity focused, boolean third, boolean inverse, float tickDelta, CallbackInfo ci) {
        if (Cinematic.active) {
            Cinematic.computeCamera(tickDelta);
            this.thirdPerson = true;
            setRotation(Cinematic.camYaw, Cinematic.camPitch);
            setPos(Cinematic.camPos);
        } else if (Effects.shake() > 0) {
            setPos(getPos().add(Effects.jitter(), Effects.jitter(), Effects.jitter()));
        }
    }
}
