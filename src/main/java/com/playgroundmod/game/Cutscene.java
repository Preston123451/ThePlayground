package com.playgroundmod.game;

import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * A camera animation with dialog. Built on the server, played by the client (letterboxed, HUD hidden,
 * player input frozen). Server-side {@link #at events} fire on the server timeline in sync, which is how
 * cutscenes animate the world (a guard raises his rifle, the doll turns, a door opens).
 *
 * <pre>
 * Cutscene c = new Cutscene()
 *     .shot(from, to, lookFrom, lookTo, 80).title("GAME 1", "Red Light, Green Light")
 *     .shot(a, b, look, look, 100).say("The Conductor", Cast.CONDUCTOR, "Welcome, players.")
 *     .at(60, () -> guard.execute(victim, 10));
 * s.playCutscene(c, () -> startPlay());
 * </pre>
 */
public final class Cutscene {
    private final List<NbtCompound> shots = new ArrayList<>();
    final List<Integer> eventTicks = new ArrayList<>();
    final List<Runnable> events = new ArrayList<>();
    private int total;
    private NbtCompound last;

    /** A moving camera shot: position from -> to, looking from lookFrom -> lookTo, over {@code ticks}. */
    public Cutscene shot(Vec3d from, Vec3d to, Vec3d lookFrom, Vec3d lookTo, int ticks) {
        NbtCompound n = new NbtCompound();
        put(n, "p0", from); put(n, "p1", to); put(n, "l0", lookFrom); put(n, "l1", lookTo);
        n.putInt("ticks", ticks);
        n.putInt("start", total);
        shots.add(n);
        last = n;
        total += ticks;
        return this;
    }

    /** A static shot. */
    public Cutscene hold(Vec3d pos, Vec3d look, int ticks) {
        return shot(pos, pos, look, look, ticks);
    }

    /** Camera stays at offset from an entity and looks at it (follows it if it moves). */
    public Cutscene follow(Entity target, Vec3d offset, double lookHeight, int ticks) {
        Vec3d p = target.getPos();
        shot(p.add(offset), p.add(offset), p.add(0, lookHeight, 0), p.add(0, lookHeight, 0), ticks);
        last.putInt("followId", target.getId());
        put(last, "followOff", offset);
        last.putDouble("followLook", lookHeight);
        return this;
    }

    /** Make the current shot track an entity with its look target. */
    public Cutscene lookAt(Entity e, double height) {
        last.putInt("lookId", e.getId());
        last.putDouble("lookH", height);
        return this;
    }

    /** Dialog line during the current shot (typewriter). */
    public Cutscene say(String speaker, int color, String text) {
        NbtList l = last.getList("lines", 10);
        NbtCompound line = new NbtCompound();
        line.putString("who", speaker);
        line.putInt("color", color);
        line.putString("text", text);
        l.add(line);
        last.put("lines", l);
        return this;
    }

    /** Big centered title card during the current shot. */
    public Cutscene title(String big, String small) {
        last.putString("title", big);
        last.putString("sub", small);
        return this;
    }

    /** Fade from black at the start of this shot / to black at its end (ticks). */
    public Cutscene fadeIn(int ticks) { last.putInt("fadeIn", ticks); return this; }
    public Cutscene fadeOut(int ticks) { last.putInt("fadeOut", ticks); return this; }
    /** Black screen the whole shot (use with say() for voice-over in the dark). */
    public Cutscene black() { last.putBoolean("black", true); return this; }
    /** Camera shake strength for this shot. */
    public Cutscene shake(float amount) { last.putFloat("shake", amount); return this; }
    /** Red flash / tint for the shot (eliminations). */
    public Cutscene red() { last.putBoolean("red", true); return this; }
    /** Linear (no easing) camera motion. */
    public Cutscene linear() { last.putBoolean("linear", true); return this; }

    /** Run on the server {@code tick} ticks into the cutscene. */
    public Cutscene at(int tick, Runnable r) {
        eventTicks.add(tick);
        events.add(r);
        return this;
    }

    /** Run on the server at the start of the most recently added shot (+ delay). */
    public Cutscene during(int delay, Runnable r) {
        return at(last.getInt("start") + delay, r);
    }

    public int length() { return total; }

    public NbtCompound toNbt() {
        NbtCompound n = new NbtCompound();
        NbtList l = new NbtList();
        l.addAll(shots);
        n.put("shots", l);
        n.putInt("total", total);
        return n;
    }

    private static void put(NbtCompound n, String key, Vec3d v) {
        n.putDouble(key + "x", v.x); n.putDouble(key + "y", v.y); n.putDouble(key + "z", v.z);
    }
}
