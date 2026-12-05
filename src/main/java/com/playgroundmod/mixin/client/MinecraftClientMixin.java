package com.playgroundmod.mixin.client;

import com.playgroundmod.client.PlaygroundTitleScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swap the vanilla title screen for The Playground's (unless the player chose the vanilla one). */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void playground$titleScreen(Screen screen, CallbackInfo ci) {
        if (screen != null && screen.getClass() == TitleScreen.class && !PlaygroundTitleScreen.useVanilla) {
            ci.cancel();
            ((MinecraftClient) (Object) this).setScreen(new PlaygroundTitleScreen());
        }
    }
}
