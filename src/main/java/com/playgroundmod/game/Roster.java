package com.playgroundmod.game;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Every contestant still alive (besides the players). Entities come and go per game; the roster is the truth. */
public final class Roster {
    public static final class Member {
        public int number;
        public int variant;
        /** Empty for unnamed extras. Named characters show up in dialog. */
        public String name = "";
        /** 0..1 overall competence: precision, judgement, reaction. */
        public float skill;
        /** 0..1 foot speed. */
        public float speed;
        /** 0..1 muscle: tug of war, fights, shoving. */
        public float strength;
        /** 0..1 how willing they are to hurt others (shoving, betrayal, night brawls). */
        public float aggression;
        /** 0..1 nerve: steadiness under pressure (red light reaction, glass bridge hesitation). */
        public float nerve;

        public boolean named() { return !name.isEmpty(); }
        public String tag() { return String.format("%03d", number) + (named() ? " " + name : ""); }
        public String display() { return named() ? name + " (" + String.format("%03d", number) + ")" : "Player " + String.format("%03d", number); }

        public NbtCompound save() {
            NbtCompound n = new NbtCompound();
            n.putInt("n", number); n.putInt("v", variant); n.putString("name", name);
            n.putFloat("sk", skill); n.putFloat("sp", speed); n.putFloat("st", strength); n.putFloat("ag", aggression); n.putFloat("ne", nerve);
            return n;
        }

        public static Member load(NbtCompound n) {
            Member m = new Member();
            m.number = n.getInt("n"); m.variant = n.getInt("v"); m.name = n.getString("name");
            m.skill = n.getFloat("sk"); m.speed = n.getFloat("sp"); m.strength = n.getFloat("st"); m.aggression = n.getFloat("ag"); m.nerve = n.getFloat("ne");
            return m;
        }
    }

    /** Number of contestant skin variants in textures/entity/contestant_N.png. */
    public static final int VARIANTS = 16;

    public final List<Member> members = new ArrayList<>();

    public int size() { return members.size(); }

    public Member byName(String name) {
        for (Member m : members) if (m.name.equals(name)) return m;
        return null;
    }

    public Member byNumber(int number) {
        for (Member m : members) if (m.number == number) return m;
        return null;
    }

    public boolean remove(Member m) { return members.remove(m); }

    /**
     * A fresh field of contestants for a season. Includes the season's named characters (who are tougher than
     * average and matter to the story) plus {@code count} extras with a spread of abilities skewed high,
     * because the NPCs are meant to be hard to beat.
     */
    public static Roster generate(int season, int count, int playerNumber, Random rng) {
        Roster r = new Roster();
        Set<Integer> used = new HashSet<>();
        used.add(playerNumber);
        for (Cast.Character c : Cast.forSeason(season)) {
            Member m = new Member();
            m.number = c.number(); m.variant = c.variant(); m.name = c.name();
            m.skill = c.skill(); m.speed = c.speed(); m.strength = c.strength(); m.aggression = c.aggression(); m.nerve = c.nerve();
            r.members.add(m);
            used.add(m.number);
        }
        while (r.members.size() < count) {
            int num = 1 + rng.nextInt(456 + 120);
            if (num > 500 || !used.add(num)) continue;
            Member m = new Member();
            m.number = num;
            m.variant = rng.nextInt(VARIANTS);
            m.skill = clamp(0.55f + (float) rng.nextGaussian() * 0.2f);
            m.speed = clamp(0.5f + (float) rng.nextGaussian() * 0.22f);
            m.strength = clamp(0.5f + (float) rng.nextGaussian() * 0.22f);
            m.aggression = clamp(0.35f + (float) rng.nextGaussian() * 0.25f);
            m.nerve = clamp(0.6f + (float) rng.nextGaussian() * 0.2f);
            r.members.add(m);
        }
        return r;
    }

    private static float clamp(float f) { return Math.max(0.05f, Math.min(1f, f)); }

    public NbtList save() {
        NbtList l = new NbtList();
        for (Member m : members) l.add(m.save());
        return l;
    }

    public void load(NbtList l) {
        members.clear();
        for (int i = 0; i < l.size(); i++) members.add(Member.load(l.getCompound(i)));
    }

    public static NbtList list(NbtCompound n, String key) { return n.getList(key, NbtElement.COMPOUND_TYPE); }
}
