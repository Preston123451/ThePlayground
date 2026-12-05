package com.playgroundmod.games.honeycomb.client;

import com.playgroundmod.client.ClientUi;
import com.playgroundmod.client.Ui;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Carve the shape out of a honeycomb disc. Hold the left mouse button and trace the pressed line with the needle.
 * Pressing off the line or dragging too fast builds cracks; at 100% the candy breaks.
 * L licks the back of the candy (softer for a while, but you can't carve while licking). Three licks.
 */
public class HoneycombScreen extends Screen {
    private final String shape;
    private final boolean hint;
    private int ticksLeft;
    private final List<float[]> samples = new ArrayList<>();
    private boolean[] carved;
    private float crack;
    private int licks = 3, licking, soft;
    private boolean down;
    private double mx, my, lastX = Double.NaN, lastY;
    private int result; // 0 playing, 1 done, -1 broken
    private int resultT;
    private final float tolUnit, crackMult;
    private final List<float[][]> crackPaths = new ArrayList<>();
    private final List<float[]> bubbles = new ArrayList<>();
    private int age;
    private int carvedCount;

    public HoneycombScreen(NbtCompound n) {
        super(Text.literal("Honeycomb"));
        shape = n.getString("shape");
        hint = n.getBoolean("hint");
        ticksLeft = n.getInt("seconds") * 20;
        switch (shape) {
            case "circle" -> { tolUnit = 0.075f; crackMult = 0.8f; }
            case "triangle" -> { tolUnit = 0.065f; crackMult = 1.0f; }
            case "star" -> { tolUnit = 0.055f; crackMult = 1.25f; }
            default -> { tolUnit = 0.05f; crackMult = 1.5f; }
        }
        buildShape();
        carved = new boolean[samples.size()];
        Random r = new Random(shape.hashCode());
        for (int i = 0; i < 9; i++) {
            float a = (float) (r.nextFloat() * Math.PI * 2);
            float[][] path = new float[6][2];
            float x = MathHelper.cos(a) * 0.98f, y = MathHelper.sin(a) * 0.98f;
            for (int k = 0; k < 6; k++) {
                path[k][0] = x; path[k][1] = y;
                a += (r.nextFloat() - 0.5f) * 1.2f;
                x -= MathHelper.cos(a) * 0.12f;
                y -= MathHelper.sin(a) * 0.12f;
            }
            crackPaths.add(path);
        }
        for (int i = 0; i < 140; i++) {
            float a = (float) (r.nextFloat() * Math.PI * 2), d = (float) Math.sqrt(r.nextFloat()) * 0.95f;
            bubbles.add(new float[]{MathHelper.cos(a) * d, MathHelper.sin(a) * d, 0.012f + r.nextFloat() * 0.025f});
        }
    }

    private void poly(float[][] pts, boolean closed) {
        int n = pts.length;
        for (int i = 0; i < (closed ? n : n - 1); i++) {
            float[] a = pts[i], b = pts[(i + 1) % n];
            float len = (float) Math.hypot(b[0] - a[0], b[1] - a[1]);
            int steps = Math.max(1, (int) (len / 0.028f));
            for (int k = 0; k < steps; k++) {
                float f = (float) k / steps;
                samples.add(new float[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f});
            }
        }
        if (!closed) samples.add(pts[n - 1]);
    }

    private float[][] arc(float cx, float cy, float r, float a0, float a1, int n) {
        float[][] p = new float[n + 1][2];
        for (int i = 0; i <= n; i++) {
            float a = a0 + (a1 - a0) * i / n;
            p[i][0] = cx + MathHelper.cos(a) * r;
            p[i][1] = cy + MathHelper.sin(a) * r;
        }
        return p;
    }

    private void buildShape() {
        float pi = MathHelper.PI;
        switch (shape) {
            case "circle" -> poly(arc(0, 0, 0.55f, 0, 2 * pi, 64), true);
            case "triangle" -> {
                float[][] t = new float[3][2];
                for (int i = 0; i < 3; i++) {
                    float a = -pi / 2 + i * 2 * pi / 3;
                    t[i][0] = MathHelper.cos(a) * 0.62f;
                    t[i][1] = MathHelper.sin(a) * 0.62f + 0.08f;
                }
                poly(t, true);
            }
            case "star" -> {
                float[][] t = new float[10][2];
                for (int i = 0; i < 10; i++) {
                    float a = -pi / 2 + i * pi / 5;
                    float r = i % 2 == 0 ? 0.66f : 0.27f;
                    t[i][0] = MathHelper.cos(a) * r;
                    t[i][1] = MathHelper.sin(a) * r + 0.04f;
                }
                poly(t, true);
            }
            default -> {
                // Umbrella: canopy (upper half-circle), scalloped hem, then the shaft and the hooked handle.
                List<float[]> pts = new ArrayList<>();
                for (float[] p : arc(0, -0.05f, 0.6f, pi, 2 * pi, 40)) pts.add(p);
                for (int k = 2; k >= 0; k--) {
                    float cx = -0.4f + k * 0.4f;
                    float[][] sc = arc(cx, -0.05f, 0.2f, 0, -pi, 12);
                    for (int i = 1; i < sc.length; i++) pts.add(sc[i]);
                }
                poly(pts.toArray(new float[0][]), true);
                List<float[]> handle = new ArrayList<>();
                handle.add(new float[]{0, -0.25f});
                handle.add(new float[]{0, 0.45f});
                float[][] hook = arc(-0.11f, 0.45f, 0.11f, 0, pi, 10);
                for (int i = 1; i < hook.length; i++) handle.add(hook[i]);
                poly(handle.toArray(new float[0][]), false);
            }
        }
    }

    private float radius() { return Math.min(width, height) * 0.33f; }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0) { down = true; lastX = x; lastY = y; }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0) down = false;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_L && result == 0 && licks > 0 && licking == 0) {
            licks--;
            licking = 30;
            soft = 170;
            if (client != null && client.player != null) client.player.playSound(SoundEvents.ENTITY_GENERIC_DRINK, 0.6f, 1.4f);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void tick() {
        age++;
        if (ticksLeft > 0) ticksLeft--;
        if (result != 0) {
            if (++resultT > 45) close();
            return;
        }
        if (licking > 0) { licking--; lastX = Double.NaN; return; }
        if (soft > 0) soft--;
        if (!down) { lastX = Double.NaN; return; }
        float R = radius();
        float cx = width / 2f, cy = height / 2f + 10;
        double tol = R * tolUnit;
        double px = mx, py = my;
        double ox = Double.isNaN(lastX) ? px : lastX, oy = Double.isNaN(lastX) ? py : lastY;
        double speed = Math.hypot(px - ox, py - oy);
        float gain = 0;
        // Too fast: the needle skips and jars the candy.
        double limit = R * 0.2;
        if (speed > limit) gain += (float) ((speed - limit) / R * 55);
        // Distance from the line.
        double best = Double.MAX_VALUE;
        int steps = Math.max(1, (int) (speed / 2));
        for (int s = 0; s <= steps; s++) {
            double f = (double) s / steps;
            double x = ox + (px - ox) * f, y = oy + (py - oy) * f;
            for (int i = 0; i < samples.size(); i++) {
                float[] p = samples.get(i);
                double d = Math.hypot(cx + p[0] * R - x, cy + p[1] * R - y);
                if (d < best && s == steps) best = d;
                if (d <= tol && !carved[i]) { carved[i] = true; carvedCount++; }
            }
        }
        double inside = Math.hypot(px - cx, py - cy);
        if (inside > R * 1.02) best = 0; // off the candy entirely: harmless
        if (best > tol) gain += (float) ((best - tol) / R * 26);
        else gain += 0.04f; // even good carving stresses the candy a little
        if (soft > 0) gain *= 0.35f;
        crack += gain * crackMult;
        if (gain > 1.2f && client != null && client.player != null)
            client.player.playSound(SoundEvents.BLOCK_GLASS_HIT, 0.4f, 1.6f + (float) Math.random() * 0.3f);
        lastX = px;
        lastY = py;
        if (crack >= 100) {
            crack = 100;
            result = -1;
            ClientUi.send("honeycomb_crack");
            if (client != null && client.player != null) client.player.playSound(SoundEvents.BLOCK_GLASS_BREAK, 1f, 1.3f);
        } else if (carvedCount >= samples.size() * 0.97) {
            result = 1;
            ClientUi.send("honeycomb_done");
            if (client != null && client.player != null) client.player.playSound(SoundEvents.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        }
    }

    @Override public boolean shouldPause() { return false; }
    @Override public boolean shouldCloseOnEsc() { return result != 0; }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0xC0000000);
    }

    private void disc(DrawContext ctx, float cx, float cy, float r, int color) {
        for (int dy = (int) -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
            ctx.fill((int) cx - half, (int) cy + dy, (int) cx + half, (int) cy + dy + 1, color);
        }
    }

    private void line(DrawContext ctx, float x1, float y1, float x2, float y2, int color) {
        int n = (int) Math.max(1, Math.hypot(x2 - x1, y2 - y1));
        for (int i = 0; i <= n; i++) {
            float f = (float) i / n;
            int x = (int) (x1 + (x2 - x1) * f), y = (int) (y1 + (y2 - y1) * f);
            ctx.fill(x, y, x + 1, y + 1, color);
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        mx = mouseX;
        my = mouseY;
        super.render(ctx, mouseX, mouseY, delta);
        float R = radius();
        float cx = width / 2f, cy = height / 2f + 10;
        // Tin, then the candy.
        disc(ctx, cx, cy, R * 1.16f, 0xFF8E949C);
        disc(ctx, cx, cy, R * 1.1f, 0xFFB7BEC6);
        disc(ctx, cx, cy, R, 0xFFB9792A);
        disc(ctx, cx, cy, R * 0.94f, licking > 0 || soft > 0 ? 0xFFE0A84E : 0xFFD99A3C);
        for (float[] b : bubbles) disc(ctx, cx + b[0] * R, cy + b[1] * R, Math.max(1, b[2] * R), 0x55FFF1C2);
        // Pressed shape line.
        for (int i = 0; i < samples.size(); i++) {
            float[] p = samples.get(i);
            int x = (int) (cx + p[0] * R), y = (int) (cy + p[1] * R);
            if (carved[i]) ctx.fill(x - 1, y - 1, x + 2, y + 2, 0xFF3A1F08);
            else ctx.fill(x, y, x + 1, y + 1, 0xFF8A5520);
        }
        // Cracks grow from the rim.
        float shown = crack / 100f * crackPaths.size();
        for (int i = 0; i < crackPaths.size(); i++) {
            float amount = MathHelper.clamp(shown - i, 0, 1);
            if (amount <= 0) break;
            float[][] path = crackPaths.get(i);
            int segs = (int) Math.ceil(amount * (path.length - 1));
            for (int k = 0; k < segs; k++)
                line(ctx, cx + path[k][0] * R, cy + path[k][1] * R, cx + path[k + 1][0] * R, cy + path[k + 1][1] * R, 0xFF2A1405);
        }
        if (result == -1) {
            line(ctx, cx - R, cy - R * 0.2f, cx + R, cy + R * 0.3f, 0xFF1A0A00);
            line(ctx, cx - R * 0.2f, cy - R, cx + R * 0.1f, cy + R, 0xFF1A0A00);
        }
        // Needle.
        if (result == 0 && licking == 0) {
            line(ctx, mouseX, mouseY, mouseX + 26, mouseY - 34, 0xFFDADDE2);
            line(ctx, mouseX + 1, mouseY, mouseX + 27, mouseY - 34, 0xFF9DA3AA);
            ctx.fill(mouseX - 1, mouseY - 1, mouseX + 1, mouseY + 1, down ? 0xFFFF4F8B : 0xFFFFFFFF);
        }
        // Header: shape, timer, crack meter, progress.
        String name = shape.toUpperCase();
        Ui.centered(ctx, textRenderer, Text.literal("HONEYCOMB · " + name), width / 2, 8, 0xFF000000 | Ui.PINK, false);
        int sec = ticksLeft / 20;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(width / 2f, 20, 0);
        ctx.getMatrices().scale(2, 2, 1);
        Ui.centered(ctx, textRenderer, Text.literal(Ui.clock(sec)), 0, 0, sec <= 10 ? 0xFFFF5555 : 0xFFFFFFFF, true);
        ctx.getMatrices().pop();
        int bw = 160, bx = width / 2 - bw / 2, by = height - 28;
        ctx.fill(bx, by, bx + bw, by + 6, 0xA0000000);
        ctx.fill(bx, by, bx + (int) (bw * crack / 100f), by + 6, crack > 70 ? 0xFFE5383B : crack > 40 ? 0xFFE9C46A : 0xFFC08A40);
        ctx.drawText(textRenderer, "CRACKS", bx - 44, by - 1, 0xFFCCCCCC, false);
        int prog = (int) (100f * carvedCount / Math.max(1, samples.size()));
        ctx.drawText(textRenderer, prog + "% carved", bx + bw + 8, by - 1, 0xFFCCCCCC, false);
        String help = licking > 0 ? "Licking the back..." : "Hold LEFT MOUSE and trace the line. Slowly." + (hint ? "   L: lick the back (" + licks + ")" : "");
        Ui.centered(ctx, textRenderer, Text.literal(help), width / 2, height - 14, soft > 0 ? 0xFF9BE7C4 : 0xFFAAAAAA, false);
        if (result != 0) {
            ctx.getMatrices().push();
            ctx.getMatrices().translate(width / 2f, height / 2f - 10, 0);
            ctx.getMatrices().scale(3, 3, 1);
            Ui.centered(ctx, textRenderer, Text.literal(result > 0 ? "PASSED" : "CRACKED"), 0, 0, result > 0 ? 0xFF3DDC84 : 0xFFFF3B3B, true);
            ctx.getMatrices().pop();
        }
    }
}
