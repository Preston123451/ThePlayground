package com.playgroundmod.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.nbt.NbtCompound;

/** Screen shake, red snap flash and gun recoil. */
public final class Effects {
    private static float shake;
    private static float flash;
    private static float recoilLeft;

    public static void snap(NbtCompound n) {
        float s = n.contains("strength") ? n.getFloat("strength") : 1f;
        shake = Math.max(shake, 6 * s);
        flash = 1f;
    }

    public static void recoil(NbtCompound n) {
        float r = n.getFloat("recoil");
        recoilLeft += r;
        var p = MinecraftClient.getInstance().player;
        if (p != null) p.setYaw(p.getYaw() + (float) (Math.random() - 0.5) * r * 0.4f);
    }

    public static float shake() { return shake; }

    public static void tick() {
        shake *= 0.82f;
        if (shake < 0.05f) shake = 0;
        flash = Math.max(0, flash - 0.08f);
        var p = MinecraftClient.getInstance().player;
        if (p != null && recoilLeft > 0.01f) {
            float step = recoilLeft * 0.5f;
            p.setPitch(p.getPitch() - step);
            recoilLeft -= step;
        }
    }

    public static void render(DrawContext ctx) {
        if (flash > 0) {
            int a = (int) (flash * 120) << 24;
            ctx.fill(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), a | 0xB01818);
        }
    }

    /** Camera-space shake applied in CameraMixin outside cutscenes too. */
    public static double jitter() {
        return shake > 0 ? (Math.random() - 0.5) * 0.04 * shake : 0;
    }
}
