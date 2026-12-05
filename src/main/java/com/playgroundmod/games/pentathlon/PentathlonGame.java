package com.playgroundmod.games.pentathlon;

import com.playgroundmod.ModSounds;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Choice;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Props;
import com.playgroundmod.game.Roster;
import com.playgroundmod.game.Session;
import com.playgroundmod.game.Sessions;
import com.playgroundmod.games.story.Transitions;
import com.playgroundmod.net.Net;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Game 8 (Season 2): the Five-Legged Pentathlon. Teams of five tied together at the ankle cross a gym with
 * five playground stations. Each member plays exactly one station; a station repeats until it's beaten.
 * You choose who plays what (and must play one yourself, through a timing mini-game). Beat all five and
 * cross the finish line before the clock runs out, or the whole team is eliminated.
 * <pre>
 * Gym x 0..60, z -8..104. Lanes at x = 12 (west team), 30 (yours), 48 (east team).
 * Stations at z = 18, 34, 50, 66, 82. Finish line z = 96.
 * </pre>
 */
public class PentathlonGame extends Game {
    static final String[] NAMES = {"Ddakji", "Spinning Top", "Jegi", "Flying Stone", "Gonggi"};
    static final String[] DESC = {
            "Slam your tile down when the marker crosses the gold zone. Flip theirs.",
            "Wind the string tight: three clean pulls.",
            "Keep the jegi in the air: six kicks, faster each time.",
            "Throw the stone dead centre: one shot.",
            "Toss, sweep, catch: four in a row."};
    static final int[] HITS = {1, 3, 6, 1, 4};
    static final float[] ZONE = {0.14f, 0.16f, 0.2f, 0.08f, 0.12f};
    static final float[] SPEED = {1.1f, 0.9f, 1.0f, 1.4f, 1.2f};
    static final float[] NPC_BASE = {0.45f, 0.4f, 0.3f, 0.4f, 0.3f};
    static final int[] LANES = {12, 30, 48};
    static final int FINISH = 96, TIME = 240;

    public static void commonInit() {
        Net.onAction("penta_result", (p, d) -> {
            Session s = Sessions.of(p);
            if (s != null && s.step() instanceof PentathlonGame g) g.playerResult(p, d.getBoolean("ok"));
        });
    }

    static int stationZ(int k) { return 18 + k * 16; }

    private enum St { WALK, ASSIGN, PLAYER, NPC, FINISH, CLEAR, FAILED }

    private final List<ContestantEntity> team = new ArrayList<>();
    private final Set<ContestantEntity> used = new HashSet<>();
    private boolean playerUsed;
    private int station;
    private St st = St.WALK;
    private ContestantEntity playing;
    private int npcT, attempts;
    private int yankMsg;
    private boolean started, over;
    private int overT;

    /** Simulated rival lanes. */
    private final List<List<ContestantEntity>> rivals = new ArrayList<>();
    private final int[] rivalStation = new int[3];
    private final int[] rivalNext = new int[3];
    private final boolean[] rivalClear = new boolean[3];
    private final Set<Roster.Member> offscreen = new HashSet<>();

    @Override public String title() { return "Five-Legged Pentathlon"; }
    @Override public String rules() { return "Five tied together. Five playground games. Everyone plays one. One clock."; }

    // ------------------------------------------------------------------ build

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(-1, -1, -9, 61, 18, 105);
        BlockState floor = Blocks.STRIPPED_BIRCH_WOOD.getDefaultState();
        a.room(0, 0, -8, 60, 17, 104, floor, ModBlocks.PASTEL_BLUE.getDefaultState(), ModBlocks.FACILITY_CONCRETE.getDefaultState());
        for (int z = -8; z <= 104; z++) {
            for (int y = 1; y <= 3; y++) {
                a.set(0, y, z, ModBlocks.PASTEL_YELLOW.getDefaultState());
                a.set(60, y, z, ModBlocks.PASTEL_YELLOW.getDefaultState());
            }
            if (z % 8 == 0) { a.set(0, 10, z, ModBlocks.PLAYGROUND_MURAL.getDefaultState()); a.set(60, 10, z, ModBlocks.PLAYGROUND_MURAL.getDefaultState()); }
        }
        for (int x = 0; x <= 60; x++) for (int y = 1; y <= 16; y++) {
            a.set(x, y, -8, ModBlocks.PLAYGROUND_MURAL.getDefaultState());
            a.set(x, y, 104, ModBlocks.PASTEL_PINK.getDefaultState());
        }
        for (int x = 5; x < 60; x += 8) for (int z = -4; z < 104; z += 8) a.set(x, 17, z, ModBlocks.CEILING_LIGHT.getDefaultState());
        // Lane lines and the finish line.
        for (int lx : new int[]{21, 39}) a.fill(lx, 0, -6, lx, 0, 102, ModBlocks.COURT_LINE.getDefaultState());
        a.fill(1, 0, FINISH, 59, 0, FINISH, Blocks.RED_CONCRETE.getDefaultState());
        a.fill(1, 0, 4, 59, 0, 4, ModBlocks.COURT_LINE.getDefaultState());
        // Station mats.
        BlockState[] mats = {Blocks.BLUE_WOOL.getDefaultState(), Blocks.ORANGE_WOOL.getDefaultState(), Blocks.PINK_WOOL.getDefaultState(),
                Blocks.LIGHT_GRAY_WOOL.getDefaultState(), Blocks.YELLOW_WOOL.getDefaultState()};
        for (int lane : LANES)
            for (int k = 0; k < 5; k++) {
                a.fill(lane - 2, 0, stationZ(k) - 2, lane + 2, 0, stationZ(k) + 2, mats[k]);
                a.set(lane, 0, stationZ(k), Blocks.WHITE_CONCRETE.getDefaultState());
            }
        // Flying stone targets: a little stone ring.
        for (int lane : LANES) a.set(lane, 1, stationZ(3) + 2, Blocks.COBBLESTONE_SLAB.getDefaultState());
    }

    private void matDone(int lane, int k) {
        Arena a = new Arena(s.world, origin);
        a.fill(lane - 2, 0, stationZ(k) - 2, lane + 2, 0, stationZ(k) + 2, Blocks.LIME_WOOL.getDefaultState());
        s.world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, origin.getX() + lane + 0.5, origin.getY() + 1.3, origin.getZ() + stationZ(k) + 0.5, 20, 1.5, 0.3, 1.5, 0);
    }

    // ------------------------------------------------------------------ begin

    @Override
    public void begin() {
        build();
        s.forceLoad(at(0, 0, -8), at(60, 0, 104));
        s.clearHud();
        hudHeader(8);
        s.markHud();

        // Choose your team: the named Season 2 characters if they're alive, then whoever's left.
        List<Roster.Member> pool = new ArrayList<>(s.roster.members);
        List<Roster.Member> mine = new ArrayList<>();
        for (String n : new String[]{"Sergeant Okafor", "Mae", "Lucky"}) {
            Roster.Member m = s.roster.byName(n);
            if (m != null && mine.size() < 4) { mine.add(m); pool.remove(m); }
        }
        java.util.Collections.shuffle(pool, new java.util.Random(s.rng.nextLong()));
        while (mine.size() < 4 && !pool.isEmpty()) mine.add(pool.remove(0));
        Vec3d home = at(30.5, 1, 1.5);
        double[] offs = {-2.4, -1.2, 1.2, 2.4};
        for (int i = 0; i < mine.size(); i++) {
            ContestantEntity c = s.spawn(mine.get(i), home.add(offs[i], 0, 0), 0);
            team.add(c);
        }
        int[] rivalLanes = {0, 2};
        for (int r = 0; r < 2; r++) {
            List<ContestantEntity> l = new ArrayList<>();
            for (int i = 0; i < 5 && !pool.isEmpty(); i++) {
                Roster.Member m = pool.remove(0);
                l.add(s.spawn(m, at(LANES[rivalLanes[r]] + 0.5 + (i - 2) * 1.2, 1, 1.5), 0));
            }
            rivals.add(l);
        }
        offscreen.addAll(pool);
        for (ServerPlayerEntity p : s.players()) {
            s.dress(p);
            s.teleport(p, home, 0, 0);
        }
        for (int i = 0; i < 6; i++) s.spawnGuard(at(i % 2 == 0 ? 2.5 : 58.5, 1, 10 + i * 15), i % 2 == 0 ? -90 : 90, i % 2);
        GuardEntity mgr = s.spawnGuard(at(30.5, 1, FINISH + 5.5), 180, 2);
        for (int lane : LANES)
            for (int k = 0; k < 5; k++)
                Props.text(s, at(lane + 0.5, 4.2, stationZ(k) + 0.5), Text.literal((k + 1) + " · " + NAMES[k].toUpperCase())
                        .formatted(Formatting.WHITE, Formatting.BOLD), lane == 30 ? 1.4f : 1.0f, 0x90202028);

        ContestantEntity sarge = s.npcNamed("Sergeant Okafor");
        ContestantEntity lucky = s.npcNamed("Lucky");
        Vec3d mid = at(30.5, 1, 50);
        Cutscene intro = new Cutscene()
                .shot(at(30.5, 15, -6), at(30.5, 11, 10), mid, mid, 150).fadeIn(30)
                .title("GAME 8", title())
                .shot(at(36, 3, 14), at(36, 3, 22), at(30, 1, 18), at(30, 1, 26), 200)
                .say("Loudspeaker", Cast.PA, "Teams of five. Your ankles will be tied together. Five games stand between you and the finish line.")
                .say("Loudspeaker", Cast.PA, "Each member of the team plays one game. A game may be attempted until it is won.")
                .say("Loudspeaker", Cast.PA, "Any team that does not cross the line in " + (TIME / 60) + " minutes will be eliminated.")
                .shot(mid.add(0, 3, 40), mid.add(0, 4, 44), mgr.getPos(), mgr.getPos(), 60).lookAt(mgr, 1.7);
        if (sarge != null) intro.hold(sarge.getPos().add(2, 1.8, 3), sarge.getPos().add(0, 1.5, 0), 100).lookAt(sarge, 1.6)
                .say("Sergeant Okafor", Cast.FRIEND, "We move together, we stay alive together. You call the plays.");
        if (lucky != null) intro.hold(lucky.getPos().add(-2, 1.8, 3), lucky.getPos().add(0, 1.5, 0), 90).lookAt(lucky, 1.6)
                .say("Lucky", Cast.RIVAL, "Put me on anything. I was the jegi king of my school. Probably.");
        intro.fadeOut(15);
        s.playCutscene(Transitions.march(s, "GAME 8"), () -> {
            for (ServerPlayerEntity p : s.players()) s.teleport(p, home, 0, 0);
            s.playCutscene(intro, this::play);
        });
    }

    private void play() {
        started = true;
        startTimer(TIME);
        for (ServerPlayerEntity p : s.players())
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 20 * (TIME + 60), 1, false, false, true));
        for (int r = 0; r < 2; r++) rivalNext[r] = rivalStationTime(rivals.get(r), 0) + 140;
        objective();
        s.sound(ModSounds.BELL, 1f, 1f);
    }

    private void objective() {
        StringBuilder info = new StringBuilder();
        for (int k = 0; k < 5; k++) info.append(k < station ? "✔ " : k == station ? "▶ " : "· ").append(NAMES[k]).append(k < 4 ? "   " : "");
        s.hud().putString("info", info.toString());
        s.hud().putString("objective", switch (st) {
            case WALK -> "Walk your team to station " + (station + 1) + ": " + NAMES[station] + ".";
            case FINISH -> "Cross the red finish line together!";
            case CLEAR -> "Your team is through. Wait.";
            default -> "Station " + (station + 1) + ": " + NAMES[station];
        });
        s.markHud();
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        if (over) { tickOver(); return; }
        if (!started) return;
        if (timerTick()) { timeUp(); return; }
        ServerPlayerEntity p = s.activePlayers().isEmpty() ? null : s.activePlayers().get(0);
        tickRivals();
        if (p == null) return;
        tickTeam(p);
        tickReopen();
        switch (st) {
            case WALK -> {
                if (Math.abs(p.getZ() - (origin.getZ() + stationZ(station) + 0.5)) < 3.5 && Math.abs(p.getX() - (origin.getX() + 30.5)) < 6) ask(p);
            }
            case NPC -> tickNpcAttempt();
            case FINISH -> {
                if (p.getZ() > origin.getZ() + FINISH + 0.5) {
                    st = St.CLEAR;
                    s.title("TEAM CLEAR", "", 50);
                    s.sound(ModSounds.BELL, 1f, 1.3f);
                    objective();
                }
            }
            default -> {}
        }
        boolean rivalsDone = rivalClear[0] || rivals.get(0).isEmpty();
        rivalsDone &= rivalClear[1] || rivals.get(1).isEmpty();
        if (st == St.CLEAR && rivalsDone) endGame(false);
    }

    private void tickTeam(ServerPlayerEntity p) {
        double[] offs = {-2.4, -1.2, 1.2, 2.4};
        double cx = 0, cz = 0;
        int n = 0;
        for (int i = 0; i < team.size(); i++) {
            ContestantEntity c = team.get(i);
            if (!c.isAlive() || c == playing) continue;
            c.frozen = false;
            c.goal = p.getPos().add(offs[i % 4], 0, -0.4);
            c.goalSpeed = 1.3;
            c.lookTarget = p;
            cx += c.getX();
            cz += c.getZ();
            n++;
        }
        if (n > 0 && st != St.CLEAR) {
            cx /= n;
            cz /= n;
            double dx = cx - p.getX(), dz = cz - p.getZ();
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > 4.5) {
                p.addVelocity(dx / d * 0.18, 0, dz / d * 0.18);
                p.velocityModified = true;
                if (yankMsg-- <= 0) { s.say("", Cast.CROWD, "The rope bites into your ankle. They can't keep up.", 40); yankMsg = 200; }
            }
        }
    }

    private void ask(ServerPlayerEntity p) {
        st = St.ASSIGN;
        List<String> labels = new ArrayList<>();
        List<Object> who = new ArrayList<>();
        boolean anyFree = false;
        for (ContestantEntity c : team) if (c.isAlive() && !used.contains(c)) anyFree = true;
        int left = 5 - station;
        int freeNpcs = (int) team.stream().filter(c -> c.isAlive() && !used.contains(c)).count();
        boolean mustBeMe = !playerUsed && freeNpcs + 1 > 0 && left <= 1;
        if (!playerUsed || !anyFree) { labels.add("Me"); who.add(p); }
        if (!mustBeMe) {
            for (ContestantEntity c : team) {
                if (!c.isAlive() || (used.contains(c) && anyFree)) continue;
                labels.add(c.data.named() ? c.data.name : "#" + String.format("%03d", c.data.number));
                who.add(c);
                if (labels.size() >= 5) break;
            }
        }
        StringBuilder prompt = new StringBuilder("Who plays " + NAMES[station] + "?\n" + DESC[station]);
        for (Object o : who) if (o instanceof ContestantEntity c) prompt.append("\n").append(c.data.named() ? c.data.name : "#" + c.data.number)
                .append(": ").append(c.data.skill > 0.82f ? "steady hands" : c.data.skill > 0.62f ? "decent" : "shaky");
        if (!playerUsed) prompt.append("\nEveryone plays once. You must play one game yourself.");
        Choice.ask(p, "GAME 8 · STATION " + (station + 1) + " OF 5", prompt.toString(), labels, 25, i -> {
            Object o = who.get(i < 0 ? 0 : Math.min(i, who.size() - 1));
            if (o instanceof ServerPlayerEntity pl) {
                playerUsed = true;
                st = St.PLAYER;
                openPlayer(pl);
            } else {
                ContestantEntity c = (ContestantEntity) o;
                used.add(c);
                playing = c;
                st = St.NPC;
                npcT = 0;
                attempts = 0;
                c.goal = at(30.5, 1, stationZ(station) - 1.0);
                c.goalSpeed = 1.0;
                c.lookTarget = null;
                if ("Lucky".equals(c.data.name)) s.say("Lucky", Cast.RIVAL, "Watch and learn, kids.", 40);
                else if ("Sergeant Okafor".equals(c.data.name)) s.say("Sergeant Okafor", Cast.FRIEND, "On it.", 30);
                else if ("Mae".equals(c.data.name)) s.say("Mae", Cast.ELDER, "Steady hands. I can do steady hands.", 40);
            }
            objective();
        });
    }

    private void openPlayer(ServerPlayerEntity p) {
        NbtCompound n = new NbtCompound();
        n.putString("name", NAMES[station]);
        n.putString("desc", DESC[station]);
        n.putInt("hits", HITS[station]);
        n.putFloat("zone", ZONE[station]);
        n.putFloat("speed", SPEED[station]);
        n.putInt("station", station);
        Net.send(p, "penta_play", n);
    }

    void playerResult(ServerPlayerEntity p, boolean ok) {
        if (st != St.PLAYER) return;
        if (ok) {
            stationWon("You");
        } else {
            s.sound(SoundEvents.BLOCK_WOOD_BREAK, 0.8f, 0.7f);
            s.say("", Cast.CROWD, "Miss. Again.", 30);
            // Re-open after a beat (costs time).
            int at = t + 30;
            pendingReopen = at;
        }
    }

    private int pendingReopen = -1;

    private void tickNpcAttempt() {
        ContestantEntity c = playing;
        if (c == null || !c.isAlive()) { st = St.WALK; playing = null; return; }
        npcT++;
        if (npcT < 30) return; // walking onto the mat
        c.lookTarget = null;
        c.frozen = true;
        int phaseT = (npcT - 30) % 70;
        if (phaseT % 12 == 0) {
            c.swingHand(Hand.MAIN_HAND);
            s.world.playSound(null, c.getBlockPos(), station == 3 ? SoundEvents.ENTITY_SNOWBALL_THROW : SoundEvents.BLOCK_WOOD_HIT, SoundCategory.PLAYERS, 0.8f, 1f + s.rng.nextFloat() * 0.3f);
            s.world.spawnParticles(ParticleTypes.CLOUD, c.getX(), c.getY() + 0.2, c.getZ() + 0.6, 3, 0.2, 0.05, 0.2, 0.01);
        }
        if (phaseT == 69) {
            attempts++;
            float p = Math.min(0.9f, Math.max(0.12f, NPC_BASE[station] * (0.4f + 0.8f * c.data.skill)));
            if ("Lucky".equals(c.data.name)) p *= 0.75f;
            if (s.rng.nextFloat() < p) {
                stationWon(c.data.named() ? c.data.name : "#" + c.data.number);
                c.frozen = false;
            } else {
                s.sound(SoundEvents.ENTITY_VILLAGER_NO, 0.5f, 0.8f);
                String who = c.data.named() ? c.data.name : "#" + String.format("%03d", c.data.number);
                String[] lines = attempts > 2 ? new String[]{"Come on... come ON.", "I'm sorry, I'm sorry, one more."} : new String[]{"Missed!", "Again. Again."};
                if ("Lucky".equals(c.data.name) && attempts == 2) s.say("Lucky", Cast.RIVAL, "The floor's uneven! That one doesn't count!", 40);
                else s.say(who, Cast.CROWD, lines[s.rng.nextInt(lines.length)], 30);
            }
        }
    }

    private void stationWon(String who) {
        matDone(30, station);
        s.title("✔ " + NAMES[station].toUpperCase(), who + " did it.", 40);
        s.sound(ModSounds.BELL, 0.8f, 1.2f + station * 0.08f);
        playing = null;
        station++;
        st = station >= 5 ? St.FINISH : St.WALK;
        objective();
    }

    // ------------------------------------------------------------------ rival lanes

    private int rivalStationTime(List<ContestantEntity> l, int k) {
        if (l.isEmpty()) return 99999;
        ContestantEntity c = l.get(Math.min(k, l.size() - 1));
        float p = Math.min(0.9f, Math.max(0.12f, NPC_BASE[k] * (0.4f + 0.8f * c.data.skill)));
        int n = 1;
        while (s.rng.nextFloat() > p && n < 12) n++;
        return n * 70 + 160;
    }

    private void tickRivals() {
        int[] laneIdx = {0, 2};
        for (int r = 0; r < 2; r++) {
            List<ContestantEntity> l = rivals.get(r);
            if (l.isEmpty() || rivalClear[r]) continue;
            int lane = LANES[laneIdx[r]];
            int k = rivalStation[r];
            double z = k < 5 ? stationZ(k) - 1.0 : FINISH + 3;
            for (int i = 0; i < l.size(); i++) {
                ContestantEntity c = l.get(i);
                if (!c.isAlive() || Session.marked(c)) continue;
                c.frozen = false;
                c.goal = at(lane + 0.5 + (i - 2) * 1.2, 1, z - (i == Math.min(k, l.size() - 1) ? 0 : 1.6));
                c.goalSpeed = 1.1;
                if (k < 5 && i == Math.min(k, l.size() - 1) && t % 12 == 0 && c.squaredDistanceTo(c.goal) < 2) c.swingHand(Hand.MAIN_HAND);
            }
            if (k >= 5) { rivalClear[r] = true; continue; }
            if (t >= rivalNext[r]) {
                matDone(lane, k);
                rivalStation[r]++;
                rivalNext[r] = rivalStation[r] < 5 ? t + rivalStationTime(l, rivalStation[r]) : t + 200;
            }
        }
    }

    // ------------------------------------------------------------------ end

    private void timeUp() {
        s.say("Loudspeaker", Cast.PA, "Time is up. Teams that have not crossed the line are eliminated.", 80);
        s.sound(ModSounds.ALARM, 1f, 0.8f);
        boolean teamFailed = st != St.CLEAR;
        ServerPlayerEntity p = s.player();
        if (p != null) Choice.cancel(p);
        for (ServerPlayerEntity pl : s.players()) Net.send(pl, "penta_close");
        int i = 0;
        if (teamFailed) {
            for (ContestantEntity c : team) if (c.isAlive()) s.eliminate(c, null, 6 + 5 * i++);
            for (ServerPlayerEntity pl : s.activePlayers()) {
                GuardEntity g = s.nearestGuard(pl);
                if (g != null) g.execute(pl, 30); else s.eliminatePlayer(pl, "Team didn't finish");
            }
        }
        for (int r = 0; r < 2; r++)
            if (!rivalClear[r]) for (ContestantEntity c : rivals.get(r)) if (c.isAlive()) s.eliminate(c, null, 6 + 5 * i++);
        endGame(teamFailed);
    }

    private void endGame(boolean teamFailed) {
        if (over) return;
        over = true;
        overT = 0;
        stopTimer();
        s.hud().remove("objective");
        s.markHud();
        // The teams nobody saw: about four in ten don't make it.
        for (Roster.Member m : offscreen) if (s.rng.nextFloat() < 0.4f) s.eliminateQuietly(m);
    }

    private void tickOver() {
        overT++;
        if (overT == 80 && !s.activePlayers().isEmpty()) {
            for (ServerPlayerEntity p : s.players()) p.removeStatusEffect(StatusEffects.SLOWNESS);
            Vec3d fin = at(30.5, 1, FINISH);
            Cutscene c = new Cutscene()
                    .shot(fin.add(-14, 10, 10), fin.add(14, 10, 10), fin.add(0, 0, -30), fin.add(0, 0, -30), 140).fadeIn(10)
                    .say("Loudspeaker", Cast.PA, "Game 8 is over.")
                    .say("", Cast.CROWD, "Someone cuts the ropes. Your ankle is raw. The mats behind you are green, or they're red.")
                    .fadeOut(20);
            s.playCutscene(c, this::finish);
        }
    }

    @Override
    public void cutsceneTick() {}

    @Override
    public void cleanup() {
        for (ServerPlayerEntity p : s.players()) {
            p.removeStatusEffect(StatusEffects.SLOWNESS);
            Net.send(p, "penta_close");
        }
        ServerPlayerEntity p = s.player();
        if (p != null) Choice.cancel(p);
    }

    /** Re-open the player's mini-game a beat after a miss. */
    private void tickReopen() {
        if (pendingReopen >= 0 && t >= pendingReopen && st == St.PLAYER) {
            pendingReopen = -1;
            ServerPlayerEntity p = s.activePlayers().isEmpty() ? null : s.activePlayers().get(0);
            if (p != null) openPlayer(p);
        }
    }
}
