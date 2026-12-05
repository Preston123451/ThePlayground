package com.playgroundmod.net;

import com.playgroundmod.Playground;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The whole mod talks over two generic payloads so games can add UI without registering packets:
 * <ul>
 *   <li>{@link Ui} server -> client: {@code kind} picks the client handler (see ClientUi), {@code data} is free-form.</li>
 *   <li>{@link Action} client -> server: {@code kind} picks a handler registered with {@link #onAction}.</li>
 * </ul>
 */
public final class Net {
    public record Ui(String kind, NbtCompound data) implements CustomPayload {
        public static final Id<Ui> ID = new Id<>(Playground.id("ui"));
        public static final PacketCodec<RegistryByteBuf, Ui> CODEC = PacketCodec.tuple(
                PacketCodecs.STRING, Ui::kind, PacketCodecs.UNLIMITED_NBT_COMPOUND, Ui::data, Ui::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record Action(String kind, NbtCompound data) implements CustomPayload {
        public static final Id<Action> ID = new Id<>(Playground.id("action"));
        public static final PacketCodec<RegistryByteBuf, Action> CODEC = PacketCodec.tuple(
                PacketCodecs.STRING, Action::kind, PacketCodecs.NBT_COMPOUND, Action::data, Action::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    private static final Map<String, BiConsumer<ServerPlayerEntity, NbtCompound>> ACTIONS = new HashMap<>();

    /** Register a server-side handler for a client action. Runs on the server thread. */
    public static void onAction(String kind, BiConsumer<ServerPlayerEntity, NbtCompound> handler) {
        ACTIONS.put(kind, handler);
    }

    public static void send(ServerPlayerEntity player, String kind, NbtCompound data) {
        if (ServerPlayNetworking.canSend(player, Ui.ID)) ServerPlayNetworking.send(player, new Ui(kind, data));
    }

    public static void send(ServerPlayerEntity player, String kind) {
        send(player, kind, new NbtCompound());
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Ui.ID, Ui.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.ID, Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Action.ID, (payload, ctx) -> {
            BiConsumer<ServerPlayerEntity, NbtCompound> h = ACTIONS.get(payload.kind());
            if (h != null) ctx.server().execute(() -> h.accept(ctx.player(), payload.data()));
        });
    }
}
