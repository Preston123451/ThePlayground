package com.playgroundmod.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Choice prompts, the vote, and the retry screen. */
public final class Screens {
    private static int retryIn = -1;

    public static void openRetryLater(int ticks) { retryIn = ticks; }

    public static void tick() {
        if (retryIn > 0 && --retryIn == 0) {
            retryIn = -1;
            MinecraftClient.getInstance().setScreen(new RetryScreen());
        }
    }

    public static void choice(NbtCompound n) {
        List<String> opts = new ArrayList<>();
        NbtList l = n.getList("options", NbtElement.STRING_TYPE);
        for (int i = 0; i < l.size(); i++) opts.add(l.getString(i));
        MinecraftClient.getInstance().setScreen(new ChoiceScreen(n.getString("title"), n.getString("prompt"), opts, n.getInt("seconds")));
    }

    public static void closeIf(Class<?> type) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (type.isInstance(mc.currentScreen)) mc.setScreen(null);
    }

    /** Base: dim, no blur, no pause. */
    abstract static class GameScreen extends Screen {
        GameScreen(Text title) { super(title); }
        @Override public boolean shouldPause() { return false; }
        @Override public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
            ctx.fill(0, 0, width, height, 0xA0000000);
        }
    }

    public static class ChoiceScreen extends GameScreen {
        private final String header, prompt;
        private final List<String> options;
        private final int seconds;
        private int age;
        private boolean answered;

        ChoiceScreen(String header, String prompt, List<String> options, int seconds) {
            super(Text.literal(header));
            this.header = header;
            this.prompt = prompt;
            this.options = options;
            this.seconds = seconds;
        }

        @Override
        protected void init() {
            int bw = Math.min(160, (width - 40) / Math.max(1, options.size()) - 8);
            int total = options.size() * (bw + 8) - 8;
            int x = (width - total) / 2;
            int y = height / 2 + 24;
            int[] accents = {Ui.PINK, Ui.TEAL, Ui.GOLD, 0x9A8CFF, 0x88CC55, 0xCC8855};
            for (int i = 0; i < options.size(); i++) {
                final int idx = i;
                addDrawableChild(new FlatButton(x + i * (bw + 8), y, bw, 28, Text.literal(options.get(i)), accents[i % accents.length], () -> answer(idx)));
            }
        }

        private void answer(int idx) {
            if (answered) return;
            answered = true;
            NbtCompound d = new NbtCompound();
            d.putInt("index", idx);
            ClientUi.send("choice", d);
            close();
        }

        @Override
        public void tick() {
            age++;
            if (seconds > 0 && age >= seconds * 20) answer(-1);
        }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            super.render(ctx, mouseX, mouseY, delta);
            Ui.centered(ctx, textRenderer, Text.literal(header), width / 2, height / 2 - 60, 0xFF000000 | Ui.PINK, false);
            ctx.fill(width / 2 - 40, height / 2 - 49, width / 2 + 40, height / 2 - 48, 0xFF000000 | Ui.PINK);
            int y = height / 2 - 36;
            for (String para : prompt.split("\n")) {
                for (OrderedText line : textRenderer.wrapLines(Text.literal(para), Math.min(360, width - 40))) {
                    int lw = textRenderer.getWidth(line);
                    ctx.drawText(textRenderer, line, width / 2 - lw / 2, y, 0xFFFFFFFF, true);
                    y += 12;
                }
            }
            if (seconds > 0) {
                int left = Math.max(0, seconds - age / 20);
                Ui.centered(ctx, textRenderer, Text.literal(String.valueOf(left)), width / 2, height / 2 + 64, left <= 3 ? 0xFFFF5555 : 0xFFFFFFFF, true);
            }
        }

        @Override
        public void close() {
            if (!answered) {
                answered = true;
                NbtCompound d = new NbtCompound();
                d.putInt("index", -1);
                ClientUi.send("choice", d);
            }
            super.close();
        }
    }

    public static class VoteScreen extends GameScreen {
        private final int round;
        private final String hint;
        private boolean voted;
        private int o, x;
        private int age;

        public VoteScreen(NbtCompound n) {
            super(Text.literal("Vote"));
            this.round = n.getInt("round");
            this.hint = n.getString("hint");
        }

        public void tally(NbtCompound n) {
            o = n.getInt("o");
            x = n.getInt("x");
        }

        @Override
        protected void init() {
            if (voted) return;
            int cx = width / 2, cy = height / 2;
            FlatButton bo = new FlatButton(cx - 150, cy - 20, 90, 70, Text.literal("O"), 0x3A7BFF, () -> vote(0));
            bo.scale = 4f;
            FlatButton bx = new FlatButton(cx + 60, cy - 20, 90, 70, Text.literal("X"), Ui.RED, () -> vote(1));
            bx.scale = 4f;
            addDrawableChild(bo);
            addDrawableChild(bx);
            addDrawableChild(new FlatButton(cx - 50, cy + 70, 100, 22, Text.literal("REBEL"), 0x8B0000, () -> vote(2)));
        }

        private void vote(int c) {
            if (voted) return;
            voted = true;
            NbtCompound d = new NbtCompound();
            d.putInt("choice", c);
            ClientUi.send("vote", d);
            clearChildren();
            if (c == 2) close();
        }

        @Override public void tick() { age++; }
        @Override public boolean shouldCloseOnEsc() { return voted; }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            super.render(ctx, mouseX, mouseY, delta);
            int cx = width / 2, cy = height / 2;
            ctx.getMatrices().push();
            ctx.getMatrices().translate(cx, cy - 80, 0);
            ctx.getMatrices().scale(2, 2, 1);
            Ui.centered(ctx, textRenderer, Text.literal(voted ? "COUNTING" : "CAST YOUR VOTE"), 0, 0, 0xFFFFFFFF, true);
            ctx.getMatrices().pop();
            Ui.centered(ctx, textRenderer, Text.literal("O: keep playing     X: stop the games"), cx, cy - 56, 0xFFBBBBBB, false);
            if (!hint.isEmpty()) Ui.centered(ctx, textRenderer, Text.literal(hint), cx, cy - 44, 0xFF000000 | Ui.GOLD, false);
            if (voted) {
                ctx.getMatrices().push();
                ctx.getMatrices().translate(cx, cy, 0);
                ctx.getMatrices().scale(4, 4, 1);
                Ui.centered(ctx, textRenderer, Text.literal(o + "  :  " + x), 0, -4, 0xFFFFFFFF, true);
                ctx.getMatrices().pop();
                Ui.centered(ctx, textRenderer, Text.literal("O                X"), cx, cy + 22, 0xFFAAAAAA, false);
            } else {
                Ui.centered(ctx, textRenderer, Text.literal("Or stop pretending this is a choice."), cx, cy + 96, 0xFF884444, false);
            }
        }
    }

    public static class RetryScreen extends GameScreen {
        RetryScreen() { super(Text.literal("Eliminated")); }

        @Override
        protected void init() {
            int cx = width / 2, cy = height / 2;
            addDrawableChild(new FlatButton(cx - 130, cy + 10, 120, 26, Text.literal("Play this game again"), Ui.TEAL, () -> { ClientUi.send("retry"); close(); }));
            addDrawableChild(new FlatButton(cx + 10, cy + 10, 120, 26, Text.literal("Leave the island"), Ui.RED, () -> { ClientUi.send("leave"); close(); }));
        }

        @Override public boolean shouldCloseOnEsc() { return false; }

        @Override
        public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
            ctx.fill(0, 0, width, height, 0xC0300000);
            super.render(ctx, mouseX, mouseY, delta);
            ctx.getMatrices().push();
            ctx.getMatrices().translate(width / 2f, height / 2f - 50, 0);
            ctx.getMatrices().scale(3, 3, 1);
            Ui.centered(ctx, textRenderer, Text.literal("ELIMINATED"), 0, 0, 0xFFFF3B3B, true);
            ctx.getMatrices().pop();
            Ui.centered(ctx, textRenderer, Text.literal("Your progress is saved at the start of this game."), width / 2, height / 2 - 14, 0xFFDDDDDD, false);
        }

        @Override
        public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {}
    }
}
