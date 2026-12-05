package com.playgroundmod.games.sky;

import com.playgroundmod.ModSounds;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Roster;
import com.playgroundmod.game.Session;
import com.playgroundmod.game.Sessions;
import com.playgroundmod.games.story.Transitions;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Game 12: The Sky Court. The last game of the story.
 * <p>Three towers stand above the clouds, each topped by a small round court, joined by narrow bridges.
 * Each round lasts until the bell. If nobody has fallen by then, everybody falls. The contestants form
 * alliances and gang up on whoever looks weakest (usually you). When one opponent is left (Jun, if he made it)
 * it becomes a duel on the smallest court. Punching a contestant shoves them hard.
 */
public class SkyFinalGame extends Game {
    /** Court surface block Y (relative); players stand one above. */
    static final int TOP = 160;
    static final double[][] TOWERS = {{20.5, 20.5, 6.5}, {46.5, 20.5, 5.5}, {33.5, 42.5, 3.5}}; // x, z, radius
    static final int[][] BRIDGES = {{0, 1}, {0, 2}, {1, 2}};
    static final int ROUND_SECONDS = 75, DUEL_SECONDS = 60;

    public static void commonInit() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient || !(player instanceof ServerPlayerEntity sp) || !(entity instanceof ContestantEntity c)) return ActionResult.PASS;
            Session s = Sessions.of(sp);
            if (s != null && s.step() instanceof SkyFinalGame g) g.playerShove(sp, c);
            return ActionResult.PASS;
        });
    }

    private int round;
    private boolean fellThisRound, playing, duel, over;
    private int overT;
    private final Map<ContestantEntity, LivingEntity> targets = new HashMap<>();
    private final Map<ContestantEntity, Integer> retarget = new HashMap<>();
    private final Map<ContestantEntity, Integer> shoveCd = new HashMap<>();
    private final Map<ContestantEntity, Integer> alliance = new HashMap<>();
    private int braceTaunt;

    @Override public String title() { return "The Sky Court"; }
    @Override public String rules() { return "Three towers above the clouds. Every round, someone must fall. If nobody falls, everybody does."; }

    @Override
    public int voidY() { return origin.getY() + TOP - 6; }

    private double topY() { return origin.getY() + TOP + 1; }
    private Vec3d center(int i) { return new Vec3d(origin.getX() + TOWERS[i][0], topY(), origin.getZ() + TOWERS[i][1]); }

    @Override
    public void begin() {
        build();
        List<ServerPlayerEntity> players = s.players();
        Map<ServerPlayerEntity, Vec3d> spots = new HashMap<>();
        for (int i = 0; i < players.size(); i++) spots.put(players.get(i), center(0).add(-2 + i * 1.5, 0, 0));
        for (ServerPlayerEntity p : players) {
            s.dress(p);
            s.teleport(p, spots.get(p), -90, 0);
        }
        List<Roster.Member> ms = new ArrayList<>(s.roster.members);
        for (int i = 0; i < ms.size(); i++) {
            int tw = (i + 1) % 3;
            double r = TOWERS[tw][2] - 1.5;
            double a = s.rng.nextDouble() * Math.PI * 2;
            Vec3d pos = center(tw).add(Math.cos(a) * r * s.rng.nextDouble(), 0, Math.sin(a) * r * s.rng.nextDouble());
            ContestantEntity c = s.spawn(ms.get(i), pos, s.rng.nextFloat() * 360);
            alliance.put(c, "Jun".equals(ms.get(i).name) ? -1 : (i % 2));
            if ("Iris".equals(ms.get(i).name)) alliance.put(c, 7);
        }
        s.clearHud();
        hudHeader(12);
        s.hud().putInt("time", 23300);
        s.markHud();

        Vec3d a = center(0), c3 = center(2);
        Cutscene intro = new Cutscene()
                .shot(a.add(-30, -40, -30), a.add(-18, 6, -18), a.add(0, -30, 0), a, 180).fadeIn(30)
                .title("GAME 12", title())
                .say("The Conductor", Cast.CONDUCTOR, "Every game you have played was a children's game. This one too. The last one always is.")
                .shot(c3.add(14, 6, 10), c3.add(8, 3, 6), c3, a, 160)
                .say("The Conductor", Cast.CONDUCTOR, "Each round ends with the bell. Before it rings, at least one player must fall.")
                .say("The Conductor", Cast.CONDUCTOR, "If nobody falls... everybody falls. Choose quickly. Choose well.");
        ContestantEntity jun = s.npcNamed("Jun");
        if (jun != null) intro.hold(jun.getPos().add(2.5, 1.8, 2.5), jun.getPos().add(0, 1.5, 0), 90).lookAt(jun, 1.6)
                .say("Jun", Cast.RIVAL, "...");
        ContestantEntity iris = s.npcNamed("Iris");
        if (iris != null) intro.hold(iris.getPos().add(-2.5, 1.8, 2), iris.getPos().add(0, 1.5, 0), 100).lookAt(iris, 1.6)
                .say("Iris", Cast.ELDER, "Stay near the middle. They'll come for you first, I've watched them deciding. I'll watch your back.");
        intro.shot(a.add(0, 3, -10), a.add(0, 2, -6), a, a, 50).say("Loudspeaker", Cast.PA, "Round one. Begin.");
        s.playCutscene(Transitions.march(s, "GAME 12"), () -> {
            for (ServerPlayerEntity p : s.players()) s.teleport(p, spots.getOrDefault(p, center(0)), -90, 0);
            s.playCutscene(intro, this::nextRound);
        });
    }

    // ------------------------------------------------------------------ build

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(0, 96, 0, 68, TOP + 8, 66);
        BlockState[] bands = {ModBlocks.PASTEL_LILAC.getDefaultState(), Blocks.QUARTZ_BLOCK.getDefaultState(),
                ModBlocks.PASTEL_PINK.getDefaultState(), Blocks.QUARTZ_BLOCK.getDefaultState()};
        for (int i = 0; i < 3; i++) {
            int cx = (int) Math.floor(TOWERS[i][0]), cz = (int) Math.floor(TOWERS[i][1]);
            double r = TOWERS[i][2];
            // Column, tapering to a point far below the clouds.
            for (int y = 100; y < TOP; y++) {
                double cr = y > TOP - 6 ? r - (TOP - y) * 0.25 : Math.max(1.5, (r - 2.5) * (y - 100) / (TOP - 106.0) + 0.5);
                BlockState b = bands[((TOP - y) / 6) % bands.length];
                a.ring(cx, y, y, cz, cr, b);
                if (y % 12 == 0) a.ring(cx, y, y, cz, cr + 0.6, ModBlocks.GOLD_PANEL.getDefaultState());
            }
            // Court.
            a.disc(cx, TOP, cz, r, ModBlocks.COURT_SAND.getDefaultState());
            a.ring(cx, TOP, TOP, cz, r - 0.5, ModBlocks.COURT_LINE.getDefaultState());
            int k = (int) Math.max(1, r - 3);
            for (int x = -k; x <= k; x++) {
                int z = k - Math.abs(x);
                a.set(cx + x, TOP, cz + z, ModBlocks.COURT_LINE.getDefaultState());
                a.set(cx + x, TOP, cz - z, ModBlocks.COURT_LINE.getDefaultState());
            }
            a.set(cx, TOP, cz, ModBlocks.NEON_PINK.getDefaultState());
            a.ring(cx, TOP - 1, TOP - 1, cz, r, ModBlocks.GOLD_PANEL.getDefaultState());
        }
        // Narrow bridges (2 wide) between the courts.
        for (int[] br : BRIDGES) {
            double x0 = TOWERS[br[0]][0], z0 = TOWERS[br[0]][1], x1 = TOWERS[br[1]][0], z1 = TOWERS[br[1]][1];
            double len = Math.hypot(x1 - x0, z1 - z0);
            for (double d = 0; d <= len; d += 0.4) {
                double x = x0 + (x1 - x0) * d / len, z = z0 + (z1 - z0) * d / len;
                for (double o = -0.7; o <= 0.7; o += 0.7) {
                    double px = x - (z1 - z0) / len * o, pz = z + (x1 - x0) / len * o;
                    int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
                    if (a.get(bx, TOP, bz).isAir()) a.set(bx, TOP, bz, ModBlocks.PASTEL_BLUE.getDefaultState());
                    if (a.get(bx, TOP - 1, bz).isAir()) a.set(bx, TOP - 1, bz, ModBlocks.GOLD_PANEL.getDefaultState());
                }
            }
        }
    }

    // ------------------------------------------------------------------ rounds

    private void nextRound() {
        round++;
        fellThisRound = false;
        playing = true;
        startTimer(duel ? DUEL_SECONDS : ROUND_SECONDS);
        s.hud().putString("info", (duel ? "The duel" : "Round " + round) + " · Someone must fall before the bell.");
        s.hud().putString("objective", "Push your opponents off the courts (punch to shove). Don't go over the edge yourself.");
        s.markHud();
        s.sound(ModSounds.BELL, 1f, 0.8f);
        if (round > 1 && !duel) s.title("ROUND " + round, "", 40);
        targets.clear();
    }

    private void bell() {
        playing = false;
        s.sound(ModSounds.BELL, 1.2f, 0.6f);
        if (fellThisRound) {
            s.say("Loudspeaker", Cast.PA, "Round " + round + " is over. " + (s.roster.size() + s.activePlayers().size()) + " players remain.", 70);
            nextRound();
            return;
        }
        s.say("The Conductor", Cast.CONDUCTOR, "Nobody fell. How sentimental. Then all of you fall.", 80);
        for (ContestantEntity c : new ArrayList<>(s.aliveNpcs())) c.damage(s.world.getDamageSources().outOfWorld(), 1000f);
        for (ServerPlayerEntity p : s.activePlayers()) s.eliminatePlayer(p, "Nobody fell before the bell");
    }

    @Override
    public void tick() {
        if (t % 6 == 0) clouds();
        if (over) { tickOver(); return; }
        if (!playing) return;
        // Falls.
        for (ContestantEntity c : new ArrayList<>(s.aliveNpcs())) {
            if (!Session.marked(c) && c.getY() < topY() - 5) {
                fellThisRound = true;
                if (c.data != null && c.data.named()) s.say(c.data.name, Cast.RIVAL, "—!", 20);
                c.damage(s.world.getDamageSources().outOfWorld(), 1000f);
            }
        }
        if (s.activePlayers().isEmpty()) return;
        List<ContestantEntity> alive = s.aliveNpcs().stream().filter(c -> !Session.marked(c)).toList();
        if (alive.isEmpty()) { victory(); return; }
        if (alive.size() == 1 && !duel) { startDuel(alive.get(0)); return; }
        if (timerTick()) { bell(); return; }
        for (ContestantEntity c : alive) think(c, alive);
    }

    @Override
    public boolean onPlayerEliminated(ServerPlayerEntity player, String reason) {
        fellThisRound = true;
        return false;
    }

    private void clouds() {
        for (ServerPlayerEntity p : s.players()) {
            for (int i = 0; i < 6; i++) {
                double x = p.getX() + s.rng.nextGaussian() * 30, z = p.getZ() + s.rng.nextGaussian() * 30;
                double y = topY() - 12 - s.rng.nextDouble() * 10;
                s.world.spawnParticles(p, ParticleTypes.CLOUD, true, x, y, z, 6, 2.5, 0.5, 2.5, 0.01);
            }
            if (s.rng.nextFloat() < 0.3f)
                s.world.spawnParticles(p, ParticleTypes.WHITE_ASH, true, p.getX(), p.getY() + 4, p.getZ(), 20, 10, 4, 10, 0.02);
        }
    }

    // ------------------------------------------------------------------ AI

    private int towerOf(Entity e) {
        for (int i = 0; i < 3; i++) {
            Vec3d c = center(i);
            double dx = e.getX() - c.x, dz = e.getZ() - c.z;
            if (dx * dx + dz * dz <= (TOWERS[i][2] + 0.3) * (TOWERS[i][2] + 0.3)) return i;
        }
        return -1;
    }

    private int nearestTower(Entity e) {
        int best = 0;
        double bd = Double.MAX_VALUE;
        for (int i = 0; i < 3; i++) {
            double d = e.getPos().squaredDistanceTo(center(i));
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }

    private List<LivingEntity> participants(List<ContestantEntity> alive) {
        List<LivingEntity> l = new ArrayList<>(alive);
        l.addAll(s.activePlayers());
        return l;
    }

    private LivingEntity pickTarget(ContestantEntity c, List<ContestantEntity> alive) {
        int mine = alliance.getOrDefault(c, -1);
        boolean iris = mine == 7;
        List<LivingEntity> cands = participants(alive);
        cands.remove(c);
        double total = 0;
        double[] w = new double[cands.size()];
        for (int i = 0; i < cands.size(); i++) {
            LivingEntity e = cands.get(i);
            double wt;
            if (e instanceof ServerPlayerEntity) {
                wt = iris ? 0 : 2.4;
            } else {
                ContestantEntity o = (ContestantEntity) e;
                int theirs = alliance.getOrDefault(o, -1);
                wt = 1.0 + (o.data != null ? 1 - o.data.strength : 0.5);
                if (mine >= 0 && theirs == mine) wt *= 0.12;
                if (iris && targets.get(o) instanceof ServerPlayerEntity) wt *= 4; // Iris goes for whoever's after you
            }
            wt /= 1 + c.squaredDistanceTo(e) / 200.0;
            w[i] = wt;
            total += wt;
        }
        if (total <= 0) return cands.isEmpty() ? null : cands.get(s.rng.nextInt(cands.size()));
        double r = s.rng.nextDouble() * total;
        for (int i = 0; i < cands.size(); i++) { r -= w[i]; if (r <= 0) return cands.get(i); }
        return cands.get(cands.size() - 1);
    }

    private void think(ContestantEntity c, List<ContestantEntity> alive) {
        float skill = c.data != null ? c.data.skill : 0.5f;
        float strength = c.data != null ? c.data.strength : 0.5f;
        float speed = c.data != null ? c.data.speed : 0.5f;
        LivingEntity tgt = targets.get(c);
        int rt = retarget.getOrDefault(c, 0) - 1;
        if (tgt == null || !tgt.isAlive() || (tgt instanceof ServerPlayerEntity sp && s.isOut(sp)) || tgt.isSpectator() || rt <= 0) {
            LivingEntity old = tgt;
            tgt = pickTarget(c, alive);
            targets.put(c, tgt);
            rt = 140 + s.rng.nextInt(120);
            if (tgt instanceof ServerPlayerEntity && old != tgt && c.data != null && c.data.named() && s.rng.nextFloat() < 0.5f)
                s.say(c.data.name, Cast.RIVAL, s.rng.nextBoolean() ? "Nothing personal." : "It's you or me.", 40);
        }
        retarget.put(c, rt);
        if (tgt == null) { c.goal = null; return; }

        int myT = towerOf(c);
        // Too close to the edge: step back to safety first (good players do this).
        if (myT >= 0) {
            Vec3d ctr = center(myT);
            double dist = Math.hypot(c.getX() - ctr.x, c.getZ() - ctr.z);
            if (dist > TOWERS[myT][2] - 1.0 && s.rng.nextFloat() < skill * 0.5f && !c.getPos().isInRange(tgt.getPos(), 1.6)) {
                c.goal = ctr;
                c.goalSpeed = 1.2;
                return;
            }
        }
        int theirT = towerOf(tgt);
        Vec3d goal;
        if (myT >= 0 && theirT == myT) {
            goal = clampToCourt(tgt.getPos(), myT);
        } else if (myT >= 0) {
            int dest = theirT >= 0 ? theirT : nearestTower(tgt);
            if (dest == myT) goal = clampToCourt(tgt.getPos(), myT);
            else {
                Vec3d ci = center(myT), cj = center(dest);
                Vec3d dir = cj.subtract(ci).normalize();
                Vec3d entrance = ci.add(dir.multiply(TOWERS[myT][2] - 0.6));
                goal = c.getPos().squaredDistanceTo(entrance) > 0.8 ? entrance : cj;
            }
        } else {
            // On a bridge: head for the target's court (or straight at them if they're on the bridge too).
            int dest = theirT >= 0 ? theirT : nearestTower(tgt);
            goal = theirT < 0 && c.squaredDistanceTo(tgt) < 25 ? tgt.getPos() : center(dest);
        }
        c.goal = goal;
        c.goalSpeed = 1.1 + speed * 0.4;
        c.lookTarget = tgt;

        int cd = shoveCd.getOrDefault(c, 0);
        if (cd > 0) { shoveCd.put(c, cd - 1); return; }
        if (c.squaredDistanceTo(tgt) < 1.8 * 1.8 && Math.abs(c.getY() - tgt.getY()) < 1.2) {
            boolean jun = c.data != null && "Jun".equals(c.data.name);
            double str = 0.7 + strength * 0.55 + (jun ? 0.25 : 0) + (duel ? 0.1 : 0);
            Vec3d away = tgt.getPos().subtract(c.getPos()).multiply(1, 0, 1);
            if (away.lengthSquared() < 1e-4) away = c.getRotationVector().multiply(1, 0, 1);
            away = away.normalize();
            int tt = towerOf(tgt);
            if (tt >= 0) {
                Vec3d out = tgt.getPos().subtract(center(tt)).multiply(1, 0, 1);
                if (out.lengthSquared() > 1e-3) away = away.add(out.normalize().multiply(0.6 + skill * 0.4)).normalize();
            }
            c.swingHand(Hand.MAIN_HAND);
            tgt.addVelocity(away.x * str, 0.22 + 0.1 * str, away.z * str);
            tgt.velocityModified = true;
            s.world.spawnParticles(ParticleTypes.SWEEP_ATTACK, tgt.getX(), tgt.getY() + 1, tgt.getZ(), 1, 0, 0, 0, 0);
            s.world.playSound(null, tgt.getX(), tgt.getY(), tgt.getZ(), net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK,
                    net.minecraft.sound.SoundCategory.HOSTILE, 1f, 0.9f);
            shoveCd.put(c, (jun ? 12 : 18) + (int) ((1 - skill) * 22));
        }
    }

    private Vec3d clampToCourt(Vec3d p, int tower) {
        Vec3d ctr = center(tower);
        Vec3d d = p.subtract(ctr).multiply(1, 0, 1);
        double max = TOWERS[tower][2] - 0.6;
        if (d.length() > max) d = d.normalize().multiply(max);
        return ctr.add(d);
    }

    /** A player punch shoves the contestant hard (Jun sometimes braces). */
    void playerShove(ServerPlayerEntity p, ContestantEntity c) {
        if (!playing || s.isOut(p)) return;
        Vec3d d = c.getPos().subtract(p.getPos()).multiply(1, 0, 1);
        if (d.lengthSquared() < 1e-4) d = p.getRotationVector().multiply(1, 0, 1);
        d = d.normalize();
        double str = 1.05;
        boolean jun = c.data != null && "Jun".equals(c.data.name);
        float brace = c.data != null ? c.data.strength * 0.35f : 0.15f;
        if (s.rng.nextFloat() < brace) {
            str = 0.3;
            if (jun && braceTaunt-- <= 0) { s.say("Jun", Cast.RIVAL, "...", 20); braceTaunt = 3; }
        }
        c.addVelocity(d.x * str, 0.25, d.z * str);
        c.velocityModified = true;
        // Getting hit makes them come for you.
        targets.put(c, p);
    }

    // ------------------------------------------------------------------ duel & ending

    private void startDuel(ContestantEntity last) {
        playing = false;
        stopTimer();
        duel = true;
        Vec3d c3 = center(2);
        ServerPlayerEntity p = s.activePlayers().get(0);
        String name = last.data != null ? last.data.display() : "your opponent";
        boolean jun = last.data != null && "Jun".equals(last.data.name);
        Cutscene c = new Cutscene()
                .hold(c3.add(6, 4, 6), c3, 40).fadeIn(10)
                .during(0, () -> {
                    last.refreshPositionAndAngles(c3.x + 1.6, c3.y, c3.z, 90, 0);
                    last.setVelocity(Vec3d.ZERO);
                    last.goal = null;
                    for (ServerPlayerEntity pl : s.activePlayers()) s.teleport(pl, c3.add(-1.6, 0, 0), -90, 0);
                })
                .say("The Conductor", Cast.CONDUCTOR, "Two players. One court. The smallest one, I'm afraid.")
                .hold(c3.add(0, 2.2, 5), c3.add(0, 1.4, 0), 120).lookAt(last, 1.6)
                .say(jun ? "Jun" : name, Cast.RIVAL, jun ? "You talk too much. Everyone here talked too much." : "Only one of us goes home.")
                .shot(c3.add(-8, 6, -8), c3.add(-5, 3, -5), c3, c3, 60)
                .say("Loudspeaker", Cast.PA, "Final round. Begin.");
        s.playCutscene(c, () -> {
            round = 0;
            nextRound();
            targets.put(last, p);
        });
    }

    private void victory() {
        if (over) return;
        over = true;
        playing = false;
        overT = 0;
        stopTimer();
        // Nobody left on the roster: the player is the last one standing.
        for (Roster.Member m : new ArrayList<>(s.roster.members)) s.eliminateQuietly(m);
        s.hud().remove("objective");
        s.hud().remove("info");
        s.markHud();
    }

    private void tickOver() {
        overT++;
        if (overT != 30) return;
        Vec3d a = center(0);
        ServerPlayerEntity p = s.activePlayers().isEmpty() ? null : s.activePlayers().get(0);
        Vec3d pp = p != null ? p.getPos() : a;
        StaffEntity host = s.spawnStaff(StaffEntity.CONDUCTOR, a.add(0, 0, 3), 180);
        for (ServerPlayerEntity pl : s.activePlayers()) s.teleport(pl, a.add(0, 0, -1.5), 0, 0);
        Cutscene c = new Cutscene()
                .hold(pp.add(-5, 3, -5), pp, 60).fadeIn(10)
                .say("", Cast.CROWD, "The wind. Nobody else. Just the wind.")
                .hold(a.add(4, 2.2, 0.5), a.add(0, 1.6, 2), 200).lookAt(host, 1.7)
                .say("The Conductor", Cast.CONDUCTOR, "*slow, deliberate applause*")
                .say("The Conductor", Cast.CONDUCTOR, "Player " + s.playerTag() + ". The last player. In all the years, so very few.")
                .during(40, () -> s.sound(ModSounds.COIN_RAIN, 1f, 1f))
                .during(40, () -> s.world.spawnParticles(ParticleTypes.WAX_ON, a.x, a.y + 8, a.z, 200, 4, 3, 4, 0.05))
                .shot(a.add(-20, 10, -20), a.add(-26, 24, -26), a, a, 160)
                .title("WINNER", String.format("Prize: %,d", s.pot + s.flags.getLong("won_s1")))
                .fadeOut(30);
        s.playCutscene(c, this::finish);
    }

    @Override
    public void cleanup() {
        targets.clear();
    }
}
