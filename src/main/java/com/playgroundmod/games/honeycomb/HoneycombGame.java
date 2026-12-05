package com.playgroundmod.games.honeycomb;

import com.playgroundmod.ModSounds;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Props;
import com.playgroundmod.game.Session;
import com.playgroundmod.game.Sessions;
import com.playgroundmod.games.story.Transitions;
import com.playgroundmod.net.Net;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Game 2: Honeycomb. Everyone picks one of four lines in a pastel playground without knowing why.
 * Then the tins open: carve the shape out of a disc of honeycomb candy with a needle before time runs out.
 * Crack it and you're shot. The player carves in {@code HoneycombScreen}; NPCs finish or crack by skill.
 */
public class HoneycombGame extends Game {
    public static final String[] SHAPES = {"circle", "triangle", "star", "umbrella"};
    public static final String[] SYMBOLS = {"○", "△", "☆", "☂"};
    /** Chance an average contestant cracks this shape. */
    private static final float[] CRACK = {0.08f, 0.2f, 0.38f, 0.6f};
    static final int W = 48, D = 48, WALL_H = 14;
    static final int LANE_Z1 = 8, LANE_Z2 = 22;
    static final int CARVE_SECONDS = 120;

    public static void commonInit() {
        Net.onAction("honeycomb_done", (p, d) -> {
            Session s = Sessions.of(p);
            if (s != null && s.step() instanceof HoneycombGame g) g.playerResult(p, true);
        });
        Net.onAction("honeycomb_crack", (p, d) -> {
            Session s = Sessions.of(p);
            if (s != null && s.step() instanceof HoneycombGame g) g.playerResult(p, false);
        });
    }

    private enum Phase { INTRO, PICK, CARVE, OVER }
    private Phase phase = Phase.INTRO;
    private final Map<ContestantEntity, Integer> laneOf = new HashMap<>();
    private final Map<UUID, Integer> playerLane = new HashMap<>();
    private final Map<ContestantEntity, Integer> resolveAt = new HashMap<>();
    private final Map<ContestantEntity, Boolean> willCrack = new HashMap<>();
    private final Set<ContestantEntity> passed = new HashSet<>();
    private final Set<UUID> playersDone = new HashSet<>();
    private int carveT;
    private int carveLen;
    private boolean rushed;

    @Override public String title() { return "Honeycomb"; }
    @Override public String rules() { return "Carve the shape out of the candy without cracking it."; }

    static int laneX1(int lane) { return 2 + lane * 12; }

    @Override
    public void begin() {
        build();
        int n = s.roster.size();
        // Everyone arrives at the south end of the playground.
        for (ServerPlayerEntity p : s.players()) s.dress(p);
        s.spawnAll(i -> at(4 + (i % 20) * 2.0 + s.rng.nextDouble() * 0.5, 1, D - 2.5 - (i / 20) * 1.4), 180);
        for (int i = 0; i < 3; i++) s.spawnGuard(at(laneX1(i) + 11, 1, 4), 0, i % 2);
        s.spawnGuard(at(3, 1, 30), -90, 0);
        s.spawnGuard(at(W - 3, 1, 30), 90, 1);
        s.spawnGuard(at(W / 2.0, 1, 3), 0, 2);
        s.clearHud();
        hudHeader(2);
        Vec3d entry = at(W / 2.0, 1, D - 6);
        Vec3d lanes = at(W / 2.0, 1, (LANE_Z1 + LANE_Z2) / 2.0);
        Cutscene intro = new Cutscene()
                .shot(at(W / 2.0, 22, D + 6), at(W / 2.0, 14, D - 6), lanes, lanes, 140).fadeIn(25)
                .title("GAME 2", "")
                .say("", Cast.CROWD, "A playground. Slides, a sandbox, a jungle gym. Every wall painted with children who aren't there.")
                .shot(lanes.add(-18, 6, 10), lanes.add(18, 6, 10), lanes, lanes, 130)
                .say("Loudspeaker", Cast.PA, "Players, please choose one of the four lines in front of you.")
                .say("Loudspeaker", Cast.PA, "You will not be able to change your choice. Choose carefully.");
        ContestantEntity grandma = s.npcNamed("Grandma Sun");
        if (grandma != null) intro.hold(grandma.getPos().add(2, 1.8, -2.5), grandma.getPos().add(0, 1.4, 0), 80).lookAt(grandma, 1.5)
                .say("Grandma Sun", Cast.ELDER, "Four shapes... I've seen this somewhere. Oh, I know this one. Pick a simple one, dear.");
        s.playCutscene(Transitions.march(s, "GAME 2"), () -> {
            s.teleportPlayers(entry, 180);
            for (ServerPlayerEntity p : s.players()) p.setYaw(180);
            s.playCutscene(intro, this::startPick);
        });
    }

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(-2, 0, -2, W + 2, WALL_H + 6, D + 2);
        BlockState[] tiles = {ModBlocks.PASTEL_PINK.getDefaultState(), ModBlocks.PASTEL_MINT.getDefaultState(),
                ModBlocks.PASTEL_YELLOW.getDefaultState(), ModBlocks.PASTEL_BLUE.getDefaultState()};
        for (int x = 0; x <= W; x++)
            for (int z = 0; z <= D; z++)
                a.set(x, 0, z, ((x / 4 + z / 4) % 2 == 0) ? Blocks.SMOOTH_SANDSTONE.getDefaultState() : Blocks.SANDSTONE.getDefaultState());
        for (int y = 1; y <= WALL_H; y++) {
            BlockState b = y <= 2 ? ModBlocks.PASTEL_LILAC.getDefaultState() : y >= WALL_H - 1 ? ModBlocks.CLOUD_MURAL.getDefaultState() : ModBlocks.PLAYGROUND_MURAL.getDefaultState();
            a.fill(0, y, 0, W, y, 0, b);
            a.fill(0, y, D, W, y, D, b);
            a.fill(0, y, 0, 0, y, D, b);
            a.fill(W, y, 0, W, y, D, b);
        }
        // Open sky above (painted ceiling would feel like the dorm). Four lanes, one colour each, chalk borders.
        for (int lane = 0; lane < 4; lane++) {
            int x1 = laneX1(lane), x2 = x1 + 9;
            a.fill(x1, 0, LANE_Z1, x2, 0, LANE_Z2, tiles[lane]);
            a.fill(x1, 0, LANE_Z1, x2, 0, LANE_Z1, ModBlocks.COURT_LINE.getDefaultState());
            a.fill(x1, 0, LANE_Z2, x2, 0, LANE_Z2, ModBlocks.COURT_LINE.getDefaultState());
            a.fill(x1, 0, LANE_Z1, x1, 0, LANE_Z2, ModBlocks.COURT_LINE.getDefaultState());
            a.fill(x2, 0, LANE_Z1, x2, 0, LANE_Z2, ModBlocks.COURT_LINE.getDefaultState());
            Props.text(s, at(x1 + 5, 4.5, 2.5), Text.literal(SYMBOLS[lane]).formatted(Formatting.WHITE, Formatting.BOLD), 6f, 0x40000000);
        }
        // Slide: ladder + platform + slope of slabs.
        int sx = 6, sz = 32;
        a.fill(sx, 1, sz, sx + 2, 4, sz + 2, Blocks.AIR.getDefaultState());
        a.fill(sx, 1, sz, sx, 4, sz, ModBlocks.PASTEL_BLUE.getDefaultState());
        a.fill(sx + 2, 1, sz, sx + 2, 4, sz, ModBlocks.PASTEL_BLUE.getDefaultState());
        a.fill(sx, 5, sz, sx + 2, 5, sz + 1, ModBlocks.PASTEL_YELLOW.getDefaultState());
        for (int i = 0; i < 5; i++) a.fill(sx, 4 - i, sz + 2 + i, sx + 2, 4 - i, sz + 2 + i,
                Blocks.SMOOTH_QUARTZ_SLAB.getDefaultState());
        for (int y = 1; y <= 4; y++) a.set(sx + 1, y, sz - 1, Arena.facing(Blocks.LADDER.getDefaultState(), net.minecraft.util.math.Direction.NORTH));
        // Jungle gym: a pastel frame cube.
        int jx = 20, jz = 30;
        for (int x = 0; x <= 6; x += 3)
            for (int z = 0; z <= 6; z += 3) a.fill(jx + x, 1, jz + z, jx + x, 6, jz + z, ModBlocks.PASTEL_PINK.getDefaultState());
        for (int y = 3; y <= 6; y += 3) {
            a.fill(jx, y, jz, jx + 6, y, jz, Blocks.IRON_BARS.getDefaultState());
            a.fill(jx, y, jz + 6, jx + 6, y, jz + 6, Blocks.IRON_BARS.getDefaultState());
            a.fill(jx, y, jz, jx, y, jz + 6, Blocks.IRON_BARS.getDefaultState());
            a.fill(jx + 6, y, jz, jx + 6, y, jz + 6, Blocks.IRON_BARS.getDefaultState());
        }
        // Sandbox.
        a.fill(34, 0, 30, 42, 0, 38, Blocks.SAND.getDefaultState());
        a.fill(33, 1, 29, 43, 1, 29, ModBlocks.PASTEL_MINT.getDefaultState());
        a.fill(33, 1, 39, 43, 1, 39, ModBlocks.PASTEL_MINT.getDefaultState());
        a.fill(33, 1, 29, 33, 1, 39, ModBlocks.PASTEL_MINT.getDefaultState());
        a.fill(43, 1, 29, 43, 1, 39, ModBlocks.PASTEL_MINT.getDefaultState());
    }

    // ---------------------------------------------------------------- pick

    private void startPick() {
        phase = Phase.PICK;
        startTimer(25);
        s.hud().putString("objective", "Stand inside one of the four lines.");
        s.markHud();
        // NPCs choose. Most people pick the simple-looking symbols; a few overthink it.
        for (ContestantEntity c : s.aliveNpcs()) {
            int lane = pickLane(c);
            laneOf.put(c, lane);
            c.goal = laneSpot(lane, laneOf.values().stream().filter(l -> l == lane).count() - 1 + s.rng.nextInt(3));
            c.goalSpeed = 1.0 + s.rng.nextDouble() * 0.3;
            c.usePath = true;
        }
    }

    private int pickLane(ContestantEntity c) {
        String n = c.data != null ? c.data.name : "";
        switch (n) {
            case "Ruby": return 0;
            case "Viktor": return 1;
            case "Grandma Sun": return 2;
            case "Dev": return 1;
            case "Tomas": return 3; // poor Tomas
            default: {
                float r = s.rng.nextFloat();
                return r < 0.36f ? 0 : r < 0.66f ? 1 : r < 0.86f ? 2 : 3;
            }
        }
    }

    private Vec3d laneSpot(int lane, long idx) {
        int col = (int) (idx % 5), row = (int) ((idx / 5) % 7);
        return at(laneX1(lane) + 1.5 + col * 1.75, 1, LANE_Z1 + 1.5 + row * 1.9);
    }

    private int laneAt(Vec3d p) {
        double rx = p.x - origin.getX(), rz = p.z - origin.getZ();
        if (rz < LANE_Z1 - 0.5 || rz > LANE_Z2 + 1.5) return -1;
        for (int l = 0; l < 4; l++) if (rx >= laneX1(l) - 0.2 && rx <= laneX1(l) + 10.2) return l;
        return -1;
    }

    // ---------------------------------------------------------------- tick

    @Override
    public void tick() {
        switch (phase) {
            case PICK -> {
                for (ServerPlayerEntity p : s.activePlayers()) {
                    int l = laneAt(p.getPos());
                    s.hud().putString("info", l < 0 ? "No line chosen" : "Your line: " + SYMBOLS[l]);
                }
                if (t % 10 == 0) s.markHud();
                if (timerTick()) reveal();
            }
            case CARVE -> tickCarve();
            default -> {}
        }
    }

    private void reveal() {
        phase = Phase.INTRO;
        stopTimer();
        s.hud().remove("objective");
        s.hud().remove("info");
        for (ServerPlayerEntity p : s.activePlayers()) {
            int l = laneAt(p.getPos());
            if (l < 0) {
                l = 3; // the guards push stragglers into the last line
                s.say("Guard", Cast.GUARD, "You didn't choose. You get what's left.", 60);
            }
            playerLane.put(p.getUuid(), l);
        }
        // Seat everybody in their lane in rows.
        Map<Integer, Integer> counts = new HashMap<>();
        for (ServerPlayerEntity p : s.activePlayers()) {
            int l = playerLane.get(p.getUuid());
            int k = counts.merge(l, 1, Integer::sum) - 1;
            s.teleport(p, laneSpot(l, k), 0, 20);
        }
        for (ContestantEntity c : s.aliveNpcs()) {
            int l = laneOf.getOrDefault(c, 0);
            int k = counts.merge(l, 1, Integer::sum) - 1;
            Vec3d sp = laneSpot(l, k);
            c.refreshPositionAndAngles(sp.x, sp.y, sp.z, 180, 0);
            c.setHeadYaw(180);
            c.goal = null;
            c.usePath = false;
            c.frozen = true;
        }
        Vec3d lanes = at(W / 2.0, 1, (LANE_Z1 + LANE_Z2) / 2.0);
        int pl = playerLane.values().stream().findFirst().orElse(0);
        Vec3d mine = at(laneX1(pl) + 5, 1, (LANE_Z1 + LANE_Z2) / 2.0);
        Cutscene c = new Cutscene()
                .shot(lanes.add(0, 16, 22), lanes.add(0, 10, 16), lanes, lanes, 110)
                .say("Loudspeaker", Cast.PA, "The second game is Honeycomb.")
                .say("Loudspeaker", Cast.PA, "In each tin is a disc of honeycomb candy with a shape pressed into it.")
                .shot(mine.add(-3, 3, 4), mine.add(-1, 2.2, 2), mine, mine, 150)
                .say("Loudspeaker", Cast.PA, "Using the needle, cut out the shape without breaking it. You have " + CARVE_SECONDS / 60 + " minutes.")
                .say("Loudspeaker", Cast.PA, "If the shape cracks, you will be eliminated.")
                .shot(at(laneX1(3) + 5, 6, LANE_Z2 + 6), at(laneX1(3) + 5, 4, LANE_Z2 + 3), at(laneX1(3) + 5, 1, LANE_Z1 + 5), at(laneX1(3) + 5, 1, LANE_Z1 + 5), 80)
                .say("", Cast.CROWD, "In the fourth line, somebody opens their tin and laughs, once, like a cough. An umbrella.");
        if (pl == 3) c.say("Tomas", Cast.FRIEND, "An umbrella? Are they serious? The handle alone...");
        s.playCutscene(c, this::startCarve);
    }

    private void startCarve() {
        phase = Phase.CARVE;
        carveT = 0;
        carveLen = CARVE_SECONDS * 20;
        startTimer(CARVE_SECONDS);
        s.hud().putString("objective", "Hold the mouse and trace the line with the needle. Slowly.");
        s.markHud();
        ContestantEntity grandma = s.npcNamed("Grandma Sun");
        for (ServerPlayerEntity p : s.activePlayers()) {
            int lane = playerLane.getOrDefault(p.getUuid(), 0);
            boolean hint = grandma != null && grandma.squaredDistanceTo(p) < 8 * 8;
            NbtCompound n = new NbtCompound();
            n.putString("shape", SHAPES[lane]);
            n.putInt("seconds", CARVE_SECONDS);
            n.putBoolean("hint", hint);
            Net.send(p, "honeycomb_open", n);
            if (hint) s.say("Grandma Sun", Cast.ELDER, "Psst. Lick the back of it, dear. The sugar goes soft. Nobody told you that, did they?", 120);
        }
        // NPC fates.
        for (ContestantEntity c : s.aliveNpcs()) {
            int lane = laneOf.getOrDefault(c, 0);
            float skill = c.data != null ? c.data.skill : 0.5f;
            float nerve = c.data != null ? c.data.nerve : 0.5f;
            float crack = CRACK[lane] * (1.35f - skill) * (1.2f - nerve * 0.4f);
            if (c.data != null && c.data.name.equals("Grandma Sun")) crack = 0;   // she licks
            if (c.data != null && c.data.name.equals("Tomas")) crack = 0.05f;    // he copies Grandma (narrowly)
            if (c.data != null && c.data.named() && crack > 0.15f) crack = 0.15f;
            boolean cracks = s.rng.nextFloat() < crack;
            willCrack.put(c, cracks);
            float speed = 0.35f + (1 - skill) * 0.5f + lane * 0.1f + (float) s.rng.nextGaussian() * 0.12f;
            int at = (int) (carveLen * Math.max(0.12f, speed));
            if (!cracks && s.rng.nextFloat() < 0.08f * (lane + 1)) at = carveLen + 100; // too slow: runs out of time
            resolveAt.put(c, at);
            c.setPoseId(3);
        }
    }

    private void tickCarve() {
        carveT++;
        boolean timeUp = timerTick();
        for (ContestantEntity c : new ArrayList<>(s.aliveNpcs())) {
            Integer at = resolveAt.get(c);
            if (at == null || passed.contains(c) || Session.marked(c)) continue;
            if (carveT >= at) {
                if (willCrack.get(c)) {
                    c.setPoseId(0);
                    s.eliminate(c, null, 8 + s.rng.nextInt(12));
                    if (c.data != null && c.data.named()) s.say(c.data.display(), Cast.RIVAL, "No... no no no, it's just a little crack, look—", 50);
                } else {
                    passed.add(c);
                    c.setPoseId(1);
                    c.timer = 40;
                }
            }
        }
        for (ContestantEntity c : passed) if (c.timer > 0 && --c.timer == 0) c.setPoseId(0);
        // Players all finished: the stragglers hurry.
        if (!rushed && !s.activePlayers().isEmpty() && s.activePlayers().stream().allMatch(p -> playersDone.contains(p.getUuid())) && timeLeft > 300) {
            rushed = true;
            timeLeft = 300;
            int base = carveT;
            for (Map.Entry<ContestantEntity, Integer> e : resolveAt.entrySet())
                if (e.getValue() > base) e.setValue(base + 20 + s.rng.nextInt(260));
        }
        if (timeUp) timeOver();
    }

    void playerResult(ServerPlayerEntity p, boolean success) {
        if (phase != Phase.CARVE || playersDone.contains(p.getUuid()) || s.isOut(p)) return;
        playersDone.add(p.getUuid());
        if (success) {
            s.title("PASSED", "Player " + s.playerTag(), 50);
            s.sound(ModSounds.BELL, 0.8f, 1.3f);
            s.hud().putString("objective", "You passed. Don't look at the people who didn't.");
            s.markHud();
        } else {
            s.say("Guard", Cast.GUARD, "Player " + s.playerTag() + ". Your candy is broken.", 50);
            GuardEntity g = s.nearestGuard(p);
            if (g != null) g.execute(p, 18);
            else s.eliminatePlayer(p, "Cracked the honeycomb");
        }
    }

    private void timeOver() {
        phase = Phase.OVER;
        stopTimer();
        s.hud().remove("objective");
        s.markHud();
        s.ui("honeycomb_close", new NbtCompound());
        s.say("Loudspeaker", Cast.PA, "Time is up. Players who have not finished will be eliminated.", 80);
        int i = 0;
        for (ContestantEntity c : s.aliveNpcs()) {
            if (!passed.contains(c) && !Session.marked(c)) { c.setPoseId(0); s.eliminate(c, null, 6 + i * 4); i++; }
        }
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (!playersDone.contains(p.getUuid())) {
                playersDone.add(p.getUuid());
                GuardEntity g = s.nearestGuard(p);
                if (g != null) g.execute(p, 20); else s.eliminatePlayer(p, "Out of time");
            }
        }
        Vec3d lanes = at(W / 2.0, 1, (LANE_Z1 + LANE_Z2) / 2.0);
        Cutscene c = new Cutscene()
                .hold(lanes.add(0, 3, 30), lanes, 80)
                .shot(lanes.add(-20, 18, 24), lanes.add(20, 18, 24), lanes, lanes, 140)
                .say("Loudspeaker", Cast.PA, "Game two is over.")
                .say("", Cast.CROWD, "The candy dust smells like a fairground. Nobody will ever eat it again.")
                .fadeOut(25);
        // Give the executions time to play out before the final shots.
        s.playCutscene(new Cutscene().hold(lanes.add(0, 5, 26), lanes, 70 + i * 4), () -> {
            if (!s.activePlayers().isEmpty()) s.playCutscene(c, this::finish);
        });
    }

    @Override
    public void cleanup() {
        s.ui("honeycomb_close", new NbtCompound());
    }
}
