package com.playgroundmod.client;

import com.playgroundmod.entity.ModEntities;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class PlaygroundClient implements ClientModInitializer {
    private static KeyBinding reloadKey, skipKey;

    @Override
    public void onInitializeClient() {
        EntityModelLayerRegistry.registerModelLayer(DollRenderer.LAYER, DollModel::getTexturedModelData);
        EntityModelLayerRegistry.registerModelLayer(CarRenderer.LAYER, CarModel::getTexturedModelData);
        EntityRendererRegistry.register(ModEntities.CONTESTANT, HumanRenderer::new);
        EntityRendererRegistry.register(ModEntities.GUARD, HumanRenderer::new);
        EntityRendererRegistry.register(ModEntities.STAFF, HumanRenderer::new);
        EntityRendererRegistry.register(ModEntities.DOLL, DollRenderer::new);
        EntityRendererRegistry.register(ModEntities.CAR, CarRenderer::new);

        ClientUi.init();
        ClientUi.on("cutscene", Cinematic::start);
        ClientUi.on("cutscene_end", n -> Cinematic.stop());
        ClientUi.on("hud", Hud::onHud);
        ClientUi.on("step", n -> { Hud.onStep(n); Screens.closeIf(Screens.RetryScreen.class); });
        ClientUi.on("say", Hud::onSay);
        ClientUi.on("title", Hud::onTitle);
        ClientUi.on("feed", Hud::onFeed);
        ClientUi.on("eliminated", Hud::onEliminated);
        ClientUi.on("recoil", Effects::recoil);
        ClientUi.on("snap", Effects::snap);
        ClientUi.on("choice", Screens::choice);
        ClientUi.on("choice_close", n -> Screens.closeIf(Screens.ChoiceScreen.class));
        ClientUi.on("vote", n -> net.minecraft.client.MinecraftClient.getInstance().setScreen(new Screens.VoteScreen(n)));
        ClientUi.on("vote_tally", n -> {
            if (net.minecraft.client.MinecraftClient.getInstance().currentScreen instanceof Screens.VoteScreen v) v.tally(n);
        });
        ClientUi.on("vote_close", n -> Screens.closeIf(Screens.VoteScreen.class));
        ClientGames.init();

        reloadKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.playground.reload", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.playground"));
        skipKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.playground.skip", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_ENTER, "key.categories.playground"));

        HudRenderCallback.EVENT.register(Hud::render);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Cinematic.clientTick();
            Hud.tick();
            Effects.tick();
            Screens.tick();
            while (reloadKey.wasPressed()) ClientUi.send("reload");
            while (skipKey.wasPressed()) if (Cinematic.active) ClientUi.send("skip");
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> { Cinematic.stop(); Hud.clearAll(); });
    }
}
