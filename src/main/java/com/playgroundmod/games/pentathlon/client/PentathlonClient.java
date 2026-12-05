package com.playgroundmod.games.pentathlon.client;

import com.playgroundmod.client.ClientUi;
import com.playgroundmod.client.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

/** The pentathlon timing mini-game: a marker sweeps a bar; hit SPACE or click inside the gold zone. */
public final class PentathlonClient {
    public static void init() {
        ClientUi.on("penta_play", n -> MinecraftClient.getInstance().setScreen(new PentaScreen(n)));
        ClientUi.on("penta_close", n -> {
            if (MinecraftClient.getInstance().currentScreen instanceof PentaScreen ps) ps.abandon();
        });
    }

    static class PentaScreen extends Screen {
        private final String name, desc;
        private final int hitsNeeded;
        private float zone, speed;
        private final int station;
        private float zoneAt;
        private int hits;
        private long startNs = System.nanoTime();
        private double phaseOffset;
        private boolean sent;
        private int resultTicks = -1;
        private boolean success;
        private int flash;
        private int flashColor;

        PentaScreen(NbtCompound n) {
            super(Text.literal(n.getString("name")));
            name = n.getString("name");
            desc = n.getString("desc");
            hitsNeeded = Math.max(1, n.getInt("hits"));
            zone = n.getFloat("zone");
            speed = n.getFloat("speed");
            station = n.getInt("station");
            zoneAt = 0.3f + (float) Math.random() * 0.4f;
        }

        @Override public boolean shouldPause() { return false; }

        /** Marker position 0..1, ping-pong. */
        private float marker() {
            double secs = (System.nanoTime() - startNs) / 1e9 + phaseOffset;
            double p = (secs * speed) % 2.0;
            return (float) (p < 1 ? p : 2 - p);
        }

        private void hit() {
            if (resultTicks >= 0) return;
            float m = marker();
            float sound = 1f;
            if (Math.abs(m - zoneAt) <= zone / 2) {
                hits++;
                flash = 6;
                flashColor = Ui.GREEN;
                sound = 1.2f + hits * 0.08f;
                play(station == 3 ? SoundEvents.ENTITY_SNOWBALL_THROW : SoundEvents.BLOCK_WOOD_HIT, sound);
                if (hits >= hitsNeeded) {
                    finish(true);
                    return;
                }
                // Next beat: move the zone, speed up, tighten (jegi especially).
                zoneAt = 0.12f + (float) Math.random() * 0.76f;
                speed *= station == 2 ? 1.12f : 1.06f;
                if (station == 2) zone = Math.max(0.09f, zone - 0.018f);
            } else {
                flash = 8;
                flashColor = Ui.RED;
                play(SoundEvents.BLOCK_WOOD_BREAK, 0.7f);
                finish(false);
            }
        }

        private void play(net.minecraft.sound.SoundEvent e, float pitch) {
            MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.master(e, pitch));
        }

        private void finish(boolean ok) {
            success = ok;
            resultTicks = ok ? 18 : 22;
            if (!sent) {
                sent = true;
                NbtCompound d = new NbtCompound();
                d.putBoolean("ok", ok);
                ClientUi.send("penta_result", d);
            }
        }

        void abandon() {
            sent = true;
            super.close();
        }

        @Override
        public void tick() {
            if (flash > 0) flash--;
            if (resultTicks > 0 && --resultTicks == 0) super.close();
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) { hit(); return true; }
            return super.keyPressed(key, scan, mods);
        }

        @Override
        public boolean mouseClicked(double x, double y, int button) {
            hit();
            return true;
        }

        @Override
        public void close() {
            if (!sent) finish(false);
            super.close();
        }

        @Override
        public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
            ctx.fill(0, 0, width, height, 0x70000000);
        }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            super.render(ctx, mouseX, mouseY, delta);
            int cx = width / 2, cy = height / 2;
            int bw = Math.min(300, width - 60), bh = 18;
            int bx = cx - bw / 2, by = cy - 4;
            Ui.panel(ctx, bx - 16, cy - 70, bx + bw + 16, cy + 58, Ui.PINK);
            ctx.getMatrices().push();
            ctx.getMatrices().translate(cx, cy - 60, 0);
            ctx.getMatrices().scale(2, 2, 1);
            Ui.centered(ctx, textRenderer, Text.literal(name.toUpperCase()), 0, 0, 0xFFFFFFFF, true);
            ctx.getMatrices().pop();
            int ty = cy - 38;
            for (OrderedText l : textRenderer.wrapLines(Text.literal(desc), bw)) {
                ctx.drawText(textRenderer, l, cx - textRenderer.getWidth(l) / 2, ty, 0xFFCCCCCC, false);
                ty += 10;
            }
            // Bar
            ctx.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF000000);
            ctx.fill(bx, by, bx + bw, by + bh, 0xFF2A2A33);
            int zx1 = bx + (int) ((zoneAt - zone / 2) * bw), zx2 = bx + (int) ((zoneAt + zone / 2) * bw);
            ctx.fill(MathHelper.clamp(zx1, bx, bx + bw), by, MathHelper.clamp(zx2, bx, bx + bw), by + bh, 0xFF000000 | Ui.GOLD);
            int mx = bx + (int) (marker() * bw);
            if (resultTicks < 0) {
                ctx.fill(mx - 1, by - 5, mx + 2, by + bh + 5, 0xFFFFFFFF);
            }
            if (flash > 0) ctx.fill(bx, by, bx + bw, by + bh, ((flash * 18) << 24) | flashColor);
            // Hit pips
            int pip = 8, gap = 4, total = hitsNeeded * (pip + gap) - gap;
            for (int i = 0; i < hitsNeeded; i++) {
                int px = cx - total / 2 + i * (pip + gap);
                ctx.fill(px, by + bh + 10, px + pip, by + bh + 10 + pip, i < hits ? 0xFF000000 | Ui.GREEN : 0xFF444450);
            }
            String hint = resultTicks >= 0 ? (success ? "CLEAR!" : "MISS") : "SPACE or click";
            Ui.centered(ctx, textRenderer, Text.literal(hint), cx, by + bh + 26,
                    resultTicks >= 0 ? (success ? 0xFF000000 | Ui.GREEN : 0xFF000000 | Ui.RED) : 0xFF999999, true);
        }
    }
}
