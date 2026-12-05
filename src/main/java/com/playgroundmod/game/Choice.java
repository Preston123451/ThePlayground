package com.playgroundmod.game;

import com.playgroundmod.net.Net;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * Pop a styled choice screen on a player ("Red or black?", "Odd or even?", "Help her or walk away?").
 * The callback gets the button index, or -1 if the player closed the screen with Esc.
 */
public final class Choice {
    private static final Map<UUID, IntConsumer> PENDING = new HashMap<>();

    public static void init() {
        Net.onAction("choice", (p, d) -> {
            IntConsumer c = PENDING.remove(p.getUuid());
            if (c != null) c.accept(d.getInt("index"));
        });
    }

    /**
     * @param title   small header ("GAME 4 · MARBLES")
     * @param prompt  the question
     * @param options button labels
     * @param seconds countdown shown on the screen (0 = none; on timeout the client answers -1)
     */
    public static void ask(ServerPlayerEntity p, String title, String prompt, List<String> options, int seconds, IntConsumer then) {
        PENDING.put(p.getUuid(), then);
        NbtCompound n = new NbtCompound();
        n.putString("title", title);
        n.putString("prompt", prompt);
        NbtList l = new NbtList();
        for (String o : options) l.add(NbtString.of(o));
        n.put("options", l);
        n.putInt("seconds", seconds);
        Net.send(p, "choice", n);
    }

    public static void cancel(ServerPlayerEntity p) {
        PENDING.remove(p.getUuid());
        Net.send(p, "choice_close");
    }
}
