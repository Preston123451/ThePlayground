package com.playgroundmod.mixin.client;

import com.playgroundmod.client.Cinematic;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No walking around during cutscenes. */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends Input {
    @Inject(method = "tick", at = @At("TAIL"))
    private void playground$freeze(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        if (Cinematic.active) {
            movementForward = 0;
            movementSideways = 0;
            pressingForward = pressingBack = pressingLeft = pressingRight = false;
            jumping = false;
            sneaking = false;
        }
    }
}
