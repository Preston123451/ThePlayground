package com.playgroundmod.client;

import com.playgroundmod.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.nbt.NbtCompound;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Client dispatch for {@link Net.Ui} messages. Games register their own kinds with {@link #on}. */
public final class ClientUi {
    private static final Map<String, Consumer<NbtCompound>> HANDLERS = new HashMap<>();

    public static void on(String kind, Consumer<NbtCompound> handler) {
        HANDLERS.put(kind, handler);
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Net.Ui.ID, (payload, ctx) -> ctx.client().execute(() -> {
            Consumer<NbtCompound> h = HANDLERS.get(payload.kind());
            if (h != null) h.accept(payload.data());
        }));
    }

    /** Send an action to the server. */
    public static void send(String kind, NbtCompound data) {
        if (ClientPlayNetworking.canSend(Net.Action.ID)) ClientPlayNetworking.send(new Net.Action(kind, data));
    }

    public static void send(String kind) {
        send(kind, new NbtCompound());
    }
}
