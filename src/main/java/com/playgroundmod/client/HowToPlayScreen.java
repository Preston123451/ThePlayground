package com.playgroundmod.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

/** A short briefing, styled like the in-game choice screens. */
public class HowToPlayScreen extends Screen {
    private final Screen parent;
    private static final String[][] SECTIONS = {
            {"THE INVITATION", "Join any world and you'll find a calling card in your pocket. Use it. Your inventory is kept safe until you come home."},
            {"THE GAMES", "Twelve children's games across three seasons, in order. The other contestants play to win, and they don't play fair."},
            {"ELIMINATED?", "Retry the game you lost (progress saves at the start of every game) or leave the island and come back later with the card."},
            {"THE VOTE", "O keeps the games going. X stops them. REBEL hands you a rifle."},
            {"CONTROLS", "Enter skips a cutscene · R reloads · V pulls (tug of war) · L licks the candy · W/A/S/D drives the car"},
            {"COMMANDS", "/playground start · leave · reset · where · join <player>"}
    };

    public HowToPlayScreen(Screen parent) {
        super(Text.literal("How to play"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addDrawableChild(new FlatButton(width / 2 - 60, height - 34, 120, 20, Text.literal("BACK"), Ui.PINK, this::close));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int colW = Math.min(420, width - 40);
        int x = (width - colW) / 2;
        int y = 24;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(width / 2f, y, 0);
        ctx.getMatrices().scale(2, 2, 1);
        Ui.centered(ctx, textRenderer, Text.literal("HOW TO PLAY"), 0, 0, 0xFFFFFFFF, true);
        ctx.getMatrices().pop();
        y += 26;
        for (String[] s : SECTIONS) {
            ctx.fill(x, y, x + 2, y + 9, 0xFF000000 | Ui.PINK);
            ctx.drawText(textRenderer, s[0], x + 8, y, 0xFF000000 | Ui.GOLD, false);
            y += 12;
            for (OrderedText line : textRenderer.wrapLines(Text.literal(s[1]), colW - 8)) {
                ctx.drawText(textRenderer, line, x + 8, y, 0xFFE8E8E8, false);
                y += 10;
            }
            y += 6;
        }
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0xFF1E1228, 0xFF5C3460);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
