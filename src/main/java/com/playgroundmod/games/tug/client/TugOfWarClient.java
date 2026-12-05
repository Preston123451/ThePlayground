package com.playgroundmod.games.tug.client;

import com.playgroundmod.client.Cinematic;
import com.playgroundmod.client.ClientUi;
import com.playgroundmod.client.Ui;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

/**
 * Tug of war HUD: the rope gauge (who's winning) and the pull meter. A marker sweeps back and forth;
 * press PULL as it crosses the gold zone. One press per sweep.
 */
public final class TugOfWarClient {
    private static KeyBinding pullKey;
    private static boolean active, cue, surge;
    private static float rope;
    private static int period = 24;
    private static int clock;
    private static int lastSweep = -1;
    private static float lastQ = -2;
    private static int feedback;
    private static int trickFlash;

    public static void init() {
        pullKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.playground.pull", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.playground"));
        ClientUi.on("tug_state", n -> {
            boolean was = active;
            active = n.getBoolean("active");
            rope = n.getFloat("rope");
            cue = n.getBoolean("cue");
            surge = n.getBoolean("surge");
            period = Math.max(10, n.getInt("period"));
            if (n.getBoolean("trick")) trickFlash = 30;
            if (active && !was) { clock = 0; lastSweep = -1; }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            clock++;
            if (feedback > 0) feedback--;
            if (trickFlash > 0) trickFlash--;
            while (pullKey.wasPressed()) {
                if (!active || Cinematic.active) continue;
                if (cue) { ClientUi.send("tug_trick"); continue; }
                int sweep = clock / period;
                if (sweep == lastSweep) { lastQ = -1; feedback = 8; send(-1f); continue; }
                lastSweep = sweep;
                float m = marker(0);
                float q = 1f - Math.abs(m - 0.5f) / 0.085f;
                lastQ = q;
                feedback = 10;
                send(q > 0 ? q : -1f);
                if (mc.player != null) mc.player.playSound(q > 0 ? SoundEvents.ENTITY_LEASH_KNOT_PLACE : SoundEvents.BLOCK_WOOL_BREAK, 0.8f, q > 0 ? 0.8f + q * 0.6f : 0.5f);
            }
        });
        HudRenderCallback.EVENT.register((ctx, counter) -> render(ctx, counter.getTickDelta(false)));
    }

    private static void send(float q) {
        NbtCompound d = new NbtCompound();
        d.putFloat("q", q);
        ClientUi.send("tug_pull", d);
    }

    /** Marker position 0..1, triangle wave. */
    private static float marker(float delta) {
        float ph = ((clock + delta) % period) / period;
        return ph < 0.5f ? ph * 2 : 2 - ph * 2;
    }

    private static void render(DrawContext ctx, float delta) {
        if (!active) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer font = mc.textRenderer;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        // Rope gauge: centre = even, left = your side winning.
        int gw = 220, gx = w / 2 - gw / 2, gy = h - 92;
        ctx.fill(gx - 2, gy - 2, gx + gw + 2, gy + 10, 0xC0101014);
        ctx.fill(gx, gy, gx + 18, gy + 8, 0x803DDC84);
        ctx.fill(gx + gw - 18, gy, gx + gw, gy + 8, 0x80E5383B);
        ctx.fill(w / 2, gy - 2, w / 2 + 1, gy + 10, 0xFFFFFFFF);
        int mx = (int) (w / 2 - MathHelper.clamp(rope, -1, 1) * (gw / 2 - 4));
        ctx.fill(mx - 2, gy - 3, mx + 3, gy + 11, 0xFFFF4F8B);
        ctx.drawText(font, "YOU", gx - font.getWidth("YOU") - 6, gy, 0xFF3DDC84, true);
        ctx.drawText(font, "THEM", gx + gw + 6, gy, 0xFFE5383B, true);
        // Pull meter.
        int pw = 160, px = w / 2 - pw / 2, py = gy + 18;
        ctx.fill(px - 2, py - 2, px + pw + 2, py + 10, 0xC0101014);
        int zone = (int) (pw * 0.085f);
        ctx.fill(w / 2 - zone, py, w / 2 + zone, py + 8, 0xFF000000 | Ui.GOLD);
        int m = px + (int) (marker(delta) * pw);
        ctx.fill(m - 1, py - 3, m + 2, py + 11, 0xFFFFFFFF);
        String key = pullKey.getBoundKeyLocalizedText().getString().toUpperCase();
        String label = feedback > 0 ? (lastQ > 0.6f ? "PERFECT" : lastQ > 0 ? "GOOD" : "MISS") : "PULL [" + key + "]";
        int col = feedback > 0 ? (lastQ > 0.6f ? 0xFF3DDC84 : lastQ > 0 ? 0xFFE9C46A : 0xFFE5383B) : 0xFFDDDDDD;
        Ui.centered(ctx, font, Text.literal(label), w / 2, py + 13, col, true);
        if (surge) Ui.centered(ctx, font, Text.literal("THEY'RE HEAVING — HOLD!"), w / 2, gy - 14, 0xFFE5383B, true);
        if (cue || trickFlash > 0) {
            float pulse = 1.6f + MathHelper.sin(clock * 0.8f) * 0.2f;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(w / 2f, h / 2f - 40, 0);
            ctx.getMatrices().scale(pulse, pulse, 1);
            Ui.centered(ctx, font, Text.literal(cue ? "THREE STEPS FORWARD! PRESS [" + key + "]" : "THEY STUMBLE!"), 0, 0, cue ? 0xFFFFE066 : 0xFF3DDC84, true);
            ctx.getMatrices().pop();
        }
    }
}
