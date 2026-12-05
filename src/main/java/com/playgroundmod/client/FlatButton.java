package com.playgroundmod.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;

/** A flat, high-contrast button with a coloured underline that fills on hover. */
public class FlatButton extends PressableWidget {
    private final Runnable action;
    private final int accent;
    public float scale = 1f;

    public FlatButton(int x, int y, int w, int h, Text label, int accent, Runnable action) {
        super(x, y, w, h, label);
        this.action = action;
        this.accent = accent;
    }

    @Override
    public void onPress() {
        action.run();
    }

    @Override
    protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
        boolean hot = isHovered() || isFocused();
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        ctx.fill(x, y, x + w, y + h, hot ? 0xF0202028 : 0xD0101014);
        ctx.fill(x, y + h - 2, x + w, y + h, 0xFF000000 | accent);
        if (hot) ctx.fill(x, y, x + 2, y + h, 0xFF000000 | accent);
        var font = MinecraftClient.getInstance().textRenderer;
        ctx.getMatrices().push();
        ctx.getMatrices().translate(x + w / 2f, y + h / 2f - 4 * scale, 0);
        ctx.getMatrices().scale(scale, scale, 1);
        Ui.centered(ctx, font, getMessage(), 0, 0, hot ? 0xFFFFFFFF : 0xFFDDDDDD, false);
        ctx.getMatrices().pop();
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        appendDefaultNarrations(builder);
    }
}
