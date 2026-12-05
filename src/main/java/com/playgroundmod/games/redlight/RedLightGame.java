package com.playgroundmod.games.redlight;

import com.playgroundmod.ModSounds;
import com.playgroundmod.Playground;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.DollEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Session;
import com.playgroundmod.games.story.Transitions;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Game 1 (and Game 7, the Season 2 rematch at dusk): Red Light, Green Light.
 * <p>Miss Pip sings with her back to the field: run. The song ends, her head snaps round: freeze.
 * After a short grace (the time her head takes to turn) anything that moves is shot. The NPCs are fast and
 * mostly disciplined; the clever ones stop a beat before the song ends, the nervous ones don't stop in time,
 * and the nasty ones shove whoever is next to them just as she turns. Including you.
 */
public class RedLightGame extends Game {
    public static void commonInit() {}

    private final boolean rematch;
    // Field geometry (relative): width 64, start line z=10, finish line z=140.
    static final int W = 64, START = 10, FINISH = 140, LEN = 170, WALL_H = 22;

    private enum Light { WAIT, GREEN, TURNING, RED }
    private Light light = Light.WAIT;
    private int lightT, lightLen;
    private int grace;
    private float songPitch;
    private boolean fakeOut;
    private DollEntity doll;
    private final Map<UUID, Vec3d> frozenAt = new HashMap<>();
    private final Set<UUID> safePlayers = new HashSet<>();
    private final Map<ContestantEntity, Integer> stopDelay = new HashMap<>();
    private final Set<ContestantEntity> finished = new HashSet<>();
    private boolean over;
    private int overT;
    private int firstRedKills = -1;
    private int redCount;
    /** Players Miss Pip has already let off once. */
    private final Set<UUID> warned = new HashSet<>();

    public RedLightGame(boolean rematch) {
        this.rematch = rematch;
    }

    @Override public String title() { return "Red Light, Green Light"; }
    @Override public String rules() { return "Move while Miss Pip sings. Freeze when she turns. Cross the line before time runs out."; }

    @Override
    public void begin() {
        build();
        Vec3d dollPos = at(W / 2.0 + 0.5, 1, FINISH + 14);
        doll = s.spawnDoll(dollPos, 0);
        // Guards along the sides and behind the line.
        for (int i = 0; i < 5; i++) {
            double z = START + 15 + i * 26;
            s.spawnGuard(at(3.5, 1, z), -90, i % 2);
            s.spawnGuard(at(W - 2.5, 1, z), 90, (i + 1) % 2);
        }
        s.spawnGuard(at(W / 2.0 - 8, 1, FINISH + 8), 180, 2);
        s.spawnGuard(at(W / 2.0 + 8, 1, FINISH + 8), 180, 0);

        int n = s.roster.size() + s.players().size();
        int perRow = 16;
        List<Vec3d> spots = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int row = i / perRow, col = i % perRow;
            spots.add(at(W / 2.0 - perRow * 1.6 / 2 + col * 1.6 + 0.8, 1, START - 2.5 - row * 1.8));
        }
        java.util.Collections.shuffle(spots, new java.util.Random(s.rng.nextLong()));
        int k = 0;
        for (ServerPlayerEntity p : s.players()) {
            s.dress(p);
            s.teleport(p, spots.get(k++), 0, 0);
        }
        final int off = k;
        s.spawnAll(i -> spots.get(off + i), 0);
        s.clearHud();
        hudHeader(rematch ? 7 : 1);
        if (rematch) s.hud().putInt("time", 13200);
        s.markHud();

        Vec3d mid = at(W / 2.0, 1, (START + FINISH) / 2.0);
        Vec3d crowd = at(W / 2.0, 1, START - 6);
        Vec3d head = dollPos.add(0, 8.5, 0);
        Cutscene intro = new Cutscene()
                .shot(at(W / 2.0, 30, START - 20), at(W / 2.0, 18, START + 20), mid, head, 150).fadeIn(30)
                .title("GAME " + (rematch ? 7 : 1), title())
                .shot(head.add(-12, -2, -18), head.add(-6, -1, -12), head, head, 120)
                .say("Miss Pip", Cast.PIP, rematch ? "Welcome back, everybody! Did you miss me? I missed you!" : "Hello, hello, everybody! I'm Miss Pip!")
                .say("Miss Pip", Cast.PIP, "When I sing, you may move. When I turn around... you stand still. Still as a statue!")
                .during(30, () -> doll.setWatching(true))
                .during(100, () -> doll.setWatching(false))
                .shot(crowd.add(-10, 4, 8), crowd.add(10, 4, 8), crowd, crowd, 140)
                .say("Loudspeaker", Cast.PA, "Players who move after the song ends will be eliminated.")
                .say("Loudspeaker", Cast.PA, "Cross the finish line within the time limit. The game begins now.")
                .shot(head.add(0, -5, -30), head.add(0, -4, -22), head, head, 60);
        if (!rematch) intro.say("Tomas", Cast.FRIEND, "Eliminated? What does that mean, elimin—");
        Cutscene march = Transitions.march(s, "GAME " + (rematch ? 7 : 1));
        s.playCutscene(march, () -> {
            for (ServerPlayerEntity p : s.players()) {
                p.teleport(s.world, spots.get(s.players().indexOf(p)).x, origin.getY() + 1, spots.get(s.players().indexOf(p)).z, 0, 0);
            }
            s.playCutscene(intro, this::play);
        });
    }

    private void play() {
        startTimer(rematch ? 140 : 160);
        light = Light.WAIT;
        lightT = 0;
        lightLen = 30;
        s.hud().putString("objective", "Reach the finish line. Freeze when she turns.");
        s.markHud();
    }

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(-2, 0, -20, W + 2, WALL_H + 30, LEN + 2);
        a.fill(0, 0, -20, W, 0, LEN, ModBlocks.FIELD_DIRT.getDefaultState());
        // Walls: painted sky above a pale band.
        for (int z = -20; z <= LEN; z++) {
            paintWall(a, 0, z);
            paintWall(a, W, z);
        }
        for (int x = 0; x <= W; x++) {
            paintWall(a, x, -20);
            paintWall(a, x, LEN);
        }
        // Lines.
        a.fill(1, 0, START, W - 1, 0, START, ModBlocks.COURT_LINE.getDefaultState());
        a.fill(1, 0, FINISH, W - 1, 0, FINISH, Blocks.RED_CONCRETE.getDefaultState());
        // The big tree behind Miss Pip.
        int tx = W / 2, tz = FINISH + 22;
        a.fill(tx - 1, 1, tz - 1, tx + 1, 12, tz + 1, Blocks.DARK_OAK_LOG.getDefaultState());
        for (int y = 9; y < 22; y++) {
            double r = 7.5 - Math.abs(y - 15) * 0.6;
            for (int x = -8; x <= 8; x++)
                for (int z = -8; z <= 8; z++)
                    if (x * x + z * z <= r * r && s.rng.nextFloat() < 0.85f)
                        a.set(tx + x, y, tz + z, (y < 11 && (x * x + z * z) < 4) ? Blocks.DARK_OAK_LOG.getDefaultState() : Blocks.OAK_LEAVES.getDefaultState()
                                .with(net.minecraft.block.LeavesBlock.PERSISTENT, true));
        }
        // Branches.
        for (int i = 0; i < 4; i++) {
            int dx = i % 2 == 0 ? 1 : -1, dz = i < 2 ? 1 : -1;
            for (int j = 1; j < 5; j++) a.set(tx + dx * j, 11 + j / 2, tz + dz * j, Blocks.DARK_OAK_LOG.getDefaultState());
        }
        // Grass tufts on the dirt.
        for (int i = 0; i < 260; i++) {
            int x = 1 + s.rng.nextInt(W - 1), z = -18 + s.rng.nextInt(LEN + 16);
            a.set(x, 0, z, Blocks.COARSE_DIRT.getDefaultState());
        }
        // Light rig for the dusk rematch.
        if (rematch) {
            for (int z = 20; z < LEN; z += 30) {
                a.set(1, WALL_H - 2, z, Blocks.SEA_LANTERN.getDefaultState());
                a.set(W - 1, WALL_H - 2, z, Blocks.SEA_LANTERN.getDefaultState());
            }
        }
    }

    private void paintWall(Arena a, int x, int z) {
        BlockState low = ModBlocks.PASTEL_YELLOW.getDefaultState();
        for (int y = 1; y <= WALL_H; y++) {
            BlockState b = y <= 2 ? low : ((x * 7 + z * 3 + y * 11) % 23 == 0 || (y > 10 && (x + z * 2 + y) % 17 < 3)) ? ModBlocks.CLOUD_MURAL.getDefaultState() : ModBlocks.SKY_MURAL.getDefaultState();
            a.set(x, y, z, b);
        }
    }

    @Override
    public void tick() {
        if (over) { tickOver(); return; }
        if (timerTick()) { timeUp(); return; }
        lightT++;
        switch (light) {
            case WAIT -> { if (lightT >= lightLen) startGreen(); }
            case GREEN -> {
                tickNpcsGreen();
                if (!fakeOut && lightLen - lightT == 14) { s.hud().putString("light", "yellow"); s.markHud(); }
                if (lightT >= lightLen) startTurning();
            }
            case TURNING -> {
                tickNpcsStopping();
                if (lightT >= grace) startRed();
            }
            case RED -> {
                tickNpcsStopping();
                watchPlayers();
                if (lightT >= lightLen) startGreen();
            }
        }
        checkFinishers();
        if (s.activePlayers().isEmpty()) return;
        boolean npcsLeft = s.aliveNpcs().stream().anyMatch(c -> !finished.contains(c) && !Session.marked(c));
        boolean playersLeft = s.activePlayers().stream().anyMatch(p -> !safePlayers.contains(p.getUuid()));
        if (!npcsLeft && !playersLeft) endGame();
    }

    private void startGreen() {
        light = Light.GREEN;
        lightT = 0;
        songPitch = rematch ? 0.8f + s.rng.nextFloat() * 1.0f : 0.75f + s.rng.nextFloat() * 0.75f;
        lightLen = (int) (90 / songPitch);
        fakeOut = rematch && s.rng.nextFloat() < 0.15f;
        if (fakeOut) lightLen = (int) (lightLen * (0.5 + s.rng.nextFloat() * 0.25));
        doll.setWatching(false);
        s.sound(ModSounds.PIP_SONG, 1.6f, songPitch);
        s.hud().putString("light", "green");
        s.markHud();
        frozenAt.clear();
        for (ContestantEntity c : s.aliveNpcs()) if (!Session.marked(c) && !finished.contains(c)) c.frozen = false;
    }

    private void startTurning() {
        light = Light.TURNING;
        lightT = 0;
        redCount++;
        grace = rematch ? 9 : 12;
        doll.setWatching(true);
        for (ServerPlayerEntity p : s.players())
            p.networkHandler.sendPacket(new StopSoundS2CPacket(Playground.id("pip_song"), SoundCategory.MASTER));
        s.sound(ModSounds.PIP_SCAN, 1.4f, 1f);
        s.hud().putString("light", "red");
        s.markHud();
        // Everyone decides when they'll actually manage to stop.
        stopDelay.clear();
        for (ContestantEntity c : s.aliveNpcs()) {
            if (finished.contains(c) || Session.marked(c)) continue;
            float nerve = c.data != null ? c.data.nerve : 0.6f;
            float skill = c.data != null ? c.data.skill : 0.5f;
            // Clever players stopped early (anticipated): delay 0. Everyone else reacts.
            int d = skill > 0.82f && s.rng.nextFloat() < skill ? 0 : (int) Math.round((1 - nerve) * 9 + s.rng.nextGaussian() * 1.8);
            if (fakeOut) d += 2; // the song cut out mid-phrase: everyone is a beat late
            stopDelay.put(c, Math.max(0, d));
            // The nasty ones shove a neighbour as she turns.
            if (redCount >= 3 && c.data != null && c.data.aggression > 0.8f && s.rng.nextFloat() < 0.12f) shoveNeighbour(c);
        }
    }

    private void shoveNeighbour(ContestantEntity c) {
        ServerPlayerEntity target = null;
        for (ServerPlayerEntity p : s.activePlayers())
            if (!safePlayers.contains(p.getUuid()) && p.squaredDistanceTo(c) < 2.6 * 2.6) target = p;
        if (target != null) {
            c.shove(target, 0.3);
            s.say(c.data.display(), Cast.RIVAL, "Oops.", 30);
            return;
        }
        for (ContestantEntity o : s.aliveNpcs())
            if (o != c && !finished.contains(o) && o.squaredDistanceTo(c) < 2.2 * 2.2) {
                c.shove(o, 0.6);
                stopDelay.put(o, 99); // stumbles and keeps moving
                return;
            }
    }

    private void startRed() {
        light = Light.RED;
        lightT = 0;
        lightLen = 40 + s.rng.nextInt(rematch ? 50 : 40);
        for (ServerPlayerEntity p : s.activePlayers()) frozenAt.put(p.getUuid(), p.getPos());
        // Anyone who hadn't stopped by now is caught.
        int kills = 0;
        for (Map.Entry<ContestantEntity, Integer> e : stopDelay.entrySet()) {
            ContestantEntity c = e.getKey();
            if (!c.isAlive() || finished.contains(c)) continue;
            if (e.getValue() > grace) { s.eliminate(c, null, 3 + s.rng.nextInt(14)); kills++; }
        }
        if (firstRedKills < 0) {
            firstRedKills = kills;
            if (kills == 0) {
                // There's always one on the first red light. That's how they learn.
                List<ContestantEntity> l = s.aliveNpcs().stream().filter(c -> !finished.contains(c) && (c.data == null || !c.data.named())).toList();
                if (!l.isEmpty()) { s.eliminate(l.get(s.rng.nextInt(l.size())), null, 6); kills++; }
            }
            if (kills > 0) s.say("Loudspeaker", Cast.PA, "Eliminated.", 40);
            panic(kills + 2);
        }
    }

    /** After the first shots, some people run. */
    private void panic(int n) {
        for (ContestantEntity c : s.aliveNpcs()) {
            if (n <= 0) break;
            if (finished.contains(c) || Session.marked(c) || c.data == null || c.data.named()) continue;
            if (c.data.nerve < 0.45f && s.rng.nextFloat() < 0.5f) {
                c.frozen = false;
                c.goal = new Vec3d(c.getX() + s.rng.nextGaussian() * 4, c.getY(), origin.getZ() - 10);
                c.goalSpeed = 1.6;
                s.eliminate(c, null, 12 + s.rng.nextInt(20));
                n--;
            }
        }
    }

    private void tickNpcsGreen() {
        int remaining = lightLen - lightT;
        for (ContestantEntity c : s.aliveNpcs()) {
            if (finished.contains(c) || Session.marked(c)) continue;
            float sp = c.data != null ? c.data.speed : 0.5f;
            float skill = c.data != null ? c.data.skill : 0.5f;
            // Smart contestants count the song and stop a moment early.
            if (!fakeOut && skill > 0.82f && remaining < 4 + (int) ((1 - skill) * 6)) { c.goal = null; c.frozen = true; continue; }
            c.frozen = false;
            if (c.goal == null || c.timer-- <= 0) {
                c.goal = new Vec3d(c.getX() + s.rng.nextGaussian() * 0.6, c.getY(), origin.getZ() + FINISH + 4 + s.rng.nextInt(8));
                c.timer = 20;
            }
            c.goalSpeed = 1.05 + sp * 0.55;
        }
    }

    private void tickNpcsStopping() {
        for (ContestantEntity c : s.aliveNpcs()) {
            if (finished.contains(c) || Session.marked(c)) continue;
            Integer d = stopDelay.get(c);
            if (d == null || lightT + (light == Light.RED ? grace : 0) >= d) { c.frozen = true; c.goal = null; }
        }
    }

    private void watchPlayers() {
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (safePlayers.contains(p.getUuid())) continue;
            Vec3d f = frozenAt.get(p.getUuid());
            if (f == null) continue;
            Vec3d now = p.getPos();
            double dx = now.x - f.x, dz = now.z - f.z, dy = now.y - f.y;
            if (dx * dx + dz * dz > 0.3 * 0.3 || dy > 0.4) {
                frozenAt.remove(p.getUuid());
                if (warned.add(p.getUuid())) {
                    // First slip is forgiven: a warning shot into the dirt.
                    s.say("Miss Pip", Cast.PIP, "I saw that! ...I'll let it go. Just this once.", 60);
                    s.title("WARNING", "Next time you move on red, you're out.", 50);
                    s.sound(ModSounds.STING, 0.8f, 1.2f);
                    GuardEntity g = s.nearestGuard(p);
                    if (g != null) com.playgroundmod.item.Guns.fire(s.world, g, g.getEyePos(),
                            p.getPos().add(1.5, 0, 1.5).subtract(g.getEyePos()).normalize(), com.playgroundmod.item.Guns.RIFLE, null);
                    frozenAt.put(p.getUuid(), now);
                    continue;
                }
                GuardEntity g = s.nearestGuard(p);
                s.say("Miss Pip", Cast.PIP, "I seeeee you!", 30);
                if (g != null) g.execute(p, 4);
                else s.eliminatePlayer(p, "Moved on red light");
            }
        }
    }

    private void checkFinishers() {
        double fz = origin.getZ() + FINISH + 0.5;
        for (ContestantEntity c : s.aliveNpcs()) {
            if (!finished.contains(c) && !Session.marked(c) && c.getZ() > fz) {
                finished.add(c);
                c.goal = new Vec3d(c.getX(), c.getY(), fz + 3 + s.rng.nextInt(6));
                c.goalSpeed = 0.8;
                c.frozen = false;
            }
            if (finished.contains(c) && c.goal != null && c.squaredDistanceTo(c.goal) < 1) c.goal = null;
        }
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (!safePlayers.contains(p.getUuid()) && p.getZ() > fz) {
                safePlayers.add(p.getUuid());
                s.title("SAFE", "", 40);
                s.sound(ModSounds.BELL, 0.8f, 1.4f);
                s.hud().putString("objective", "You made it. Wait for the others.");
                s.markHud();
            }
        }
    }

    private void timeUp() {
        s.say("Loudspeaker", Cast.PA, "Time is up. All players who did not cross the line are eliminated.", 80);
        doll.setWatching(true);
        int i = 0;
        for (ContestantEntity c : s.aliveNpcs()) {
            if (!finished.contains(c) && !Session.marked(c)) { s.eliminate(c, null, 5 + i * 3 + s.rng.nextInt(5)); i++; }
        }
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (!safePlayers.contains(p.getUuid())) {
                GuardEntity g = s.nearestGuard(p);
                if (g != null) g.execute(p, 20); else s.eliminatePlayer(p, "Out of time");
            }
        }
        endGame();
    }

    private void endGame() {
        if (over) return;
        over = true;
        overT = 0;
        stopTimer();
        s.hud().remove("light");
        s.hud().remove("objective");
        s.markHud();
    }

    private void tickOver() {
        overT++;
        if (overT == 60 && !s.activePlayers().isEmpty()) {
            for (ContestantEntity c : s.aliveNpcs()) { c.frozen = false; c.goal = null; }
            doll.setWatching(false);
            Vec3d mid = at(W / 2.0, 1, (START + FINISH) / 2.0);
            Cutscene c = new Cutscene()
                    .shot(mid.add(-20, 25, -50), mid.add(20, 25, -50), mid, mid.add(0, 0, 30), 140).fadeIn(10)
                    .say("Loudspeaker", Cast.PA, "Game " + (rematch ? 7 : 1) + " is over.")
                    .say("", Cast.CROWD, "Nobody on the far side of the line says anything for a long time.")
                    .fadeOut(20);
            s.playCutscene(c, this::finish);
        }
    }

    @Override
    public void cleanup() {
        for (ServerPlayerEntity p : s.players())
            p.networkHandler.sendPacket(new StopSoundS2CPacket(Playground.id("pip_song"), SoundCategory.MASTER));
    }
}
