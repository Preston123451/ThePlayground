package com.playgroundmod.mixin.client;

import com.playgroundmod.client.Cinematic;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hide the first-person hand during cutscenes. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderHand", at = @At("HEAD"), cancellable = true)
    private void playground$noHand(Camera camera, float tickDelta, org.joml.Matrix4f matrix, CallbackInfo ci) {
        if (Cinematic.active) ci.cancel();
    }
}
