package com.playgroundmod.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Plays a server-sent cutscene: moves the camera (see CameraMixin), freezes input (KeyboardInputMixin),
 * replaces the HUD with letterbox bars, dialog with a typewriter effect, title cards and fades.
 */
public final class Cinematic {
    private static NbtList shots;
    private static int total;
    private static int tick;
    public static boolean active;
    private static float barAnim;
    public static Vec3d camPos = Vec3d.ZERO;
    public static float camYaw, camPitch;

    public static void start(NbtCompound n) {
        shots = n.getList("shots", NbtElement.COMPOUND_TYPE);
        total = n.getInt("total");
        tick = 0;
        active = shots.size() > 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.currentScreen != null && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ChatScreen)) mc.setScreen(null);
    }

    public static void stop() {
        active = false;
        shots = null;
    }

    public static void clientTick() {
        if (active) {
            tick++;
            barAnim = Math.min(1f, barAnim + 0.08f);
            if (tick > total + 40) stop(); // server forgot to end it
        } else {
            barAnim = Math.max(0f, barAnim - 0.1f);
        }
    }

    private static NbtCompound current(float t) {
        NbtCompound cur = shots.getCompound(0);
        for (int i = 0; i < shots.size(); i++) {
            NbtCompound s = shots.getCompound(i);
            if (s.getInt("start") <= t) cur = s;
        }
        return cur;
    }

    private static Vec3d vec(NbtCompound n, String k) {
        return new Vec3d(n.getDouble(k + "x"), n.getDouble(k + "y"), n.getDouble(k + "z"));
    }

    private static float ease(float x) {
        return x < 0.5f ? 2 * x * x : 1 - (float) Math.pow(-2 * x + 2, 2) / 2;
    }

    /** Called from CameraMixin. */
    public static void computeCamera(float tickDelta) {
        if (!active || shots == null) return;
        float t = tick + tickDelta;
        NbtCompound s = current(t);
        int ticks = Math.max(1, s.getInt("ticks"));
        float f = MathHelper.clamp((t - s.getInt("start")) / ticks, 0, 1);
        if (!s.getBoolean("linear")) f = ease(f);
        Vec3d p = vec(s, "p0").lerp(vec(s, "p1"), f);
        Vec3d l = vec(s, "l0").lerp(vec(s, "l1"), f);
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null) {
            if (s.contains("followId")) {
                Entity e = mc.world.getEntityById(s.getInt("followId"));
                if (e != null) {
                    Vec3d ep = e.getLerpedPos(tickDelta);
                    p = ep.add(vec(s, "followOff"));
                    l = ep.add(0, s.getDouble("followLook"), 0);
                }
            }
            if (s.contains("lookId")) {
                Entity e = mc.world.getEntityById(s.getInt("lookId"));
                if (e != null) l = e.getLerpedPos(tickDelta).add(0, s.getDouble("lookH"), 0);
            }
        }
        float shake = s.getFloat("shake") + Effects.shake();
        if (shake > 0) {
            p = p.add((Math.random() - 0.5) * 0.1 * shake, (Math.random() - 0.5) * 0.1 * shake, (Math.random() - 0.5) * 0.1 * shake);
        }
        Vec3d d = l.subtract(p);
        double h = Math.sqrt(d.x * d.x + d.z * d.z);
        camPos = p;
        if (d.lengthSquared() > 1e-6) {
            camYaw = (float) (MathHelper.atan2(-d.x, d.z) * MathHelper.DEGREES_PER_RADIAN);
            camPitch = (float) (MathHelper.atan2(-d.y, h) * MathHelper.DEGREES_PER_RADIAN);
        }
    }

    /** Full-screen overlay while a cutscene plays (replaces the HUD). */
    public static void render(DrawContext ctx, float tickDelta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer font = mc.textRenderer;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float t = tick + tickDelta;
        NbtCompound s = shots == null ? null : current(t);
        int bar = (int) (h * 0.12f * ease(barAnim));
        float local = s == null ? 0 : t - s.getInt("start");
        int ticks = s == null ? 1 : Math.max(1, s.getInt("ticks"));

        if (s != null && s.getBoolean("black")) ctx.fill(0, 0, w, h, 0xFF000000);
        if (s != null && s.getBoolean("red")) ctx.fill(0, 0, w, h, 0x50A00000);

        // Fades
        float fade = 0;
        if (s != null) {
            int fi = s.getInt("fadeIn"), fo = s.getInt("fadeOut");
            if (fi > 0 && local < fi) fade = Math.max(fade, 1 - local / fi);
            if (fo > 0 && local > ticks - fo) fade = Math.max(fade, (local - (ticks - fo)) / fo);
        }
        if (fade > 0) ctx.fill(0, 0, w, h, ((int) (MathHelper.clamp(fade, 0, 1) * 255) << 24));

        // Letterbox
        ctx.fill(0, 0, w, bar, 0xFF000000);
        ctx.fill(0, h - bar, w, h, 0xFF000000);

        if (s == null) return;
        // Title card
        String title = s.getString("title");
        if (!title.isEmpty()) {
            float a = MathHelper.clamp(Math.min(local / 15f, (ticks - local) / 15f), 0, 1);
            int alpha = (int) (a * 255) << 24;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(w / 2f, h / 2f - 18, 0);
            ctx.getMatrices().scale(3.2f, 3.2f, 1);
            Ui.centered(ctx, font, Text.literal(title), 0, 0, 0xFFFFFF | alpha, true);
            ctx.getMatrices().pop();
            String sub = s.getString("sub");
            if (!sub.isEmpty()) {
                int lw = font.getWidth(sub) + 40;
                ctx.fill(w / 2 - lw / 2, h / 2 + 18, w / 2 + lw / 2, h / 2 + 19, 0xE9C46A | alpha);
                Ui.centered(ctx, font, Text.literal(sub), w / 2, h / 2 + 26, 0xE0E0E0 | alpha, false);
            }
        }
        // Dialog: lines are spread evenly across the shot.
        NbtList lines = s.getList("lines", NbtElement.COMPOUND_TYPE);
        if (!lines.isEmpty()) {
            float per = (float) ticks / lines.size();
            int idx = MathHelper.clamp((int) (local / per), 0, lines.size() - 1);
            NbtCompound line = lines.getCompound(idx);
            float lt = local - idx * per;
            Ui.dialog(ctx, font, line.getString("who"), line.getInt("color"), line.getString("text"), lt, w, h - bar + 2, bar);
        }
        ctx.drawTextWithShadow(font, Text.literal("ENTER: skip"), w - font.getWidth("ENTER: skip") - 6, h - 10, 0x80FFFFFF);
    }
}
