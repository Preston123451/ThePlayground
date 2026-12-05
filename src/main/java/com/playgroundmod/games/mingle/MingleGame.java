package com.playgroundmod.games.mingle;

import com.playgroundmod.ModSounds;
import com.playgroundmod.Playground;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Props;
import com.playgroundmod.game.Session;
import com.playgroundmod.games.story.Transitions;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.network.packet.s2c.play.StopSoundS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Game 9: Mingle. A round carnival hall with a spinning carousel in the middle and twenty numbered doors
 * in the wall. While the waltz plays everyone rides the carousel. When it stops, a number is called:
 * get into a room with exactly that many people before the doors slam. Wrong count, or no room: eliminated.
 * <p>The NPCs sprint, claim rooms, lock themselves in the moment the count is right, and throw out
 * whoever makes it one too many. That includes you. Sneak inside a room to slam its door yourself.
 */
public class MingleGame extends Game {
    public static void commonInit() {}

    static final int ROOMS = 20;
    static final double R_WALL = 26, R_ROOM = 29.5, R_DOOR_FRONT = 24.4, CAROUSEL = 10;
    static final int CX = 34, CZ = 34;

    private enum Phase { INTRO, MUSIC, CALL, RESOLVE, DONE }
    private Phase phase = Phase.INTRO;
    private int phaseT, phaseLen;
    private int round;
    private int number;
    private int startPeople;
    private final List<List<BlockPos>> doorCells = new ArrayList<>();
    private final boolean[] slammed = new boolean[ROOMS];
    private final int[] ejectCooldown = new int[ROOMS];
    private final int[] fullFor = new int[ROOMS];
    private final Map<ContestantEntity, Integer> target = new HashMap<>();
    private final Map<ContestantEntity, Integer> reaction = new HashMap<>();
    private final Map<ContestantEntity, Integer> rejected = new HashMap<>();
    private final List<DisplayEntity.BlockDisplayEntity> canopy = new ArrayList<>();
    private final List<DisplayEntity.BlockDisplayEntity> horses = new ArrayList<>();
    private float spin;
    private boolean maeHelped;
    private final ExecutionQueue exec = new ExecutionQueue();

    @Override public String title() { return "Mingle"; }
    @Override public String rules() { return "When the music stops, get into a room with exactly the number called."; }

    Vec3d center() { return at(CX + 0.5, 1, CZ + 0.5); }

    Vec3d dir(int i) {
        double a = i * Math.PI * 2 / ROOMS;
        return new Vec3d(Math.cos(a), 0, Math.sin(a));
    }

    Vec3d roomCenter(int i) {
        Vec3d d = dir(i);
        return center().add(d.x * R_ROOM, 0, d.z * R_ROOM);
    }

    Vec3d doorFront(int i) {
        Vec3d d = dir(i);
        return center().add(d.x * R_DOOR_FRONT, 0, d.z * R_DOOR_FRONT);
    }

    /** Which room an entity is in, or -1 for the hall. */
    int roomOf(Vec3d p) {
        double dx = p.x - (origin.getX() + CX + 0.5), dz = p.z - (origin.getZ() + CZ + 0.5);
        if (Math.sqrt(dx * dx + dz * dz) < R_WALL + 0.4) return -1;
        double a = Math.atan2(dz, dx);
        return Math.floorMod((int) Math.round(a / (Math.PI * 2 / ROOMS)), ROOMS);
    }

    @Override
    public void begin() {
        build();
        Vec3d c = center();
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + 0.26;
            Vec3d p = c.add(Math.cos(a) * 21, 0, Math.sin(a) * 21);
            float yaw = (float) (MathHelper.atan2(c.z - p.z, c.x - p.x) * MathHelper.DEGREES_PER_RADIAN) - 90;
            s.spawnGuard(p, yaw, i == 0 ? 2 : i % 2);
        }
        buildCarousel();
        List<Vec3d> spots = new ArrayList<>();
        int total = s.roster.size() + s.players().size();
        for (int i = 0; i < total; i++) {
            double a = s.rng.nextDouble() * Math.PI * 2, r = 2 + s.rng.nextDouble() * 7;
            spots.add(c.add(Math.cos(a) * r, 0, Math.sin(a) * r));
        }
        int k = 0;
        for (ServerPlayerEntity p : s.players()) s.dress(p);
        List<ServerPlayerEntity> pl = s.players();
        int off = pl.size();
        s.spawnAll(i -> spots.get(off + i), 0);
        for (ContestantEntity n : s.npcs) n.usePath = false;
        startPeople = total;
        closeAllDoors();
        s.clearHud();
        hudHeader(9);
        s.hud().putInt("time", 15000);
        s.markHud();

        Cutscene intro = new Cutscene()
                .shot(c.add(-30, 16, -30), c.add(-18, 11, -24), c, c.add(0, 2, 0), 140).fadeIn(30)
                .title("GAME 9", title())
                .shot(c.add(0, 9, 14), c.add(10, 9, 8), c, c, 150)
                .say("Loudspeaker", Cast.PA, "When the music plays, ride the carousel. When it stops, a number will be called.")
                .say("Loudspeaker", Cast.PA, "Enter a room with exactly that many players before the doors close. Anyone else will be eliminated.")
                .during(20, () -> spin = 0.03f)
                .during(149, () -> spin = 0);
        ContestantEntity mae = s.npcNamed("Mae");
        if (mae != null) intro.hold(mae.getPos().add(2, 1.8, 2.2), mae.getPos().add(0, 1.4, 0), 110).lookAt(mae, 1.5)
                .say("Mae", Cast.ELDER, "Whatever number they call, stay close to me. I'm not losing anyone else today. Not today.");
        ContestantEntity lucky = s.npcNamed("Lucky");
        if (lucky != null) intro.hold(lucky.getPos().add(-2, 1.8, 2.2), lucky.getPos().add(0, 1.4, 0), 90).lookAt(lucky, 1.5)
                .say("Lucky", Cast.RIVAL, "It's musical chairs, people. Musical chairs with doors. I'm great at this.");
        Cutscene march = Transitions.march(s, "GAME 9");
        s.playCutscene(march, () -> {
            int j = 0;
            for (ServerPlayerEntity p : s.players()) s.teleport(p, spots.get(j++), 0, 0);
            s.playCutscene(intro, this::nextRound);
        });
    }

    // ------------------------------------------------------------------ build

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(CX - 36, -1, CZ - 36, CX + 36, 18, CZ + 36);
        BlockState[] floorCols = {ModBlocks.PASTEL_PINK.getDefaultState(), ModBlocks.PASTEL_YELLOW.getDefaultState()};
        BlockState[] wallCols = {ModBlocks.PASTEL_PINK.getDefaultState(), ModBlocks.PASTEL_LILAC.getDefaultState()};
        for (int x = -34; x <= 34; x++)
            for (int z = -34; z <= 34; z++) {
                double d = Math.sqrt(x * x + z * z);
                double ang = Math.atan2(z, x);
                int sector = Math.floorMod((int) Math.floor(ang / (Math.PI * 2 / 24)), 24);
                if (d <= R_WALL - 0.5) {
                    BlockState f = d <= CAROUSEL - 0.5 ? (d > CAROUSEL - 1.5 ? ModBlocks.GOLD_PANEL.getDefaultState() : ModBlocks.PASTEL_MINT.getDefaultState())
                            : floorCols[sector % 2];
                    a.set(CX + x, 0, CZ + z, f);
                    a.set(CX + x, 14, CZ + z, (x % 6 == 0 && z % 6 == 0) ? ModBlocks.CEILING_LIGHT.getDefaultState() : ModBlocks.PASTEL_BLUE.getDefaultState());
                } else if (d <= R_WALL + 0.5) {
                    for (int y = 0; y <= 14; y++)
                        a.set(CX + x, y, CZ + z, y == 11 ? ModBlocks.NEON_PINK.getDefaultState() : y == 12 ? ModBlocks.GOLD_PANEL.getDefaultState() : wallCols[sector % 2]);
                } else if (d <= 33) {
                    for (int y = 0; y <= 5; y++) a.set(CX + x, y, CZ + z, ModBlocks.PASTEL_LILAC.getDefaultState());
                }
            }
        // Carousel pole.
        a.fill(CX, 1, CZ, CX, 13, CZ, ModBlocks.GOLD_PANEL.getDefaultState());
        doorCells.clear();
        for (int i = 0; i < ROOMS; i++) {
            Vec3d rc = roomCenter(i).subtract(Vec3d.of(origin));
            int cx = MathHelper.floor(rc.x), cz = MathHelper.floor(rc.z);
            a.fill(cx - 1, 1, cz - 1, cx + 1, 3, cz + 1, Blocks.AIR.getDefaultState());
            a.fill(cx - 1, 0, cz - 1, cx + 1, 0, cz + 1, ModBlocks.DORM_TILE.getDefaultState());
            a.set(cx, 4, cz, ModBlocks.CEILING_LIGHT.getDefaultState());
            Vec3d d = dir(i);
            Vec3d perp = new Vec3d(-d.z, 0, d.x);
            List<BlockPos> cells = new ArrayList<>();
            for (double r = R_WALL - 1.2; r <= R_ROOM - 0.8; r += 0.25) {
                for (double o : new double[]{-0.55, 0.55}) {
                    double px = CX + 0.5 + d.x * r + perp.x * o, pz = CZ + 0.5 + d.z * r + perp.z * o;
                    int bx = MathHelper.floor(px), bz = MathHelper.floor(pz);
                    double cd = Math.sqrt(Math.pow(bx + 0.5 - (CX + 0.5), 2) + Math.pow(bz + 0.5 - (CZ + 0.5), 2));
                    if (cd < R_WALL - 0.5) continue;
                    a.fill(bx, 1, bz, bx, 2, bz, Blocks.AIR.getDefaultState());
                    a.set(bx, 0, bz, ModBlocks.DORM_TILE.getDefaultState());
                    if (cd <= R_WALL + 0.6) {
                        BlockPos bp = origin.add(bx, 0, bz);
                        if (!cells.contains(bp)) cells.add(bp);
                    }
                }
            }
            doorCells.add(cells);
            Vec3d sign = center().add(d.x * (R_WALL - 0.9), 2.7, d.z * (R_WALL - 0.9));
            Props.text(s, sign, Text.literal(String.format("%02d", i + 1)).formatted(Formatting.BOLD, Formatting.WHITE), 1.6f, 0xC0D0306A);
        }
    }

    private void buildCarousel() {
        canopy.clear();
        horses.clear();
        BlockState[] cols = {ModBlocks.PASTEL_PINK.getDefaultState(), Blocks.WHITE_CONCRETE.getDefaultState(), ModBlocks.PASTEL_YELLOW.getDefaultState(), ModBlocks.PASTEL_MINT.getDefaultState()};
        for (int i = 0; i < 16; i++) canopy.add(Props.block(s, center(), cols[i % 2], 2.2f, 0.6f, 2.2f, 2));
        for (int i = 0; i < 10; i++) horses.add(Props.block(s, center(), cols[2 + i % 2], 0.5f, 0.9f, 1.3f, 2));
        placeCarousel();
    }

    private void placeCarousel() {
        Vec3d c = center();
        for (int i = 0; i < canopy.size(); i++) {
            double a = rot + i * Math.PI * 2 / canopy.size();
            Props.move(canopy.get(i), c.add(Math.cos(a) * 8.5 - 1.1, 9.5 + (i % 2) * 0.3, Math.sin(a) * 8.5 - 1.1), 0);
        }
        for (int i = 0; i < horses.size(); i++) {
            double a = rot + i * Math.PI * 2 / horses.size();
            double bob = Math.sin(rot * 6 + i) * 0.5;
            Props.move(horses.get(i), c.add(Math.cos(a) * 6.5 - 0.25, 0.6 + bob + 0.5, Math.sin(a) * 6.5 - 0.65), 0);
        }
    }

    private double rot;

    @Override
    public void cutsceneTick() {
        exec.tick(s);
        rot += spin;
        if (spin > 0 && s.world.getTime() % 2 == 0) placeCarousel();
    }

    // ------------------------------------------------------------------ doors

    private void setDoor(int i, boolean closed) {
        slammed[i] = closed;
        BlockState st = closed ? ModBlocks.FACILITY_DOOR.getDefaultState() : Blocks.AIR.getDefaultState();
        for (BlockPos b : doorCells.get(i)) {
            s.world.setBlockState(b.up(), st, 2);
            s.world.setBlockState(b.up(2), st, 2);
        }
    }

    private void slam(int i) {
        if (slammed[i]) return;
        setDoor(i, true);
        BlockPos b = doorCells.get(i).isEmpty() ? BlockPos.ofFloored(doorFront(i)) : doorCells.get(i).get(0);
        s.world.playSound(null, b, SoundEvents.BLOCK_IRON_DOOR_CLOSE, SoundCategory.BLOCKS, 2f, 0.6f);
    }

    private void closeAllDoors() { for (int i = 0; i < ROOMS; i++) setDoor(i, true); }

    private void openAllDoors() {
        for (int i = 0; i < ROOMS; i++) setDoor(i, false);
        s.world.playSound(null, BlockPos.ofFloored(center()), SoundEvents.BLOCK_IRON_DOOR_OPEN, SoundCategory.BLOCKS, 3f, 0.7f);
    }

    // ------------------------------------------------------------------ flow

    private int people() { return s.roster.size() + s.activePlayers().size(); }

    private void nextRound() {
        round++;
        int p = people();
        int goalPeople = Math.max(3, (int) Math.round(startPeople * 0.66));
        if (round > 1 && (p <= goalPeople || round > 5 || p <= 3)) { endGame(); return; }
        phase = Phase.MUSIC;
        phaseT = 0;
        phaseLen = 160 + s.rng.nextInt(120);
        spin = 0.035f;
        closeAllDoors();
        s.sound(ModSounds.WALTZ, 1.2f, 1f);
        s.hud().putString("objective", "Ride the carousel. Listen for the number.");
        s.hud().putString("info", "Round " + round);
        s.hud().remove("timer");
        s.markHud();
        target.clear();
        rejected.clear();
        for (ContestantEntity c : s.aliveNpcs()) {
            c.resetDirectives();
            c.goalSpeed = 0.7;
        }
    }

    @Override
    public void tick() {
        exec.tick(s);
        phaseT++;
        rot += spin;
        if (spin > 0 && t % 2 == 0) placeCarousel();
        switch (phase) {
            case MUSIC -> tickMusic();
            case CALL -> tickCall();
            case RESOLVE -> tickResolve();
            default -> {}
        }
    }

    private void tickMusic() {
        Vec3d c = center();
        // The floor turns: everyone near the middle gets carried round.
        List<Entity> riders = new ArrayList<>(s.aliveNpcs());
        riders.addAll(s.activePlayers());
        for (Entity e : riders) {
            double dx = e.getX() - c.x, dz = e.getZ() - c.z;
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d < CAROUSEL && d > 0.5) {
                e.addVelocity(-dz / d * 0.035, 0, dx / d * 0.035);
                e.velocityModified = true;
            }
        }
        for (ContestantEntity n : s.aliveNpcs()) {
            if (n.goal == null || n.timer-- <= 0) {
                double a = s.rng.nextDouble() * Math.PI * 2, r = 1.5 + s.rng.nextDouble() * 7.5;
                n.goal = c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                n.timer = 30 + s.rng.nextInt(40);
                n.goalSpeed = 0.7;
            }
        }
        if (phaseLen - phaseT == 40) s.say("Loudspeaker", Cast.PA, "...", 20);
        if (phaseT >= phaseLen) call();
    }

    private void call() {
        int p = people();
        List<Integer> options = new ArrayList<>();
        for (int n = 2; n <= 6; n++) if (n * ROOMS >= p && n < p) options.add(n);
        if (options.isEmpty()) options.add(Math.max(2, Math.min(6, p - 1)));
        // Prefer a number that doesn't divide evenly: somebody is always left over.
        List<Integer> cruel = options.stream().filter(n -> p % n != 0).toList();
        number = pickFrom(cruel.isEmpty() ? options : cruel);
        phase = Phase.CALL;
        phaseT = 0;
        spin = 0;
        for (ServerPlayerEntity pl : s.players())
            pl.networkHandler.sendPacket(new StopSoundS2CPacket(Playground.id("waltz"), SoundCategory.MASTER));
        s.sound(ModSounds.BELL, 1.2f, 1.3f);
        s.title(String.valueOf(number), number == 2 ? "Pairs!" : "Groups of " + number + "!", 50);
        s.say("Loudspeaker", Cast.PA, "...  " + number + "!  " + number + "!  " + number + "!", 50);
        s.hud().putString("objective", "Get into a room with EXACTLY " + number + " people. Sneak inside a room to slam its door.");
        s.hud().putString("info", "Round " + round + " · Groups of " + number);
        s.markHud();
        openAllDoors();
        for (int i = 0; i < ROOMS; i++) { fullFor[i] = 0; ejectCooldown[i] = 0; }
        reaction.clear();
        for (ContestantEntity c : s.aliveNpcs()) {
            float skill = c.data != null ? c.data.skill : 0.5f;
            reaction.put(c, (int) ((1 - skill) * 40 + s.rng.nextInt(12)));
            c.goal = null;
        }
        startTimer(30);
    }

    private int pickFrom(List<Integer> l) { return l.get(s.rng.nextInt(l.size())); }

    private int[] counts() {
        int[] cnt = new int[ROOMS];
        for (ContestantEntity c : s.aliveNpcs()) {
            if (Session.marked(c)) continue;
            int r = roomOf(c.getPos());
            if (r >= 0) cnt[r]++;
        }
        for (ServerPlayerEntity p : s.activePlayers()) {
            int r = roomOf(p.getPos());
            if (r >= 0) cnt[r]++;
        }
        return cnt;
    }

    private void tickCall() {
        int[] cnt = counts();
        // Players slam doors by sneaking inside a room.
        for (ServerPlayerEntity p : s.activePlayers()) {
            int r = roomOf(p.getPos());
            if (r >= 0 && p.isSneaking() && !slammed[r]) {
                slam(r);
                s.say("", Cast.YOU, "You haul the door shut.", 30);
            }
        }
        if (t % 5 == 0) planNpcs(cnt);
        for (int i = 0; i < ROOMS; i++) {
            if (ejectCooldown[i] > 0) ejectCooldown[i]--;
            if (slammed[i]) continue;
            if (cnt[i] == number) {
                // Exactly right: somebody inside slams the door within a second.
                if (++fullFor[i] > 14 && hasNpcInside(i)) slam(i);
            } else fullFor[i] = 0;
            if (cnt[i] > number && ejectCooldown[i] == 0) eject(i);
        }
        if (timerTick()) resolve();
    }

    private boolean hasNpcInside(int room) {
        for (ContestantEntity c : s.aliveNpcs()) if (!Session.marked(c) && roomOf(c.getPos()) == room) return true;
        return false;
    }

    private void eject(int room) {
        ejectCooldown[room] = 12;
        List<ContestantEntity> inside = new ArrayList<>();
        for (ContestantEntity c : s.aliveNpcs()) if (!Session.marked(c) && roomOf(c.getPos()) == room) inside.add(c);
        ServerPlayerEntity player = null;
        for (ServerPlayerEntity p : s.activePlayers()) if (roomOf(p.getPos()) == room) player = p;
        float meanest = 0;
        ContestantEntity bully = null;
        for (ContestantEntity c : inside) if (c.data != null && c.data.aggression > meanest) { meanest = c.data.aggression; bully = c; }
        if (player != null && bully != null && meanest > 0.3f && !(bully.data.name.equals("Mae"))) {
            Vec3d out = doorFront(room).subtract(dir(room).multiply(1.5));
            bully.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            s.teleport(player, out, player.getYaw(), player.getPitch());
            Vec3d push = dir(room).multiply(-0.9);
            player.addVelocity(push.x, 0.25, push.z);
            player.velocityModified = true;
            s.say(bully.data.display(), Cast.RIVAL, s.rng.nextBoolean() ? "Full! Get OUT!" : "Not you. Out.", 40);
            return;
        }
        if (inside.isEmpty()) return;
        // Weakest one gets thrown out.
        ContestantEntity weakest = inside.get(0);
        for (ContestantEntity c : inside) if (c.data != null && weakest.data != null && c.data.strength < weakest.data.strength) weakest = c;
        if (bully != null && bully != weakest) bully.shove(weakest, 0.5);
        weakest.goal = doorFront(room).subtract(dir(room).multiply(3));
        weakest.goalSpeed = 1.4;
        rejected.put(weakest, room);
        target.remove(weakest);
        weakest.timer = 25;
    }

    private void planNpcs(int[] cnt) {
        int[] claims = cnt.clone();
        for (Map.Entry<ContestantEntity, Integer> e : target.entrySet())
            if (e.getKey().isAlive() && roomOf(e.getKey().getPos()) != e.getValue()) claims[e.getValue()]++;
        int playerRoom = -1;
        for (ServerPlayerEntity p : s.activePlayers()) playerRoom = roomOf(p.getPos());
        for (ContestantEntity c : s.aliveNpcs()) {
            if (Session.marked(c)) continue;
            int here = roomOf(c.getPos());
            Integer rej = rejected.get(c);
            if (rej != null && c.timer-- > 0) continue;
            if (here >= 0 && rej == null) {
                // Inside: settle in and stay.
                c.goal = roomCenter(here).add((c.getId() % 3 - 1) * 0.6, 0, (c.getId() / 3 % 3 - 1) * 0.6);
                c.goalSpeed = 0.8;
                target.put(c, here);
                continue;
            }
            Integer delay = reaction.get(c);
            if (delay != null && phaseT < delay) continue;
            Integer tr = target.get(c);
            boolean keep = tr != null && !slammed[tr] && claims[tr] <= number && (rej == null || !rej.equals(tr));
            if (!keep) {
                if (tr != null) claims[tr]--;
                tr = pickRoom(c, claims, playerRoom, rej);
                if (tr == null) { c.goal = null; continue; }
                target.put(c, tr);
                claims[tr]++;
                rejected.remove(c);
            }
            Vec3d front = doorFront(tr);
            double hallR = Math.sqrt(Math.pow(c.getX() - center().x, 2) + Math.pow(c.getZ() - center().z, 2));
            c.goal = (hallR < R_DOOR_FRONT - 0.3 && c.getPos().squaredDistanceTo(front) > 1.4) ? front : roomCenter(tr);
            c.goalSpeed = 1.55;
        }
    }

    private Integer pickRoom(ContestantEntity c, int[] claims, int playerRoom, Integer avoid) {
        // Mae comes to you if you're short.
        if (c.data != null && c.data.name.equals("Mae") && playerRoom >= 0 && !slammed[playerRoom] && claims[playerRoom] < number) {
            if (!maeHelped) { maeHelped = true; s.say("Mae", Cast.ELDER, "Wait! I'm coming! Hold the door!", 40); }
            return playerRoom;
        }
        Integer best = null;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < ROOMS; i++) {
            if (slammed[i] || claims[i] >= number || (avoid != null && avoid == i)) continue;
            double d = c.getPos().distanceTo(doorFront(i));
            // Rooms already partly filled are attractive: a group is forming there.
            double score = d - claims[i] * 4 + s.rng.nextDouble() * 3;
            if (score < bestScore) { bestScore = score; best = i; }
        }
        return best;
    }

    private void resolve() {
        phase = Phase.RESOLVE;
        phaseT = 0;
        for (int i = 0; i < ROOMS; i++) slam(i);
        int[] cnt = counts();
        int delay = 10;
        int dead = 0;
        for (ContestantEntity c : new ArrayList<>(s.aliveNpcs())) {
            if (Session.marked(c)) continue;
            int r = roomOf(c.getPos());
            if (r < 0 || cnt[r] != number) {
                c.setPoseId(3);
                exec.add(c, delay + s.rng.nextInt(8));
                delay += 2;
                dead++;
            }
        }
        for (ServerPlayerEntity p : s.activePlayers()) {
            int r = roomOf(p.getPos());
            if (r < 0 || cnt[r] != number) {
                s.title(r < 0 ? "NO ROOM" : cnt[r] + " ≠ " + number, "", 50);
                exec.addPlayer(p, 30);
            } else {
                s.title("SAFE", number + " in room " + String.format("%02d", r + 1), 40);
            }
        }
        s.say("Loudspeaker", Cast.PA, dead + " players eliminated.", 60);
        s.hud().remove("objective");
        s.markHud();
    }

    private void tickResolve() {
        if (phaseT == 90) {
            openAllDoors();
            for (ContestantEntity c : s.aliveNpcs()) {
                if (Session.marked(c)) continue;
                c.resetDirectives();
                double a = s.rng.nextDouble() * Math.PI * 2;
                c.goal = center().add(Math.cos(a) * 5, 0, Math.sin(a) * 5);
                c.goalSpeed = 0.9;
            }
        }
        if (phaseT == 150) {
            for (ServerPlayerEntity p : s.activePlayers()) {
                if (roomOf(p.getPos()) >= 0) s.teleport(p, center().add(s.rng.nextDouble() * 4 - 2, 0, s.rng.nextDouble() * 4 - 2), 0, 0);
            }
            for (ContestantEntity c : s.aliveNpcs()) {
                if (roomOf(c.getPos()) >= 0) {
                    double a = s.rng.nextDouble() * Math.PI * 2;
                    Vec3d p = center().add(Math.cos(a) * 6, 0, Math.sin(a) * 6);
                    c.refreshPositionAndAngles(p.x, p.y, p.z, 0, 0);
                }
            }
            nextRound();
        }
    }

    private void endGame() {
        phase = Phase.DONE;
        stopTimer();
        openAllDoors();
        s.hud().remove("objective");
        s.markHud();
        Vec3d c = center();
        Cutscene end = new Cutscene()
                .shot(c.add(-20, 12, -20), c.add(-12, 9, -16), c, c, 120).fadeIn(10)
                .say("Loudspeaker", Cast.PA, "Game 9 is over. " + people() + " players remain.");
        ContestantEntity mae = s.npcNamed("Mae");
        if (mae != null) {
            end.hold(mae.getPos().add(1.8, 1.7, 1.8), mae.getPos().add(0, 1.3, 0), 160).lookAt(mae, 1.4)
                    .say("Mae", Cast.ELDER, maeHelped ? "You held the door for me. You don't know what that means." : "Still here. Both of us.")
                    .say("Mae", Cast.ELDER, "...Two heartbeats, under this tracksuit. Don't tell anyone. Please.");
        }
        end.fadeOut(20);
        s.playCutscene(end, this::finish);
    }

    @Override
    public void cleanup() {
        for (ServerPlayerEntity p : s.players())
            p.networkHandler.sendPacket(new StopSoundS2CPacket(Playground.id("waltz"), SoundCategory.MASTER));
    }

}
