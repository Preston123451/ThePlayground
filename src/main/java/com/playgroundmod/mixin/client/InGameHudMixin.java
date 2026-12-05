package com.playgroundmod.mixin.client;

import com.playgroundmod.client.Cinematic;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During a cutscene the whole HUD is replaced by the cinematic overlay. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void playground$cinematicHud(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        if (Cinematic.active) {
            Cinematic.render(ctx, counter.getTickDelta(false));
            ci.cancel();
        }
    }
}
