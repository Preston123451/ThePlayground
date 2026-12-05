package com.playgroundmod.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** The in-game HUD: game header, timer, red/green light, players left, prize, objective, kill feed, subtitles, titles. */
public final class Hud {
    private static NbtCompound state = new NbtCompound();
    private static int lastTimer = -1;
    private static int timerPulse;
    private static long shownPot;

    private record FeedLine(String text, int born) {}
    private static final Deque<FeedLine> FEED = new ArrayDeque<>();

    private static String sayWho = "", sayText = "";
    private static int sayColor, sayAge, sayTicks;
    private static String titleBig = "", titleSmall = "";
    private static int titleAge, titleTicks;
    private static int clock;
    private static String lastLight = "";
    private static int lightFlash;

    // elimination overlay
    private static int elimAge = -1;
    private static String elimReason = "", elimNumber = "";

    /** Forced sky time for the island (-1 = vanilla). Read by ClientWorldPropertiesMixin. */
    public static long forcedTime = -1;

    public static void onHud(NbtCompound n) {
        state = n;
        forcedTime = n.contains("time") ? n.getLong("time") : (n.isEmpty() ? -1 : 6000);
        if (n.isEmpty()) forcedTime = -1;
        int timer = n.contains("timer") ? n.getInt("timer") : -1;
        if (timer != lastTimer) { timerPulse = 6; lastTimer = timer; }
        String light = n.getString("light");
        if (!light.equals(lastLight)) { lightFlash = 10; lastLight = light; }
    }

    public static void onStep(NbtCompound n) {
        elimAge = -1;
        FEED.clear();
        sayTicks = 0;
    }

    public static void onFeed(NbtCompound n) {
        FEED.addFirst(new FeedLine(n.getString("text"), clock));
        while (FEED.size() > 7) FEED.removeLast();
    }

    public static void onSay(NbtCompound n) {
        sayWho = n.getString("who");
        sayText = n.getString("text");
        sayColor = n.getInt("color");
        sayTicks = n.getInt("ticks");
        sayAge = 0;
    }

    public static void onTitle(NbtCompound n) {
        titleBig = n.getString("big");
        titleSmall = n.getString("small");
        titleTicks = n.getInt("ticks");
        titleAge = 0;
    }

    public static void onEliminated(NbtCompound n) {
        elimAge = 0;
        elimReason = n.getString("reason");
        elimNumber = n.getString("number");
        if (n.getBoolean("allOut")) Screens.openRetryLater(50);
    }

    public static void tick() {
        clock++;
        if (sayTicks > 0) { sayAge++; if (sayAge > sayTicks) sayTicks = 0; }
        if (titleTicks > 0) { titleAge++; if (titleAge > titleTicks) titleTicks = 0; }
        if (timerPulse > 0) timerPulse--;
        if (lightFlash > 0) lightFlash--;
        if (elimAge >= 0) elimAge++;
        long pot = state.getLong("pot");
        if (shownPot != pot) shownPot += Math.max(1, (pot - shownPot) / 8) * Long.signum(pot - shownPot);
    }

    public static void render(DrawContext ctx, RenderTickCounter counter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden) return;
        TextRenderer font = mc.textRenderer;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        Effects.render(ctx);
        if (!state.isEmpty() && !state.getString("game").isEmpty()) {
            // Header
            String game = state.getString("game");
            int gw = font.getWidth(game);
            ctx.fill(w / 2 - gw / 2 - 10, 4, w / 2 + gw / 2 + 10, 17, Ui.PANEL);
            ctx.fill(w / 2 - gw / 2 - 10, 17, w / 2 + gw / 2 + 10, 18, 0xFF000000 | Ui.PINK);
            Ui.centered(ctx, font, Text.literal(game), w / 2, 7, 0xFFFFFFFF, false);
            int y = 22;
            if (state.contains("timer")) {
                int sec = state.getInt("timer");
                float scale = 2.2f + (timerPulse > 0 && sec <= 10 ? timerPulse * 0.05f : 0);
                int col = sec <= 10 ? Ui.RED : 0xFFFFFF;
                ctx.getMatrices().push();
                ctx.getMatrices().translate(w / 2f, y, 0);
                ctx.getMatrices().scale(scale, scale, 1);
                Ui.centered(ctx, font, Text.literal(Ui.clock(sec)), 0, 0, 0xFF000000 | col, true);
                ctx.getMatrices().pop();
                y += 24;
            }
            String light = state.getString("light");
            if (!light.isEmpty()) {
                boolean red = light.equals("red");
                boolean amber = light.equals("yellow");
                String label = red ? "RED LIGHT" : amber ? "GET READY" : "GREEN LIGHT";
                int col = red ? Ui.RED : amber ? 0xFFB020 : Ui.GREEN;
                float pop = 1f + lightFlash * 0.03f;
                int lw = (int) ((font.getWidth(label) * 2 + 30) * pop);
                ctx.getMatrices().push();
                ctx.getMatrices().translate(w / 2f, y + 10, 0);
                ctx.getMatrices().scale(pop, pop, 1);
                ctx.fill(-lw / 2, -10, lw / 2, 12, 0xD0000000 | (red ? 0x400000 : 0x003010));
                ctx.fill(-lw / 2, 11, lw / 2, 13, 0xFF000000 | col);
                ctx.getMatrices().scale(2, 2, 1);
                Ui.centered(ctx, font, Text.literal(label), 0, -4, 0xFF000000 | col, true);
                ctx.getMatrices().pop();
                if (red) {
                    int a = (int) (40 + 30 * Math.sin(clock * 0.4)) << 24;
                    ctx.fill(0, 0, w, 3, a | 0xE5383B);
                    ctx.fill(0, h - 3, w, h, a | 0xE5383B);
                }
                y += 30;
            }
            // Left panel: players, prize, info, objective
            int px = 6, py = 6;
            int alive = state.getInt("alive");
            String l1 = "PLAYERS  " + alive;
            String l2 = "PRIZE  " + Ui.money(shownPot);
            int pw = Math.max(font.getWidth(l1), font.getWidth(l2)) + 18;
            Ui.panel(ctx, px, py, px + pw, py + 26, Ui.PINK);
            ctx.drawText(font, l1, px + 8, py + 4, 0xFFFFFFFF, false);
            ctx.drawText(font, l2, px + 8, py + 15, 0xFF000000 | Ui.GOLD, false);
            py += 30;
            String info = state.getString("info");
            if (!info.isEmpty()) {
                for (var line : font.wrapLines(Text.literal(info), 180)) {
                    ctx.fill(px, py - 1, px + 186, py + 10, 0x90000000);
                    ctx.drawText(font, line, px + 4, py, 0xFFDDDDDD, false);
                    py += 11;
                }
                py += 3;
            }
            String obj = state.getString("objective");
            if (!obj.isEmpty()) {
                List<net.minecraft.text.OrderedText> lines = font.wrapLines(Text.literal(obj), 180);
                Ui.panel(ctx, px, py, px + 192, py + 6 + lines.size() * 10, Ui.TEAL);
                int oy = py + 4;
                for (var line : lines) { ctx.drawText(font, line, px + 8, oy, 0xFFFFFFFF, false); oy += 10; }
            }
        }
        // Kill feed
        int fy = 6;
        List<FeedLine> dead = new ArrayList<>();
        for (FeedLine f : FEED) {
            int age = clock - f.born;
            if (age > 140) { dead.add(f); continue; }
            int a = (int) (MathHelper.clamp((140 - age) / 30f, 0, 1) * 255);
            int fw = font.getWidth(f.text) + 12;
            ctx.fill(w - fw - 6, fy, w - 6, fy + 12, (a * 3 / 4) << 24);
            ctx.fill(w - 8, fy, w - 6, fy + 12, (a << 24) | Ui.RED);
            ctx.drawText(font, f.text, w - fw, fy + 2, (a << 24) | 0xFFFFFF, false);
            fy += 14;
        }
        FEED.removeAll(dead);
        // Subtitle
        if (sayTicks > 0) Ui.dialog(ctx, font, sayWho, sayColor, sayText, sayAge + counter.getTickDelta(false), w, h - 100, 0);
        // Title
        if (titleTicks > 0) {
            float a = MathHelper.clamp(Math.min(titleAge / 8f, (titleTicks - titleAge) / 12f), 0, 1);
            int alpha = Math.max(4, (int) (a * 255)) << 24;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(w / 2f, h / 2f - 40, 0);
            ctx.getMatrices().scale(3.5f, 3.5f, 1);
            Ui.centered(ctx, font, Text.literal(titleBig), 0, 0, alpha | 0xFFFFFF, true);
            ctx.getMatrices().pop();
            if (!titleSmall.isEmpty()) Ui.centered(ctx, font, Text.literal(titleSmall), w / 2, h / 2 - 2, alpha | 0xE0E0E0, true);
        }
        // Eliminated
        if (elimAge >= 0) {
            float a = MathHelper.clamp(elimAge / 10f, 0, 1);
            ctx.fill(0, 0, w, h, ((int) (a * 110) << 24) | 0x600000);
            ctx.getMatrices().push();
            ctx.getMatrices().translate(w / 2f, h / 2f - 30, 0);
            ctx.getMatrices().scale(3f, 3f, 1);
            Ui.centered(ctx, font, Text.literal("ELIMINATED"), 0, 0, ((int) (a * 255) << 24) | 0xFF3B3B, true);
            ctx.getMatrices().pop();
            Ui.centered(ctx, font, Text.literal("Player " + elimNumber + " · " + elimReason), w / 2, h / 2 + 2, ((int) (a * 255) << 24) | 0xFFFFFF, true);
        }
    }

    public static void clearAll() {
        state = new NbtCompound();
        forcedTime = -1;
        elimAge = -1;
        FEED.clear();
        sayTicks = 0;
        titleTicks = 0;
    }
}
