package com.playgroundmod.games.tug;

import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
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
import net.minecraft.block.Blocks;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Game 3: Tug of War. Two platforms high over a black drop, ten a side, a rope between them and a blade
 * behind each team's chain. The player's pull comes from a timing minigame (press PULL as the marker
 * crosses the gold zone); the NPC team you face is the strongest left in the game. Grandma Sun's
 * formation, leaning back at the whistle and her "three steps forward" trick are what can win it.
 */
public class TugOfWarGame extends Game {
    static final int PLAT_A1 = 0, PLAT_A2 = 14, PLAT_B1 = 34, PLAT_B2 = 48, X = 6;
    static final double FRONT_A = 10.5, FRONT_B = 38.5, SPACING = 1.15, WIN = 4.2;

    public static void commonInit() {
        Net.onAction("tug_pull", (p, d) -> {
            Session s = Sessions.of(p);
            if (s != null && s.step() instanceof TugOfWarGame g) g.onPull(p, d.getFloat("q"));
        });
        Net.onAction("tug_trick", (p, d) -> {
            Session s = Sessions.of(p);
            if (s != null && s.step() instanceof TugOfWarGame g) g.onTrick(p);
        });
    }

    private final List<ContestantEntity> teamA = new ArrayList<>();
    private final List<ContestantEntity> teamB = new ArrayList<>();
    private final Map<UUID, Float> power = new HashMap<>();
    private final Map<UUID, Integer> playerSlot = new HashMap<>();
    private DisplayEntity.BlockDisplayEntity rope, marker;
    private double ropePos;
    private boolean playing, formation, ended, won;
    private int playT, surge, stumble, cueT = -1, cueUsed, dragT;
    private boolean cueGiven;

    @Override public String title() { return "Tug of War"; }
    @Override public String rules() { return "Ten against ten. The losing team falls."; }

    @Override
    public int voidY() { return origin.getY() - 14; }

    @Override
    public void begin() {
        build();
        for (ServerPlayerEntity p : s.players()) s.dress(p);
        pickTeams();
        s.clearHud();
        hudHeader(3);
        s.hud().putInt("time", 6000);
        s.markHud();
        rope = Props.block(s, ropeStart(), Blocks.BROWN_WOOL.getDefaultState(), 0.2f, 0.2f, (float) (FRONT_B - FRONT_A + 14), 2);
        marker = Props.block(s, markerPos(), Blocks.RED_WOOL.getDefaultState(), 0.34f, 0.5f, 0.34f, 2);
        placeTeams();

        Vec3d mid = at(X + 0.5, 1, (PLAT_A2 + PLAT_B1) / 2.0);
        Vec3d aFront = at(X + 0.5, 1, FRONT_A);
        Cutscene intro = new Cutscene()
                .shot(mid.add(-26, -10, 0), mid.add(-22, 6, 0), mid.add(0, -6, 0), mid, 150).fadeIn(25)
                .title("GAME 3", title())
                .say("", Cast.CROWD, "Two towers over a drop with no bottom you can see. A thick rope. Two blades on frames.")
                .shot(mid.add(0, 12, -24), mid.add(0, 10, -18), mid, mid.add(0, 0, 12), 140)
                .say("Loudspeaker", Cast.PA, "Teams of " + (teamA.size() + playerSlot.size()) + ". Each team is chained to its end of the rope.")
                .say("Loudspeaker", Cast.PA, "The team that is pulled off its tower loses. The blade will cut the losing team's chain.")
                .shot(at(X + 0.5, 4, FRONT_B + 14), at(X + 0.5, 3, FRONT_B + 9), at(X + 0.5, 1.5, FRONT_B), at(X + 0.5, 1.5, FRONT_B), 90)
                .say("", Cast.CROWD, "The other team is the biggest, heaviest people still alive. They're smiling.");
        ContestantEntity coach = s.npcNamed("Grandma Sun");
        String coachName = "Grandma Sun";
        int coachCol = Cast.ELDER;
        if (coach == null || !teamA.contains(coach)) { coach = s.npcNamed("Dev"); coachName = "Dev"; coachCol = Cast.FRIEND; }
        if (coach != null && teamA.contains(coach)) {
            boolean gran = coachName.equals("Grandma Sun");
            intro.hold(coach.getPos().add(2.5, 1.7, -2), coach.getPos().add(0, 1.5, 0), 300).lookAt(coach, 1.5)
                    .say(coachName, coachCol, gran ? "Listen to me, all of you. Tug of war isn't only strength. My husband won the village rope every year."
                            : "Okay. Physics. They're heavier, so we can't out-pull them. We out-angle them.")
                    .say(coachName, coachCol, "Strongest in front. Zig-zag, left, right, left, so we don't pull against each other.")
                    .say(coachName, coachCol, "When the whistle goes, lean back. Feet forward, nearly lying down. Don't let them have the first heave.")
                    .say(coachName, coachCol, gran ? "And when they're tired and sure they've won, I'll shout. Three steps forward, all together. They'll fall on their faces."
                            : "And if it goes bad: three steps forward, all at once. They'll lose their footing.");
        } else {
            intro.hold(aFront.add(3, 2, -3), aFront.add(0, 1.4, 0), 100)
                    .say("", Cast.YOU, "Nobody on your team knows anything about this. You'll have to pull.");
        }
        s.playCutscene(Transitions.march(s, "GAME 3"), () -> {
            for (ServerPlayerEntity p : s.players()) s.teleport(p, playerPos(p), 0, 0);
            s.playCutscene(intro, this::askFormation);
        });
    }

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(-12, -42, -12, 26, 30, 60);
        // The hall: dark concrete walls dropping far below, neon strips.
        for (int y = -40; y <= 28; y++) {
            boolean neon = y == 12;
            a.fill(-12, y, -12, 26, y, -12, neon ? ModBlocks.NEON_PINK.getDefaultState() : ModBlocks.FACILITY_CONCRETE.getDefaultState());
            a.fill(-12, y, 60, 26, y, 60, neon ? ModBlocks.NEON_PINK.getDefaultState() : ModBlocks.FACILITY_CONCRETE.getDefaultState());
            a.fill(-12, y, -12, -12, y, 60, neon ? ModBlocks.NEON_TEAL.getDefaultState() : ModBlocks.FACILITY_CONCRETE.getDefaultState());
            a.fill(26, y, -12, 26, y, 60, neon ? ModBlocks.NEON_TEAL.getDefaultState() : ModBlocks.FACILITY_CONCRETE.getDefaultState());
        }
        a.fill(-12, 29, -12, 26, 29, 60, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        for (int x = -8; x <= 22; x += 10) for (int z = -8; z <= 56; z += 8) a.set(x, 28, z, ModBlocks.CEILING_LIGHT.getDefaultState());
        // Two towers.
        tower(a, PLAT_A1, PLAT_A2);
        tower(a, PLAT_B1, PLAT_B2);
        // Blade frames at the back of each tower, where the chains are anchored.
        blade(a, PLAT_A1 + 1);
        blade(a, PLAT_B2 - 1);
        // Painted centre marks on each front edge.
        a.set(X, 0, PLAT_A2, ModBlocks.COURT_LINE.getDefaultState());
        a.set(X, 0, PLAT_B1, ModBlocks.COURT_LINE.getDefaultState());
    }

    private void tower(Arena a, int z1, int z2) {
        a.fill(0, -40, z1, 12, -1, z2, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        a.fill(0, 0, z1, 12, 0, z2, Blocks.SPRUCE_PLANKS.getDefaultState());
        a.fill(0, 1, z1, 0, 1, z2, Blocks.IRON_BARS.getDefaultState());
        a.fill(12, 1, z1, 12, 1, z2, Blocks.IRON_BARS.getDefaultState());
        for (int z = z1; z <= z2; z += 7) {
            a.set(0, 2, z, Blocks.LANTERN.getDefaultState());
            a.set(12, 2, z, Blocks.LANTERN.getDefaultState());
        }
    }

    private void blade(Arena a, int z) {
        a.fill(X - 2, 1, z, X - 2, 7, z, Blocks.POLISHED_BLACKSTONE.getDefaultState());
        a.fill(X + 2, 1, z, X + 2, 7, z, Blocks.POLISHED_BLACKSTONE.getDefaultState());
        a.fill(X - 2, 8, z, X + 2, 8, z, Blocks.POLISHED_BLACKSTONE.getDefaultState());
        a.fill(X - 1, 6, z, X + 1, 6, z, Blocks.IRON_BLOCK.getDefaultState());
        a.set(X, 7, z, Blocks.CHAIN.getDefaultState());
        a.set(X, 1, z, Blocks.ANVIL.getDefaultState());
    }

    private void pickTeams() {
        int players = s.players().size();
        int perTeam = Math.max(2, Math.min(10, (s.roster.size() + players) / 2));
        List<Roster.Member> pool = new ArrayList<>(s.roster.members);
        List<Roster.Member> a = new ArrayList<>(), b = new ArrayList<>();
        for (String n : new String[]{"Grandma Sun", "Tomas", "Dev"}) {
            Roster.Member m = s.roster.byName(n);
            if (m != null && a.size() < perTeam - players) { a.add(m); pool.remove(m); }
        }
        // Viktor and Ruby are drawn into other teams (and survive them: they have plans).
        List<Roster.Member> protectedOnes = new ArrayList<>();
        for (Roster.Member m : new ArrayList<>(pool)) if (m.named()) { protectedOnes.add(m); pool.remove(m); }
        // The enemy: the strongest people left.
        pool.sort(Comparator.comparingDouble((Roster.Member m) -> -(m.strength * 0.8 + m.skill * 0.2)));
        while (b.size() < perTeam && !pool.isEmpty()) b.add(pool.remove(0));
        // Your team: whoever is left over, at random.
        java.util.Collections.shuffle(pool, new java.util.Random(s.rng.nextLong()));
        while (a.size() < perTeam - players && !pool.isEmpty()) a.add(pool.remove(0));
        // Formation order: strongest at the front.
        a.sort(Comparator.comparingDouble((Roster.Member m) -> -m.strength));
        for (Roster.Member m : a) teamA.add(s.spawn(m, at(X + 0.5, 1, FRONT_A), 0));
        for (Roster.Member m : b) teamB.add(s.spawn(m, at(X + 0.5, 1, FRONT_B), 180));
        // The others play their own matches off-screen: half of them lose. Not the named ones.
        int lose = pool.size() / 2;
        for (int i = 0; i < lose; i++) s.eliminateQuietly(pool.get(i));
        int i = 0;
        for (ServerPlayerEntity p : s.players()) playerSlot.put(p.getUuid(), i++);
        for (ContestantEntity c : teamA) c.frozen = true;
        for (ContestantEntity c : teamB) c.frozen = true;
        s.flags.putInt("tug_offscreen", lose);
    }

    private Vec3d ropeStart() { return at(X + 0.4, 1.0, FRONT_A - 7 - ropePos); }
    private Vec3d markerPos() { return at(X + 0.33, 0.85, (FRONT_A + FRONT_B) / 2.0 - ropePos); }

    /** Players are at the front of their team; NPCs fill in behind. */
    private Vec3d playerPos(ServerPlayerEntity p) {
        int slot = playerSlot.getOrDefault(p.getUuid(), 0);
        return at(X + 0.5 + (slot % 2 == 0 ? -0.55 : 0.55), 1, FRONT_A - slot * SPACING - ropePos);
    }

    private void placeTeams() {
        int pa = playerSlot.size();
        for (int i = 0; i < teamA.size(); i++) {
            ContestantEntity c = teamA.get(i);
            if (!c.isAlive() || !c.frozen) continue;
            int slot = i + pa;
            double zig = formation ? (slot % 2 == 0 ? -0.55 : 0.55) : (s.rng.nextFloat() - 0.5) * 0.1 + ((slot * 7) % 3 - 1) * 0.35;
            double lean = playing ? -0.15 : 0;
            c.setPosition(origin.getX() + X + 0.5 + zig, origin.getY() + 1, origin.getZ() + FRONT_A - slot * SPACING - ropePos + lean);
            c.setYaw(0); c.setHeadYaw(0); c.setBodyYaw(0);
        }
        for (int i = 0; i < teamB.size(); i++) {
            ContestantEntity c = teamB.get(i);
            if (!c.isAlive() || !c.frozen) continue;
            double zig = i % 2 == 0 ? -0.55 : 0.55;
            c.setPosition(origin.getX() + X + 0.5 + zig, origin.getY() + 1, origin.getZ() + FRONT_B + i * SPACING - ropePos);
            c.setYaw(180); c.setHeadYaw(180); c.setBodyYaw(180);
        }
        if (rope != null) Props.move(rope, ropeStart(), 0);
        if (marker != null) Props.move(marker, markerPos(), 0);
    }

    private void askFormation() {
        ServerPlayerEntity p = s.player();
        if (p == null) { startPlay(); return; }
        Choice.ask(p, "GAME 3 · TUG OF WAR", "Grandma's plan: strongest in front, zig-zag, lean back at the whistle.\nOr everyone just grabs the rope and pulls.",
                List.of("Do it her way", "Just pull"), 15, i -> {
                    formation = i != 1;
                    if (formation) s.say("Grandma Sun", Cast.ELDER, "Good. Zig-zag! Left, right, left! Feet forward!", 60);
                    else s.say("Tomas", Cast.FRIEND, "No time for formations. Just pull!", 50);
                    startPlay();
                });
    }

    private void startPlay() {
        playing = true;
        playT = 0;
        for (ContestantEntity c : teamA) c.setPoseId(2);
        for (ContestantEntity c : teamB) c.setPoseId(2);
        for (ServerPlayerEntity p : s.activePlayers()) power.put(p.getUuid(), 0.2f);
        s.sound(SoundEvents.ENTITY_EVOKER_PREPARE_ATTACK, 1f, 2f);
        s.title("PULL!", "", 30);
        s.hud().putString("objective", "Press PULL (V) when the marker crosses the gold zone. Keep the rhythm.");
        s.markHud();
    }

    void onPull(ServerPlayerEntity p, float q) {
        if (!playing || ended) return;
        float pw = power.getOrDefault(p.getUuid(), 0f);
        if (q > 0) pw = Math.min(1f, pw + 0.22f * Math.min(1f, q));
        else pw = Math.max(0f, pw - 0.15f);
        power.put(p.getUuid(), pw);
        if (cueT >= 0) onTrick(p);
    }

    void onTrick(ServerPlayerEntity p) {
        if (!playing || ended || cueT < 0) return;
        cueT = -1;
        cueUsed++;
        stumble = 60;
        s.title("THREE STEPS FORWARD!", "", 40);
        s.sound(SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 0.6f);
        for (ContestantEntity c : teamB) if (c.isAlive()) c.setPoseId(3);
        sendState(true);
    }

    private float pull(ContestantEntity c) {
        if (c == null || !c.isAlive() || c.data == null) return 0;
        return 0.6f + c.data.strength * 0.8f;
    }

    @Override
    public void tick() {
        if (ended) { tickEnd(); return; }
        if (!playing) { placeTeams(); return; }
        playT++;
        float a = 0, b = 0;
        for (ContestantEntity c : teamA) a += pull(c);
        for (ContestantEntity c : teamB) b += pull(c);
        b *= 1.08f;
        if (formation) a *= 1.12f;
        // The opening heave: the enemy pulls on the whistle; leaning back holds it.
        if (playT < 70) { b *= 1.55f; if (formation) a *= 1.5f; }
        for (ServerPlayerEntity p : s.activePlayers()) {
            float pw = power.getOrDefault(p.getUuid(), 0f) * 0.992f;
            power.put(p.getUuid(), pw);
            a += 1.0f + 4.2f * pw;
        }
        // Surges: every so often they all heave at once.
        if (surge > 0) { surge--; b *= 1.35f; }
        else if (playT > 120 && s.rng.nextInt(170) == 0) {
            surge = 50 + s.rng.nextInt(30);
            s.say("", Cast.CROWD, "They heave together! Hold it!", 40);
        }
        if (stumble > 0) {
            stumble--;
            b *= 0.12f;
            if (stumble == 0) for (ContestantEntity c : teamB) if (c.isAlive()) c.setPoseId(2);
        }
        double delta = (a - b) / Math.max(1, a + b) * 0.11 + s.rng.nextGaussian() * 0.004;
        ropePos += delta;
        // The trick cue: once you're in real trouble (and once more, later, if you've used it).
        if (cueT < 0 && cueUsed < 2 && !cueGiven && ropePos < -2.3 && surge == 0) {
            cueGiven = true;
            cueT = 45;
            s.say(formation ? "Grandma Sun" : "Dev", formation ? Cast.ELDER : Cast.FRIEND, "NOW! THREE STEPS FORWARD!", 45);
        }
        if (cueT > 0 && --cueT == 0) { cueT = -1; s.say("", Cast.CROWD, "Too late. The moment's gone.", 40); }
        if (cueGiven && cueT < 0 && cueUsed < 2 && ropePos > -1.0) cueGiven = false; // another chance if it swings back
        placeTeams();
        // Keep players at their spot on the rope (the rope drags them).
        for (ServerPlayerEntity p : s.activePlayers()) {
            Vec3d want = playerPos(p);
            Vec3d d = want.subtract(p.getPos()).multiply(1, 0, 1);
            if (d.lengthSquared() > 0.05) {
                Vec3d v = d.multiply(0.35);
                if (v.length() > 0.5) v = v.normalize().multiply(0.5);
                p.setVelocity(v.x, p.getVelocity().y, v.z);
                p.velocityModified = true;
            }
        }
        if (playT % 2 == 0) sendState(false);
        if (playT % 30 == 0) s.sound(SoundEvents.ENTITY_LEASH_KNOT_PLACE, 0.6f, 0.6f + (float) Math.abs(delta) * 20);
        if (ropePos >= WIN) end(true);
        else if (ropePos <= -WIN) end(false);
    }

    private void sendState(boolean trick) {
        NbtCompound n = new NbtCompound();
        n.putBoolean("active", playing && !ended);
        n.putFloat("rope", (float) (ropePos / WIN));
        n.putBoolean("cue", cueT >= 0);
        n.putBoolean("surge", surge > 0);
        n.putBoolean("trick", trick);
        n.putInt("period", surge > 0 ? 18 : 24);
        s.ui("tug_state", n);
    }

    private void end(boolean playerWon) {
        ended = true;
        won = playerWon;
        dragT = 0;
        NbtCompound off = new NbtCompound();
        off.putBoolean("active", false);
        s.ui("tug_state", off);
        s.hud().remove("objective");
        s.markHud();
        s.sound(SoundEvents.BLOCK_ANVIL_LAND, 1.5f, 0.6f);
        s.sound(SoundEvents.ENTITY_ITEM_BREAK, 1.5f, 0.5f);
        List<ContestantEntity> losers = won ? teamB : teamA;
        for (ContestantEntity c : losers) {
            if (!c.isAlive()) continue;
            c.frozen = false;
            c.setPoseId(3);
            c.setVelocity(0, 0.25, won ? -0.7 : 0.7);
            c.velocityModified = true;
        }
        for (ContestantEntity c : won ? teamA : teamB) if (c.isAlive()) c.setPoseId(1);
        if (rope != null) rope.discard();
        if (won) {
            Vec3d mid = at(X + 0.5, 1, (PLAT_A2 + PLAT_B1) / 2.0);
            Cutscene c = new Cutscene()
                    .shot(mid.add(-18, 2, 6), mid.add(-16, -8, 4), mid.add(0, 0, 8), mid.add(0, -14, 4), 90).linear()
                    .say("", Cast.CROWD, "The blade drops. The chain parts. They go over the edge still holding the rope.")
                    .shot(at(X + 0.5, 6, FRONT_A - 8), at(X + 0.5, 4, FRONT_A - 5), at(X + 0.5, 1, FRONT_A), at(X + 0.5, 1, FRONT_A + 8), 110)
                    .say("Loudspeaker", Cast.PA, "Game three is over.");
            ContestantEntity gran = s.npcNamed("Grandma Sun");
            if (gran != null && teamA.contains(gran)) c.say("Grandma Sun", Cast.ELDER, "Three steps. Every year, three steps. My husband would have laughed.");
            c.fadeOut(25);
            s.playCutscene(c, this::finish);
        } else {
            s.title("YOUR TEAM LOST", "The blade falls.", 60);
        }
    }

    @Override
    public void cutsceneTick() {
        if (ended) killFallers();
    }

    private void killFallers() {
        for (ContestantEntity c : new ArrayList<>(won ? teamB : teamA)) {
            if (c.isAlive() && c.getY() < origin.getY() - 12) c.damage(s.world.getDamageSources().outOfWorld(), 1000f);
            else if (c.isAlive() && dragT < 30) {
                c.setVelocity(c.getVelocity().x, Math.min(c.getVelocity().y, 0.1), won ? -0.6 : 0.6);
                c.velocityModified = true;
            }
        }
        dragT++;
    }

    private void tickEnd() {
        killFallers();
        if (!won) {
            for (ServerPlayerEntity p : s.activePlayers()) {
                if (dragT < 40) {
                    p.setVelocity(0, Math.min(p.getVelocity().y, 0.15), 0.75);
                    p.velocityModified = true;
                } else if (dragT > 120) s.eliminatePlayer(p, "Pulled off the tower");
            }
        }
    }

    @Override
    public void cleanup() {
        NbtCompound off = new NbtCompound();
        off.putBoolean("active", false);
        s.ui("tug_state", off);
    }

}
