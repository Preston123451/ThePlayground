package com.playgroundmod.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;

import java.util.List;

/** Drawing helpers shared by the HUD, cutscenes and screens. Palette: ink black, bone white, signal pink, teal. */
public final class Ui {
    public static final int PINK = 0xFF4F8B;
    public static final int TEAL = 0x2FB3A8;
    public static final int GOLD = 0xE9C46A;
    public static final int RED = 0xE5383B;
    public static final int GREEN = 0x3DDC84;
    public static final int PANEL = 0xC0101014;

    public static void centered(DrawContext ctx, TextRenderer font, Text text, int x, int y, int argb, boolean shadow) {
        int w = font.getWidth(text);
        ctx.drawText(font, text, x - w / 2, y, argb, shadow);
    }

    /** Panel with a 2px coloured accent on the left. */
    public static void panel(DrawContext ctx, int x1, int y1, int x2, int y2, int accent) {
        ctx.fill(x1, y1, x2, y2, PANEL);
        ctx.fill(x1, y1, x1 + 2, y2, 0xFF000000 | accent);
    }

    /** Speaker name + typewritten text in a box whose top edge is at y (or inside a letterbox bar). */
    public static void dialog(DrawContext ctx, TextRenderer font, String who, int color, String text, float age, int screenW, int y, int barH) {
        if (text.isEmpty()) return;
        int chars = Math.min(text.length(), (int) (age * 1.6f));
        String shown = text.substring(0, chars);
        int boxW = Math.min(screenW - 40, 420);
        List<OrderedText> wrapped = font.wrapLines(StringVisitable.plain(shown), boxW - 20);
        int lineH = 11;
        int boxH = 10 + (who.isEmpty() ? 0 : 12) + Math.max(1, font.wrapLines(StringVisitable.plain(text), boxW - 20).size()) * lineH;
        int x = (screenW - boxW) / 2;
        int top = barH > 0 ? y + Math.max(0, (barH - boxH) / 2) - 2 : y;
        if (barH <= 0) ctx.fill(x, top, x + boxW, top + boxH, 0xB0000000);
        int ty = top + 5;
        if (!who.isEmpty()) {
            ctx.drawText(font, Text.literal(who.toUpperCase()), x + 10, ty, 0xFF000000 | color, false);
            ctx.fill(x + 10, ty + 9, x + 10 + font.getWidth(who.toUpperCase()), ty + 10, 0x80000000 | color);
            ty += 12;
        }
        for (OrderedText line : wrapped) {
            ctx.drawText(font, line, x + 10, ty, 0xFFF2F2F2, false);
            ty += lineH;
        }
    }

    public static String money(long v) {
        return String.format("%,d", v);
    }

    public static String clock(int seconds) {
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }
}
