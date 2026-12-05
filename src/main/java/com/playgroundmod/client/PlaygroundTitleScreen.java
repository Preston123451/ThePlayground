package com.playgroundmod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.playgroundmod.ModSounds;
import com.playgroundmod.Playground;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/**
 * The Playground's main menu. Layered art (see tools/gen_menu.py) with mouse parallax, drifting gold coins,
 * and Miss Pip in the background: every so often her head snaps round, her eyes light up, and it's a red light.
 * Move the mouse during a red light and you'll hear about it.
 */
public class PlaygroundTitleScreen extends Screen {
    /** Set when the player asks for the vanilla menu; lasts until the game restarts. */
    public static boolean useVanilla;

    private static final Identifier SKY = tex("sky"), STAIRS = tex("stairs"), DOLL_BACK = tex("doll_back"),
            DOLL_FRONT = tex("doll_front"), DOLL_EYES = tex("doll_eyes"), GUARD = tex("guard"), TITLE = tex("title");
    private static final String[] SPLASHES = {
            "Do you want to play a game?", "Red light!", "456 is not your number.", "Clause three: majority rules.",
            "Every player eliminated adds to the jar.", "Don't pick the umbrella.", "Odd or even?",
            "Count the panes.", "Lean back. Three steps forward.", "Get in a room. Exactly.", "Red, or black?",
            "The card has a heart on it.", "Nobody leaves the alley.", "Freeze."
    };

    private final Random rng = Random.create();
    private final List<float[]> coins = new ArrayList<>();
    private int age;
    private float turn, prevTurn;   // 0 = back to us, 1 = facing us
    private boolean watching;
    private int lightTimer = 160;
    private double lastMx = -1, lastMy = -1;
    private int caughtFlash;
    private boolean warned;
    private String splash;
    private float mx, my;           // smoothed parallax input, -1..1

    public PlaygroundTitleScreen() {
        super(Text.literal("The Playground"));
        splash = SPLASHES[rng.nextInt(SPLASHES.length)];
    }

    private static Identifier tex(String n) {
        return Playground.id("textures/gui/menu/" + n + ".png");
    }

    @Override
    protected void init() {
        int x = (int) (width * 0.055);
        int top = Math.max(height / 2 - 30, (int) (titleBottom() + 14));
        int bw = Math.min(170, Math.max(130, width / 4));
        int bh = 20, gap = 5;
        int y = top;
        addDrawableChild(new FlatButton(x, y, bw, bh, Text.literal("PLAY"), Ui.PINK, () -> client.setScreen(new SelectWorldScreen(this))));
        y += bh + gap;
        addDrawableChild(new FlatButton(x, y, bw, bh, Text.literal("MULTIPLAYER"), Ui.TEAL, () -> client.setScreen(new MultiplayerScreen(this))));
        y += bh + gap;
        addDrawableChild(new FlatButton(x, y, bw, bh, Text.literal("HOW TO PLAY"), Ui.GOLD, () -> client.setScreen(new HowToPlayScreen(this))));
        y += bh + gap;
        addDrawableChild(new FlatButton(x, y, bw / 2 - 2, bh, Text.literal("OPTIONS"), 0x9A8CFF, () -> client.setScreen(new OptionsScreen(this, client.options))));
        addDrawableChild(new FlatButton(x + bw / 2 + 2, y, bw / 2 - 2, bh, Text.literal("QUIT"), Ui.RED, () -> client.scheduleStop()));
        String v = "Vanilla menu";
        int vw = textRenderer.getWidth(v) + 12;
        addDrawableChild(new FlatButton(width - vw - 6, height - 18, vw, 14, Text.literal(v), 0x666666, () -> {
            useVanilla = true;
            client.setScreen(new TitleScreen());
        }));
    }

    /** Scale from the 1024x576 art to the screen ("cover" fit). */
    private float scale() {
        return Math.max(width / 1024f, height / 576f);
    }

    private float titleBottom() {
        float tw = Math.min(width * 0.5f, 420);
        return height * 0.08f + tw * 0.25f;
    }

    @Override
    public void tick() {
        age++;
        prevTurn = turn;
        if (--lightTimer <= 0) {
            watching = !watching;
            lightTimer = watching ? 50 + rng.nextInt(40) : 140 + rng.nextInt(160);
            if (watching) {
                client.getSoundManager().play(PositionedSoundInstance.master(ModSounds.PIP_SCAN, 1f, 0.35f));
                warned = false;
            }
        }
        float target = watching ? 1 : 0;
        turn += (target - turn) * 0.35f;
        if (Math.abs(turn - target) < 0.01f) turn = target;
        if (caughtFlash > 0) caughtFlash--;
        if (coins.size() < 26 && rng.nextInt(4) == 0)
            coins.add(new float[]{rng.nextFloat() * 1024, -10, 0.6f + rng.nextFloat() * 1.2f, rng.nextFloat() * 6.28f, rng.nextFloat()});
        coins.removeIf(c -> {
            c[1] += c[2];
            c[3] += 0.12f;
            return c[1] > 590;
        });
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Red light: moving the mouse while she watches gets you "shot" (a flash and a bang, nothing more).
        if (lastMx >= 0 && turn > 0.95f && caughtFlash == 0 && !warned
                && (Math.abs(mouseX - lastMx) + Math.abs(mouseY - lastMy)) > 6) {
            caughtFlash = 14;
            warned = true;
            client.getSoundManager().play(PositionedSoundInstance.master(ModSounds.RIFLE_SHOT, 1f, 0.35f));
        }
        lastMx = mouseX;
        lastMy = mouseY;
        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float tx = MathHelper.clamp((mouseX / (float) Math.max(1, width)) * 2 - 1, -1, 1);
        float ty = MathHelper.clamp((mouseY / (float) Math.max(1, height)) * 2 - 1, -1, 1);
        mx += (tx - mx) * 0.06f;
        my += (ty - my) * 0.06f;
        float sc = scale();
        int aw = (int) (1024 * sc), ah = (int) (576 * sc);
        int ox = (width - aw) / 2, oy = (height - ah) / 2;
        float t = age + delta;
        float tn = MathHelper.lerp(delta, prevTurn, turn);

        RenderSystem.enableBlend();
        layer(ctx, SKY, ox, oy, aw, ah, 0, 0, 1.03f, 1f);
        // Miss Pip: the head turn is a quick cross-fade with a little shudder.
        float shake = (tn > 0.05f && tn < 0.95f) ? (float) Math.sin(t * 3) * 1.5f : 0;
        layer(ctx, DOLL_BACK, ox, oy, aw, ah, -5 + shake, -3, 1.04f, 1 - tn);
        layer(ctx, DOLL_FRONT, ox, oy, aw, ah, -5 + shake, -3, 1.04f, tn);
        if (tn > 0.6f) {
            float pulse = 0.75f + 0.25f * (float) Math.sin(t * 0.4f);
            layer(ctx, DOLL_EYES, ox, oy, aw, ah, -5 + shake, -3, 1.04f, (tn - 0.6f) / 0.4f * pulse);
        }
        // Coins drifting down between the doll and the foreground.
        for (float[] c : coins) {
            float cx = ox + (c[0] - mx * 9) * sc, cy = oy + c[1] * sc;
            float wob = Math.abs((float) Math.cos(c[3]));
            int w = Math.max(1, (int) (4 * sc * wob)), h = Math.max(2, (int) (4 * sc));
            int a = (int) (170 + 85 * c[4]);
            ctx.fill((int) cx, (int) cy, (int) cx + w, (int) cy + h, (a << 24) | 0xE9C46A);
            ctx.fill((int) cx, (int) cy, (int) cx + Math.max(1, w / 2), (int) cy + 1, (a << 24) | 0xFFF2B0);
        }
        layer(ctx, STAIRS, ox, oy, aw, ah, -14, -6, 1.05f, 1f);
        layer(ctx, GUARD, ox, oy, aw, ah, -22, -8, 1.06f, 1f);
        RenderSystem.setShaderColor(1, 1, 1, 1);

        // Readability scrim behind the buttons.
        int scrimW = (int) (width * 0.6f);
        for (int i = 0; i < 40; i++) {
            int x0 = scrimW * i / 40, x1 = scrimW * (i + 1) / 40;
            float f = 1 - i / 40f;
            int a = (int) (150 * f * f);
            ctx.fill(x0, 0, x1, height, (a << 24) | 0x100818);
        }
        // Red light tint.
        if (tn > 0.01f) {
            int a = (int) (tn * 60);
            ctx.fill(0, 0, width, height, (a << 24) | 0x6A0010);
            int bar = (int) (tn * 3);
            ctx.fill(0, 0, width, bar, 0xFFE5383B);
            ctx.fill(0, height - bar, width, height, 0xFFE5383B);
        }
        if (caughtFlash > 0) ctx.fill(0, 0, width, height, ((caughtFlash * 12) << 24) | 0xC01010);

        // Title logo
        float tw = Math.min(width * 0.5f, 420);
        int lx = (int) (width * 0.055) - 2, ly = (int) (height * 0.08f);
        RenderSystem.enableBlend();
        ctx.drawTexture(TITLE, lx, ly, (int) tw, (int) (tw / 4), 0, 0, 1024, 256, 1024, 256);
        // Splash under the logo, pulsing gently.
        float pulse = 1f + 0.04f * (float) Math.sin(t * 0.25f);
        ctx.getMatrices().push();
        ctx.getMatrices().translate(lx + 4, titleBottom() - 2, 0);
        ctx.getMatrices().scale(pulse, pulse, 1);
        ctx.drawText(textRenderer, Text.literal(splash), 0, 0, 0xFFFFE08A, true);
        ctx.getMatrices().pop();

        // Light indicator top-right
        String label = tn > 0.5f ? "RED LIGHT" : "GREEN LIGHT";
        int col = tn > 0.5f ? Ui.RED : Ui.GREEN;
        int lw = textRenderer.getWidth(label) + 16;
        ctx.fill(width - lw - 8, 8, width - 8, 22, 0xB0000000);
        ctx.fill(width - lw - 8, 21, width - 8, 22, 0xFF000000 | col);
        ctx.drawText(textRenderer, label, width - lw, 11, 0xFF000000 | col, false);

        String ver = "The Playground " + FabricLoader.getInstance().getModContainer(Playground.MOD_ID)
                .map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("") + " · Minecraft 1.21.1";
        ctx.drawText(textRenderer, ver, 6, height - 12, 0x90FFFFFF, false);
    }

    private void layer(DrawContext ctx, Identifier id, int ox, int oy, int aw, int ah, float px, float py, float zoom, float alpha) {
        if (alpha <= 0.003f) return;
        int w = (int) (aw * zoom), h = (int) (ah * zoom);
        int x = ox - (w - aw) / 2 + (int) (mx * px), y = oy - (h - ah) / 2 + (int) (my * py);
        RenderSystem.setShaderColor(1, 1, 1, MathHelper.clamp(alpha, 0, 1));
        ctx.drawTexture(id, x, y, w, h, 0, 0, 1024, 576, 1024, 576);
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean shouldPause() { return false; }
}
