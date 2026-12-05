package com.playgroundmod.games.honeycomb.client;

import com.playgroundmod.client.ClientUi;
import net.minecraft.client.MinecraftClient;

/** Client hooks for Honeycomb: the carving screen. */
public final class HoneycombClient {
    public static void init() {
        ClientUi.on("honeycomb_open", n -> MinecraftClient.getInstance().setScreen(new HoneycombScreen(n)));
        ClientUi.on("honeycomb_close", n -> {
            if (MinecraftClient.getInstance().currentScreen instanceof HoneycombScreen) MinecraftClient.getInstance().setScreen(null);
        });
    }
}
