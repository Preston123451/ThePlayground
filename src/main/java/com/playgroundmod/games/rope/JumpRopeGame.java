package com.playgroundmod.games.rope;

import com.playgroundmod.ModSounds;
import com.playgroundmod.Playground;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.DollEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Props;
import com.playgroundmod.game.Session;
import com.playgroundmod.game.Sessions;
import com.playgroundmod.games.story.Transitions;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Game 11: Jump Rope.
 * <p>A narrow stone bridge runs the length of a cavern over a bottomless chasm, broken by one-block gaps.
 * Half way across, two giant dolls on ledges swing a huge orange rope in a vertical loop across the bridge.
 * Anyone standing in the rope's path when it sweeps past (feet on the stone) is knocked into the dark.
 * The rope speeds up as Miss Pip counts. Get across before the clock runs out; laggards are shot.
 * <p>Geometry (relative to origin): bridge along +Z at x 19..21, walking surface y=1, start platform z -10..4,
 * end platform z 96..110, rope centred on z=45 (the "jump zone" is roughly z 43..47).
 */
public class JumpRopeGame extends Game {
    static final int BX = 20;            // bridge centre column
    static final int START_Z = 4, END_Z = 96, ROPE_Z = 45;
    static final double HAND_H = 9.0, RY = 9.0, RZ = 3.0;   // rope loop: half-height and half-depth
    static final int ROPE_X0 = 6, ROPE_X1 = 34, SEGMENTS = 26;
    static final int[] GAPS = {14, 19, 24, 29, 34, 38, 52, 56, 61, 66, 71, 76, 81, 86};

    public static void commonInit() {
        // Players can shove contestants off the bridge too (a punch sends them sideways).
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient || !(player instanceof ServerPlayerEntity sp) || !(entity instanceof ContestantEntity c)) return ActionResult.PASS;
            Session s = Sessions.of(sp);
            if (s != null && s.step() instanceof JumpRopeGame) {
                Vec3d d = c.getPos().subtract(sp.getPos()).multiply(1, 0, 1);
                if (d.lengthSquared() < 1e-4) d = sp.getRotationVector();
                d = d.normalize();
                double side = c.getX() >= ((JumpRopeGame) s.step()).surfaceX() ? 1 : -1;
                c.addVelocity(d.x * 0.7 + side * 0.5, 0.25, d.z * 0.7);
                c.velocityModified = true;
            }
            return ActionResult.PASS;
        });
    }

    private final List<DisplayEntity.BlockDisplayEntity> rope = new ArrayList<>();
    private double theta = Math.PI * 0.25, prevTheta = theta;
    private double omega = 2 * Math.PI / 80;
    private boolean playing, over;
    private int overT, count, songT;
    private float songPitch = 0.9f;
    private final Set<UUID> safe = new HashSet<>();
    private final Set<ContestantEntity> finished = new HashSet<>();
    private final Set<Entity> falling = new HashSet<>();
    private final Map<ContestantEntity, Integer> fear = new HashMap<>();
    private final Map<ContestantEntity, Integer> lead = new HashMap<>();
    private final Map<ContestantEntity, Integer> shoveCd = new HashMap<>();
    private final Map<Integer, Boolean> gapFail = new HashMap<>();

    @Override public String title() { return "Jump Rope"; }
    @Override public String rules() { return "Cross the broken bridge. Jump the giant rope when it reaches you. Fall, and you're out."; }

    double surfaceX() { return origin.getX() + BX + 0.5; }
    private double surfaceY() { return origin.getY() + 1; }
    private double ropeZ(double th, double f) { return origin.getZ() + ROPE_Z + 0.5 + RZ * f * Math.sin(th); }
    private double ropeY(double th, double f) { return surfaceY() + HAND_H + RY * f * Math.cos(th); }

    @Override
    public int voidY() { return origin.getY() - 10; }

    @Override
    public void begin() {
        build();
        // The holders: two giant dolls on ledges either side of the bridge.
        DollEntity a = s.spawnDoll(at(3.5, 6, ROPE_Z + 0.5), -90);
        DollEntity b = s.spawnDoll(at(36.5, 6, ROPE_Z + 0.5), 90);
        a.setWatching(false);
        b.setWatching(false);
        for (int i = 0; i < SEGMENTS; i++) {
            rope.add(Props.block(s, at(BX, 10, ROPE_Z), Blocks.ORANGE_WOOL.getDefaultState(), 1.25f, 0.4f, 0.4f, 1));
        }
        updateRope();
        // Guards on both platforms.
        s.spawnGuard(at(15.5, 1, -6), 0, 0);
        s.spawnGuard(at(25.5, 1, -6), 0, 1);
        s.spawnGuard(at(15.5, 1, 104), 180, 2);
        s.spawnGuard(at(25.5, 1, 104), 180, 0);

        List<Vec3d> spots = new ArrayList<>();
        int n = s.roster.size() + s.players().size();
        for (int i = 0; i < n; i++) spots.add(at(15.5 + (i % 6) * 2, 1, 1.5 - (i / 6) * 2));
        java.util.Collections.shuffle(spots, new java.util.Random(s.rng.nextLong()));
        Map<UUID, Vec3d> playerSpot = new HashMap<>();
        int k = 0;
        for (ServerPlayerEntity p : s.players()) {
            s.dress(p);
            playerSpot.put(p.getUuid(), spots.get(k));
            s.teleport(p, spots.get(k++), 0, 0);
        }
        final int off = k;
        s.spawnAll(i -> spots.get(off + i), 0);
        for (ContestantEntity c : s.npcs) {
            float nerve = c.data != null ? c.data.nerve : 0.6f;
            if (nerve < 0.42f && s.rng.nextFloat() < 0.75f) fear.put(c, 60 + s.rng.nextInt(nerve < 0.25f ? 3000 : 260));
        }
        s.clearHud();
        hudHeader(11);
        s.hud().putInt("time", 18000);
        s.markHud();

        Vec3d mid = at(BX + 0.5, 1, ROPE_Z);
        Cutscene intro = new Cutscene()
                .shot(at(BX + 0.5, 22, -14), at(BX + 0.5, 14, 10), mid, mid, 150).fadeIn(30)
                .title("GAME 11", title())
                .shot(mid.add(-14, 8, -10), mid.add(-10, 4, -6), mid.add(0, 6, 0), mid.add(0, 3, 0), 130)
                .say("Miss Pip", Cast.PIP, "Jump, jump, over the rope! Count with me, and don't lose hope!")
                .say("Miss Pip", Cast.PIP, "My big sisters will turn it. Faster and faster and faster!")
                .shot(at(BX + 6, 3, 30), at(BX + 3, 2, 36), at(BX + 0.5, 0, 38), mid, 120)
                .say("Loudspeaker", Cast.PA, "Cross the bridge to the far platform. Players struck by the rope will fall.")
                .say("Loudspeaker", Cast.PA, "Players who have not crossed when time runs out will be eliminated.");
        ContestantEntity iris = s.npcNamed("Iris");
        if (iris != null) intro.hold(iris.getPos().add(2, 1.8, 2.5), iris.getPos().add(0, 1.5, 0), 90).lookAt(iris, 1.6)
                .say("Iris", Cast.ELDER, "Don't look down. Look at the rope. Jump when it touches the stone, not when you're scared.");
        s.playCutscene(Transitions.march(s, "GAME 11"), () -> {
            for (ServerPlayerEntity p : s.players()) {
                Vec3d v = playerSpot.getOrDefault(p.getUuid(), at(BX + 0.5, 1, 0));
                s.teleport(p, v, 0, 0);
            }
            s.playCutscene(intro, this::play);
        });
    }

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(-1, -30, -14, 41, 34, 114);
        BlockState[] rock = {Blocks.TUFF.getDefaultState(), Blocks.DEEPSLATE.getDefaultState(), Blocks.COBBLED_DEEPSLATE.getDefaultState(), Blocks.TUFF.getDefaultState()};
        // Cavern walls, ends and ceiling (rough, stalactites).
        for (int z = -14; z <= 114; z++)
            for (int y = -30; y <= 32; y++) {
                a.set(0, y, z, rock[s.rng.nextInt(rock.length)]);
                a.set(40, y, z, rock[s.rng.nextInt(rock.length)]);
                if (s.rng.nextFloat() < 0.25f) a.set(1, y, z, rock[s.rng.nextInt(rock.length)]);
                if (s.rng.nextFloat() < 0.25f) a.set(39, y, z, rock[s.rng.nextInt(rock.length)]);
            }
        for (int x = 0; x <= 40; x++)
            for (int y = -30; y <= 32; y++) {
                a.set(x, y, -14, rock[s.rng.nextInt(rock.length)]);
                a.set(x, y, 114, rock[s.rng.nextInt(rock.length)]);
            }
        a.fill(0, 32, -14, 40, 32, 114, Blocks.DEEPSLATE.getDefaultState());
        for (int i = 0; i < 160; i++) {
            int x = 2 + s.rng.nextInt(37), z = -12 + s.rng.nextInt(125), len = 1 + s.rng.nextInt(6);
            for (int y = 0; y < len; y++) a.set(x, 31 - y, z, Blocks.POINTED_DRIPSTONE.getDefaultState()
                    .with(net.minecraft.block.PointedDripstoneBlock.VERTICAL_DIRECTION, net.minecraft.util.math.Direction.DOWN));
        }
        // Lanterns hung on the walls, pink neon strip lighting the path.
        for (int z = -10; z < 112; z += 8) {
            a.set(1, 14, z, Blocks.SHROOMLIGHT.getDefaultState());
            a.set(39, 14, z, Blocks.SHROOMLIGHT.getDefaultState());
            a.set(1, 4, z + 4, ModBlocks.NEON_PINK.getDefaultState());
            a.set(39, 4, z + 4, ModBlocks.NEON_PINK.getDefaultState());
        }
        for (int x = 4; x < 40; x += 9) for (int z = -8; z < 112; z += 12) a.set(x, 31, z, ModBlocks.CEILING_LIGHT.getDefaultState());
        // Start and end platforms.
        a.fill(12, -2, -12, 28, 0, START_Z, Blocks.POLISHED_DEEPSLATE.getDefaultState());
        a.fill(12, 0, -12, 28, 0, START_Z, ModBlocks.PASTEL_MINT.getDefaultState());
        a.fill(12, -2, END_Z, 28, 0, 112, Blocks.POLISHED_DEEPSLATE.getDefaultState());
        a.fill(12, 0, END_Z, 28, 0, 112, ModBlocks.PASTEL_PINK.getDefaultState());
        a.fill(12, 0, END_Z, 28, 0, END_Z, ModBlocks.COURT_LINE.getDefaultState());
        // The bridge: 3 wide, crumbling edges, gaps.
        for (int z = START_Z; z < END_Z; z++) {
            a.fill(BX - 1, -1, z, BX + 1, -1, z, Blocks.STONE_BRICKS.getDefaultState());
            a.fill(BX - 1, 0, z, BX + 1, 0, z, s.rng.nextFloat() < 0.2f ? Blocks.CRACKED_STONE_BRICKS.getDefaultState() : Blocks.STONE_BRICKS.getDefaultState());
            if (s.rng.nextFloat() < 0.3f) a.set(s.rng.nextBoolean() ? BX - 2 : BX + 2, 0, z, Blocks.MOSSY_STONE_BRICKS.getDefaultState());
        }
        for (int g : GAPS) a.fill(BX - 2, -1, g, BX + 2, 0, g, Blocks.AIR.getDefaultState());
        // Jump zone markings.
        for (int z = ROPE_Z - 2; z <= ROPE_Z + 2; z++) a.fill(BX - 1, 0, z, BX + 1, 0, z, ModBlocks.COURT_SAND.getDefaultState());
        a.fill(BX - 1, 0, ROPE_Z, BX + 1, 0, ROPE_Z, ModBlocks.COURT_LINE.getDefaultState());
        // Ledges and pillars for the rope turners.
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? 3 : 36;
            a.fill(x - 2, -30, ROPE_Z - 2, x + 2, 5, ROPE_Z + 2, Blocks.POLISHED_DEEPSLATE.getDefaultState());
            a.fill(x - 2, 5, ROPE_Z - 2, x + 2, 5, ROPE_Z + 2, ModBlocks.PASTEL_YELLOW.getDefaultState());
        }
    }

    private void play() {
        playing = true;
        startTimer(130);
        songT = 0;
        s.hud().putString("objective", "Cross the bridge. Jump when the rope sweeps the stone under you.");
        s.markHud();
    }

    // ------------------------------------------------------------------ rope

    private void updateRope() {
        for (int i = 0; i < rope.size(); i++) {
            double fx = (i + 0.5) / rope.size();
            double x = origin.getX() + ROPE_X0 + fx * (ROPE_X1 - ROPE_X0);
            double f = Math.sin(Math.PI * fx);
            Props.move(rope.get(i), new Vec3d(x - 0.62, ropeY(theta, f) - 0.2, ropeZ(theta, f) - 0.2), 0);
        }
    }

    private void spinRope() {
        prevTheta = theta;
        theta += omega;
        // Count each pass of the bottom.
        double a0 = MathHelper.floorMod(prevTheta, 2 * Math.PI), a1 = MathHelper.floorMod(theta, 2 * Math.PI);
        if (a0 < Math.PI && a1 >= Math.PI) {
            count++;
            s.hud().putString("info", "Miss Pip counts: " + count);
            s.markHud();
            s.world.playSound(null, at(BX + 0.5, 1, ROPE_Z).x, surfaceY(), at(0, 0, ROPE_Z).z,
                    net.minecraft.sound.SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.HOSTILE, 2.5f, 0.5f);
            s.world.spawnParticles(ParticleTypes.CLOUD, surfaceX(), surfaceY() + 0.1, origin.getZ() + ROPE_Z + 0.5, 8, 1.2, 0.05, 0.3, 0.02);
        }
        updateRope();
    }

    /** Did the rope's bottom sweep through this entity's body this tick? */
    private boolean struck(Entity e) {
        if (Math.abs(e.getX() - surfaceX()) > 3.2) return false;
        double z0 = ropeZ(prevTheta, 1), z1 = ropeZ(theta, 1);
        double ez = e.getZ();
        if (ez < Math.min(z0, z1) - 0.3 || ez > Math.max(z0, z1) + 0.3) return false;
        double frac = Math.abs(z1 - z0) < 1e-6 ? 0.5 : MathHelper.clamp((ez - z0) / (z1 - z0), 0, 1);
        double yc = MathHelper.lerp(frac, ropeY(prevTheta, 1), ropeY(theta, 1));
        double ey = e.getY();
        return yc > ey - 0.12 && yc < ey + e.getHeight();
    }

    /** Ticks until the rope's lower half crosses z at a height that would hit someone standing there (or -1). */
    private int ticksUntilRope(double z, double speed) {
        double th = theta;
        for (int k = 1; k <= 12; k++) {
            double a = th + omega * (k - 1), b = th + omega * k;
            double zz = z + speed * k;
            double z0 = ropeZ(a, 1), z1 = ropeZ(b, 1);
            if (zz >= Math.min(z0, z1) - 0.3 && zz <= Math.max(z0, z1) + 0.3 && Math.cos(b) < 0) {
                double y = ropeY(b, 1);
                if (y < surfaceY() + 1.8) return k;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void cutsceneTick() {
        spinRope();
    }

    @Override
    public void tick() {
        spinRope();
        if (over) { tickOver(); return; }
        if (!playing) return;
        // Speed up over time.
        omega = Math.min(2 * Math.PI / 30, omega * 1.0011);
        if (songT-- <= 0) {
            songPitch = (float) MathHelper.clamp(omega / (2 * Math.PI / 80) * 0.9, 0.9, 2.2);
            s.sound(ModSounds.PIP_SONG, 1.2f, songPitch);
            songT = (int) (90 / songPitch);
        }
        if (timerTick()) { timeUp(); return; }

        double endZ = origin.getZ() + END_Z + 0.5;
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (safe.contains(p.getUuid())) continue;
            if (p.getZ() > endZ && p.getY() >= surfaceY() - 0.5) {
                safe.add(p.getUuid());
                s.title("ACROSS", "", 40);
                s.sound(ModSounds.BELL, 0.8f, 1.4f);
                s.hud().putString("objective", "You made it. Watch the others.");
                s.markHud();
                continue;
            }
            if (struck(p)) {
                knock(p);
                s.sound(ModSounds.STING, 0.6f, 0.7f);
                s.eliminatePlayer(p, "Caught by the rope");
            }
        }
        tickNpcs(endZ);

        boolean npcsLeft = s.aliveNpcs().stream().anyMatch(c -> !finished.contains(c) && !Session.marked(c));
        boolean playersLeft = s.activePlayers().stream().anyMatch(p -> !safe.contains(p.getUuid()));
        if (!npcsLeft && !playersLeft && !s.activePlayers().isEmpty()) endGame();
    }

    private void knock(Entity e) {
        double side = e.getX() >= surfaceX() ? 1 : -1;
        if (Math.abs(e.getX() - surfaceX()) < 0.2) side = s.rng.nextBoolean() ? 1 : -1;
        e.setVelocity(side * 1.1, 0.55, (ropeZ(theta, 1) - ropeZ(prevTheta, 1)) * 0.8);
        e.velocityModified = true;
        falling.add(e);
        s.world.spawnParticles(ParticleTypes.CRIT, e.getX(), e.getY() + 1, e.getZ(), 12, 0.3, 0.4, 0.3, 0.2);
    }

    private void tickNpcs(double endZ) {
        double gx = surfaceX();
        for (ContestantEntity c : new ArrayList<>(s.aliveNpcs())) {
            if (Session.marked(c)) continue;
            // Fell into the chasm.
            if (c.getY() < surfaceY() - 5) {
                c.damage(s.world.getDamageSources().outOfWorld(), 1000f);
                continue;
            }
            if (finished.contains(c)) continue;
            if (falling.contains(c)) { c.goal = null; continue; }
            if (c.getZ() > endZ && c.isOnGround()) {
                finished.add(c);
                c.goal = new Vec3d(origin.getX() + 14 + s.rng.nextInt(13), surfaceY(), origin.getZ() + END_Z + 4 + s.rng.nextInt(8));
                c.goalSpeed = 0.8;
                continue;
            }
            float skill = c.data != null ? c.data.skill : 0.5f;
            float speed = c.data != null ? c.data.speed : 0.5f;
            if (struck(c)) {
                knock(c);
                if (c.data != null && c.data.named()) s.say(c.data.name, Cast.RIVAL, "No— no—!", 30);
                continue;
            }
            // Frozen with fear at the edge of the jump zone.
            Integer f = fear.get(c);
            double zRel = c.getZ() - origin.getZ();
            if (f != null && zRel > ROPE_Z - 8 && zRel < ROPE_Z - 4) {
                if (f > 0) {
                    fear.put(c, f - 1);
                    c.goal = null;
                    c.setPoseId(3);
                    if (f == 40 && c.data != null) s.say(c.data.display(), Cast.CROWD, "I can't... I can't do it...", 40);
                    continue;
                }
                fear.remove(c);
                c.setPoseId(0);
            }
            c.setPoseId(0);
            c.frozen = false;
            if (zRel < START_Z + 0.5 && Math.abs(c.getX() - gx) > 0.7) {
                // Line up with the bridge before stepping onto it.
                c.goal = new Vec3d(gx, surfaceY(), origin.getZ() + START_Z - 0.5);
            } else {
                c.goal = new Vec3d(gx + (c.getId() % 3 - 1) * 0.35, surfaceY(), endZ + 4);
            }
            c.goalSpeed = 1.0 + speed * 0.45;
            if (!c.isOnGround()) continue;
            // Gap ahead? Jump it (the careless sometimes don't).
            int aheadZ = (int) Math.floor(c.getZ() + 0.95) - origin.getZ();
            for (int g : GAPS) {
                if (aheadZ == g) {
                    int key = c.getId() * 131 + g;
                    boolean fail = gapFail.computeIfAbsent(key, kk -> s.rng.nextFloat() < (1 - skill) * 0.12f);
                    if (!fail) c.wantJump = true;
                }
            }
            // Rope timing in the jump zone.
            if (Math.abs(zRel - ROPE_Z - 0.5) < 3.2) {
                int ideal = lead.computeIfAbsent(c, k -> 4 + (int) Math.round(s.rng.nextGaussian() * (1 - skill) * 2.4));
                int tu = ticksUntilRope(c.getZ(), 0.22 + speed * 0.06);
                if (tu > 0 && tu <= ideal) {
                    c.wantJump = true;
                    lead.put(c, 4 + (int) Math.round(s.rng.nextGaussian() * (1 - skill) * 2.4));
                }
            }
            // Bullies shove the slow one in front of them off the bridge.
            if (c.data != null && c.data.aggression > 0.7f) {
                int cd = shoveCd.getOrDefault(c, 0);
                if (cd > 0) { shoveCd.put(c, cd - 1); continue; }
                LivingEntity victim = null;
                for (ContestantEntity o : s.aliveNpcs())
                    if (o != c && !finished.contains(o) && o.getZ() > c.getZ() && o.squaredDistanceTo(c) < 1.8 * 1.8) victim = o;
                for (ServerPlayerEntity p : s.activePlayers())
                    if (!safe.contains(p.getUuid()) && p.getZ() > c.getZ() && p.squaredDistanceTo(c) < 1.8 * 1.8) victim = p;
                if (victim != null && s.rng.nextFloat() < 0.04f) {
                    double side = victim.getX() >= gx ? 1 : -1;
                    c.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                    victim.addVelocity(side * 0.75, 0.2, 0.15);
                    victim.velocityModified = true;
                    shoveCd.put(c, 60);
                    s.say(c.data.display(), Cast.RIVAL, victim instanceof ServerPlayerEntity ? "Move!" : "Out of the way!", 30);
                }
            }
        }
    }

    private void timeUp() {
        playing = false;
        s.say("Loudspeaker", Cast.PA, "Time is up. Players who did not cross are eliminated.", 80);
        int i = 0;
        for (ContestantEntity c : s.aliveNpcs()) {
            if (!finished.contains(c) && !Session.marked(c)) { s.eliminate(c, null, 5 + i * 4); i++; }
        }
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (!safe.contains(p.getUuid())) {
                var g = s.nearestGuard(p);
                if (g != null) g.execute(p, 15); else s.eliminatePlayer(p, "Out of time");
            }
        }
        endGame();
    }

    private void endGame() {
        if (over) return;
        over = true;
        playing = false;
        overT = 0;
        stopTimer();
        s.hud().remove("objective");
        s.markHud();
    }

    private void tickOver() {
        overT++;
        // Anyone still falling dies.
        for (ContestantEntity c : new ArrayList<>(s.aliveNpcs()))
            if (c.getY() < surfaceY() - 5) c.damage(s.world.getDamageSources().outOfWorld(), 1000f);
        if (overT == 70 && !s.activePlayers().isEmpty()) {
            stopSong();
            Vec3d mid = at(BX + 0.5, 1, ROPE_Z);
            Vec3d end = at(BX + 0.5, 1, END_Z + 6);
            Cutscene c = new Cutscene()
                    .shot(mid.add(-10, 12, -20), mid.add(10, 10, 10), mid, end, 140).fadeIn(10)
                    .say("Miss Pip", Cast.PIP, "Ohh, the rope is getting tired. " + count + " jumps! What a lovely number.")
                    .say("Loudspeaker", Cast.PA, "Game 11 is over. One game remains.")
                    .fadeOut(20);
            s.playCutscene(c, this::finish);
        }
    }

    private void stopSong() {
        for (ServerPlayerEntity p : s.players())
            p.networkHandler.sendPacket(new StopSoundS2CPacket(Playground.id("pip_song"), SoundCategory.MASTER));
    }

    @Override
    public void cleanup() {
        stopSong();
        rope.clear();
    }
}
