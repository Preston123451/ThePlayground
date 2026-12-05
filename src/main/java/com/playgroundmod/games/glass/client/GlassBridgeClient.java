package com.playgroundmod.games.glass.client;

import com.playgroundmod.games.glass.GlassBridgeGame;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.render.RenderLayer;

public final class GlassBridgeClient {
    public static void init() {
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderLayer.getTranslucent(), GlassBridgeGame.TEMPERED, GlassBridgeGame.FRAGILE);
    }
}
