package com.playgroundmod.mixin.client;

import com.playgroundmod.Playground;
import com.playgroundmod.client.Hud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.world.HeightLimitView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Each island set chooses its own sky (noon field, dusk rematch, night city). No dark horizon band in the void. */
@Mixin(ClientWorld.Properties.class)
public abstract class ClientWorldPropertiesMixin {
    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true)
    private void playground$time(CallbackInfoReturnable<Long> cir) {
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w != null && w.getRegistryKey().getValue().getNamespace().equals(Playground.MOD_ID) && Hud.forcedTime >= 0) {
            cir.setReturnValue(Hud.forcedTime);
        }
    }

    @Inject(method = "getSkyDarknessHeight", at = @At("HEAD"), cancellable = true)
    private void playground$noHorizonBand(HeightLimitView world, CallbackInfoReturnable<Double> cir) {
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w != null && w.getRegistryKey().getValue().getNamespace().equals(Playground.MOD_ID)) {
            cir.setReturnValue((double) world.getBottomY() - 64);
        }
    }
}
