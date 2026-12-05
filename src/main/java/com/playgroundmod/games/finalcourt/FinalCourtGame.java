package com.playgroundmod.games.finalcourt;

import com.playgroundmod.ModSounds;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Choice;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Roster;
import com.playgroundmod.games.story.Transitions;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Game 6, the end of Season 1: The Final Court. Dusk, rain, a sand court painted in the shape of a ladder:
 * a wide base, a narrow neck, a round yard, a second neck, and the home square at the head.
 * You attack: reach home. Viktor defends: he wants you out of the lines, or dead. Step out and you're shot.
 * Put him out of the lines, beat him to his knees, or reach home to win.
 * <pre>
 *  base x 4..20 z 0..14 | neck x 10..14 z 15..24 | yard circle (12,32) r 7.5 | neck x 10..14 z 39..44 | home x 8..16 z 45..53
 *  home goal (inner) x 9..15 z 47..52
 * </pre>
 */
public class FinalCourtGame extends Game {
    public static void commonInit() {}

    private static final int TIME = 240;
    private ContestantEntity viktor;
    private int phase; // 0 intro, 1 fight, 2 choice, 3 done
    private int playerOut, viktorOut;
    private int shoveCd;
    private int lineCd;

    @Override public String title() { return "The Final Court"; }
    @Override public String rules() { return "Reach the home square, or put your opponent out of the lines. Step out and you're out."; }

    public static boolean inCourt(int x, int z) {
        if (x >= 4 && x <= 20 && z >= 0 && z <= 14) return true;
        if (x >= 10 && x <= 14 && z >= 15 && z <= 24) return true;
        double dx = x - 12, dz = z - 32;
        if (dx * dx + dz * dz <= 7.5 * 7.5) return true;
        if (x >= 10 && x <= 14 && z >= 39 && z <= 44) return true;
        return x >= 8 && x <= 16 && z >= 45 && z <= 53;
    }

    private static boolean inHome(int x, int z) {
        return x >= 9 && x <= 15 && z >= 47 && z <= 52;
    }

    private boolean inCourt(Vec3d p) {
        return inCourt(MathHelper.floor(p.x - origin.getX()), MathHelper.floor(p.z - origin.getZ()));
    }

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(-34, -2, -34, 58, 24, 88);
        BlockState sand = ModBlocks.COURT_SAND.getDefaultState();
        a.fill(-34, -1, -34, 58, 0, 88, Blocks.SAND.getDefaultState());
        a.fill(-14, 0, -12, 38, 0, 66, sand);
        for (int x = -2; x <= 26; x++)
            for (int z = -2; z <= 56; z++) {
                if (!inCourt(x, z)) continue;
                boolean edge = !inCourt(x + 1, z) || !inCourt(x - 1, z) || !inCourt(x, z + 1) || !inCourt(x, z - 1);
                if (edge) a.set(x, 0, z, ModBlocks.COURT_LINE.getDefaultState());
                else if (inHome(x, z) && (x == 9 || x == 15 || z == 47 || z == 52)) a.set(x, 0, z, Blocks.RED_CONCRETE.getDefaultState());
            }
        // A painted heart in the home square: the only decoration on the court.
        int[][] heart = {{11, 49}, {13, 49}, {10, 50}, {11, 50}, {12, 50}, {13, 50}, {14, 50}, {11, 51}, {12, 51}, {13, 51}, {12, 52}};
        for (int[] h : heart) a.set(h[0], 0, h[1] - 1, Blocks.RED_CONCRETE.getDefaultState());
        // Fence and floodlights around the yard.
        for (int x = -14; x <= 38; x++) { a.set(x, 1, -12, Blocks.IRON_BARS.getDefaultState()); a.set(x, 1, 66, Blocks.IRON_BARS.getDefaultState()); }
        for (int z = -12; z <= 66; z++) { a.set(-14, 1, z, Blocks.IRON_BARS.getDefaultState()); a.set(38, 1, z, Blocks.IRON_BARS.getDefaultState()); }
        int[][] posts = {{-12, -10}, {36, -10}, {-12, 64}, {36, 64}, {-12, 27}, {36, 27}};
        for (int[] p : posts) {
            a.fill(p[0], 1, p[1], p[0], 14, p[1], Blocks.POLISHED_DEEPSLATE_WALL.getDefaultState());
            a.set(p[0], 15, p[1], Blocks.SEA_LANTERN.getDefaultState());
        }
        // Pastel staircase-door the players came out of.
        a.fill(8, 1, -11, 16, 7, -11, ModBlocks.PASTEL_PINK.getDefaultState());
        a.fill(11, 1, -11, 13, 4, -11, ModBlocks.FACILITY_DOOR.getDefaultState());
    }

    @Override
    public void begin() {
        build();
        // Everyone else is gone by morning.
        List<String> lines = new ArrayList<>();
        Roster.Member vm = s.roster.byName("Viktor");
        int quiet = 0;
        for (Roster.Member m : new ArrayList<>(s.roster.members)) {
            if (m == vm) continue;
            switch (m.name) {
                case "Tomas" -> lines.add("Tomas didn't wake up. There were marks on his throat, and Viktor's knuckles were split.");
                case "Ruby" -> lines.add("Ruby tried to make a deal with Viktor in the dark. It didn't go the way she planned.");
                case "Grandma Sun" -> lines.add("Grandma Sun pressed her last rice cake into your hand, and went quietly in her sleep.");
                case "Dev" -> lines.add("Dev went to the bathroom after lights out. He never came back.");
                default -> quiet++;
            }
            s.eliminateQuietly(m);
        }
        if (quiet > 0) lines.add(quiet == 1 ? "One more didn't see the morning." : quiet + " others didn't see the morning.");
        if (vm == null) {
            vm = new Roster.Member();
            var c = Cast.VIKTOR;
            vm.number = c.number(); vm.variant = c.variant(); vm.name = c.name();
            vm.skill = c.skill(); vm.speed = c.speed(); vm.strength = c.strength(); vm.aggression = c.aggression(); vm.nerve = c.nerve();
            s.roster.members.add(vm);
        }
        Vec3d start = at(12.5, 1, 3.5);
        Vec3d vpos = at(12.5, 1, 22.5);
        for (ServerPlayerEntity p : s.players()) {
            s.dress(p);
            ItemStack knife = new ItemStack(Items.STONE_SWORD);
            knife.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Steak knife").formatted(Formatting.GRAY).styled(st -> st.withItalic(false)));
            p.getInventory().insertStack(knife);
            s.teleport(p, start, 0, 0);
        }
        viktor = s.spawn(vm, vpos, 180);
        setAttr(EntityAttributes.GENERIC_MAX_HEALTH, 40);
        viktor.setHealth(40);
        setAttr(EntityAttributes.GENERIC_ATTACK_DAMAGE, 1.5);
        setAttr(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.31);
        viktor.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
        viktor.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        viktor.frozen = true;
        viktor.lookTarget = s.player();

        int[][] gp = {{-6, 6}, {30, 6}, {2, 24}, {22, 24}, {-1, 38}, {25, 38}};
        for (int i = 0; i < gp.length; i++) s.spawnGuard(at(gp[i][0] + 0.5, 1, gp[i][1] + 0.5), gp[i][0] < 12 ? -90 : 90, i % 2);
        GuardEntity mgr = s.spawnGuard(at(12.5, 1, 58.5), 180, 2);

        s.world.setWeather(0, 20 * 60 * 10, true, false);
        s.clearHud();
        hudHeader(6);
        s.hud().putInt("time", 12800);
        s.markHud();

        Vec3d mid = at(12.5, 1, 30);
        Cutscene c = new Cutscene().hold(start.add(0, 2, 0), start.add(0, 2, 1), 60).black()
                .say("", Cast.CROWD, "The last night in the dorm. Nobody slept.");
        for (String l : lines) c.hold(start.add(0, 2, 0), start.add(0, 2, 1), 70 + l.length()).black().say("", Cast.CROWD, l);
        c.shot(at(12.5, 34, -20), at(12.5, 26, 6), mid, mid, 160).fadeIn(30)
                .title("GAME 6", title())
                .during(0, () -> s.sound(ModSounds.STING, 0.8f, 0.5f))
                .shot(at(12.5, 8, 64), at(12.5, 5, 58), at(12.5, 1, 48), at(12.5, 1, 48), 200).lookAt(mgr, 1.7)
                .say("Masked Manager", Cast.GUARD, "The final game. Player " + s.playerTag() + " attacks. Player 007 defends.")
                .say("Masked Manager", Cast.GUARD, "The attacker wins by reaching the home square. A player who steps outside the lines is eliminated.")
                .say("Masked Manager", Cast.GUARD, "If neither player has won in " + (TIME / 60) + " minutes, both are eliminated.")
                .shot(vpos.add(-3, 2, -3), vpos.add(-2, 1.8, -2.2), vpos.add(0, 1.6, 0), vpos.add(0, 1.6, 0), 120).lookAt(viktor, 1.6)
                .say("Viktor", Cast.RIVAL, "Just you and me, " + s.playerTag() + ". I'm not leaving here without the money.")
                .say("Viktor", Cast.RIVAL, "Come on. Come and take it.")
                .fadeOut(15);
        s.playCutscene(Transitions.march(s, "GAME 6"), () -> {
            for (ServerPlayerEntity p : s.players()) s.teleport(p, start, 0, 0);
            s.playCutscene(c, this::play);
        });
    }

    private void setAttr(net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> a, double v) {
        var inst = viktor.getAttributeInstance(a);
        if (inst != null) inst.setBaseValue(v);
    }

    private void play() {
        phase = 1;
        startTimer(TIME);
        viktor.frozen = false;
        viktor.lookTarget = null;
        s.hud().putString("objective", "Reach the heart in the home square. Don't step over the white lines.");
        s.markHud();
        s.sound(ModSounds.BELL, 1f, 0.8f);
    }

    @Override
    public void tick() {
        rain();
        if (phase != 1) {
            if (phase == 2 && viktor != null && viktor.isAlive()) { viktor.frozen = true; viktor.fightTarget = null; }
            return;
        }
        if (timerTick()) { timeUp(); return; }
        ServerPlayerEntity p = s.activePlayers().isEmpty() ? null : s.activePlayers().get(0);
        if (p == null) return;
        if (!viktor.isAlive()) { win("dead"); return; }

        // Lines.
        if (!inCourt(p.getPos()) && p.isOnGround()) {
            if (++playerOut == 8) {
                s.say("Masked Manager", Cast.GUARD, "Player " + s.playerTag() + " is outside the lines.", 40);
                GuardEntity g = s.nearestGuard(p);
                if (g != null) g.execute(p, 6); else s.eliminatePlayer(p, "Stepped out of the court");
            }
        } else playerOut = 0;
        if (!inCourt(viktor.getPos()) && viktor.isOnGround()) {
            if (++viktorOut >= 10) { win("out"); return; }
        } else viktorOut = 0;

        int px = MathHelper.floor(p.getX() - origin.getX()), pz = MathHelper.floor(p.getZ() - origin.getZ());
        if (inHome(px, pz) && p.isOnGround()) { win("home"); return; }
        if (viktor.getHealth() < viktor.getMaxHealth() * 0.22f) { win("down"); return; }

        tickViktor(p);
    }

    private void tickViktor(ServerPlayerEntity p) {
        if (shoveCd > 0) shoveCd--;
        if (lineCd > 0) lineCd--;
        double dist = viktor.distanceTo(p);
        boolean desperate = viktor.getHealth() < viktor.getMaxHealth() * 0.5f;
        boolean passed = p.getZ() > viktor.getZ() - 0.5;
        if (dist < 4.0 || passed) {
            viktor.fightTarget = p;
            viktor.goalSpeed = desperate ? 1.5 : 1.35;
        } else {
            viktor.fightTarget = null;
            // Hold the line between the attacker and home: just up-court of them, on the court.
            double gz = MathHelper.clamp(p.getZ() - origin.getZ() + 4.5, 16, 44);
            double gx = MathHelper.clamp(p.getX() - origin.getX(), 4.5, 20.5);
            int igx = MathHelper.floor(gx), igz = MathHelper.floor(gz);
            if (!inCourt(igx, igz)) gx = 12.5;
            viktor.goal = at(gx, 1, gz);
            viktor.goalSpeed = 1.15;
            viktor.lookTarget = p;
        }
        // Keep himself inside the lines.
        if (!inCourt(viktor.getPos())) {
            viktor.fightTarget = null;
            viktor.goal = at(12.5, 1, MathHelper.clamp(viktor.getZ() - origin.getZ(), 2, 50));
            viktor.goalSpeed = 1.4;
        }
        if (dist < 2.4 && shoveCd == 0 && s.rng.nextFloat() < (desperate ? 0.5f : 0.3f)) {
            Vec3d dir = escapeDir(p.getPos());
            viktor.swingHand(net.minecraft.util.Hand.MAIN_HAND);
            p.addVelocity(dir.x * 1.05, 0.32, dir.z * 1.05);
            p.velocityModified = true;
            s.world.playSound(null, p.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.HOSTILE, 1f, 0.8f);
            shoveCd = desperate ? 30 : 50;
            if (lineCd == 0) {
                String[] taunts = {"Out you go!", "You think you deserve this more than me?", "Stay down!", "I've got nothing to go back to. Nothing!"};
                s.say("Viktor", Cast.RIVAL, taunts[s.rng.nextInt(taunts.length)], 40);
                lineCd = 120;
            }
        }
    }

    /** Direction that puts the player out of the lines fastest. */
    private Vec3d escapeDir(Vec3d pos) {
        Vec3d best = new Vec3d(1, 0, 0);
        int bestSteps = 99;
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI / 6;
            Vec3d d = new Vec3d(Math.cos(ang), 0, Math.sin(ang));
            if (d.z > 0.5) continue; // never shove them towards home
            for (int step = 1; step <= 8; step++) {
                Vec3d q = pos.add(d.multiply(step));
                if (!inCourt(q)) { if (step < bestSteps) { bestSteps = step; best = d; } break; }
            }
        }
        return best;
    }

    /**
     * Rain, kept light: falling-water particles live a long time, so a few per tick around each player
     * (not the whole court) stays well under the client's particle cap.
     */
    private void rain() {
        long time = s.world.getTime();
        for (ServerPlayerEntity p : s.players()) {
            if (time % 2 == 0) s.world.spawnParticles(p, ParticleTypes.FALLING_WATER, false, p.getX(), p.getY() + 9, p.getZ(), 10, 9, 2, 9, 0);
            if (time % 4 == 0) s.world.spawnParticles(p, ParticleTypes.SPLASH, false, p.getX(), origin.getY() + 1.1, p.getZ(), 4, 8, 0, 8, 0);
            if (time % 40 == 0) p.playSoundToPlayer(SoundEvents.WEATHER_RAIN, SoundCategory.WEATHER, 0.5f, 0.9f);
        }
    }

    @Override
    public void cutsceneTick() {
        rain();
    }

    private void timeUp() {
        phase = 3;
        s.say("Masked Manager", Cast.GUARD, "Time is up. Neither player has won. Both players are eliminated.", 80);
        s.eliminate(viktor, null, 10);
        for (ServerPlayerEntity p : s.activePlayers()) {
            GuardEntity g = s.nearestGuard(p);
            if (g != null) g.execute(p, 30); else s.eliminatePlayer(p, "Out of time");
        }
    }

    private void win(String how) {
        phase = 2;
        stopTimer();
        s.hud().remove("objective");
        s.markHud();
        ServerPlayerEntity p = s.player();
        if (how.equals("dead") || how.equals("out")) {
            if (how.equals("out") && viktor.isAlive()) s.eliminate(viktor, null, 4);
            s.flags.putBoolean("spared_viktor", false);
            closing(false, how);
            return;
        }
        viktor.fightTarget = null;
        viktor.goal = null;
        viktor.frozen = true;
        viktor.setPoseId(3);
        String lead = how.equals("home") ? "You're standing on the heart. Viktor is on his knees in the sand behind you, in the rain."
                : "Viktor is on his knees in the sand. He isn't getting up.";
        if (p == null) { closing(false, how); return; }
        Choice.ask(p, "GAME 6 · THE FINAL COURT", lead + "\nThe guards are waiting for you.",
                List.of("Finish it", "Stop the game"), 0, i -> {
                    boolean spare = i == 1;
                    s.flags.putBoolean("spared_viktor", spare);
                    closing(spare, how);
                });
    }

    private void closing(boolean spare, String how) {
        Vec3d vp = viktor.getPos();
        Cutscene c = new Cutscene();
        if (spare) {
            c.hold(vp.add(3, 2, 3), vp.add(0, 1, 0), 220).lookAt(viktor, 1.0)
                    .say("", Cast.YOU, "I want to stop. Clause three. I vote to stop the game.")
                    .say("Masked Manager", Cast.GUARD, "Clause three requires a majority. There are two of you.")
                    .say("Viktor", Cast.RIVAL, "...Stop? And go back out there with nothing? No. No.")
                    .shot(vp.add(4, 3, -4), vp.add(6, 4, -6), vp.add(0, 1, 0), vp.add(-2, 1, 0), 140)
                    .say("Viktor", Cast.RIVAL, "You were always better at this than me. Take it. Pay my mother back, if you can.")
                    .during(10, () -> {
                        viktor.setPoseId(0);
                        viktor.frozen = false;
                        viktor.goal = viktor.getPos().add(-8, 0, 0);
                        viktor.goalSpeed = 0.7;
                    })
                    .during(110, () -> s.eliminate(viktor, null, 2));
        } else if (viktor.isAlive()) {
            c.hold(vp.add(3, 2, 3), vp.add(0, 1, 0), 120).lookAt(viktor, 1.0)
                    .say("Viktor", Cast.RIVAL, "Go on, then. You won.")
                    .during(70, () -> s.eliminate(viktor, null, 2));
        } else {
            c.hold(vp.add(3, 3, 3), vp, 80)
                    .say("Masked Manager", Cast.GUARD, how.equals("out") ? "Player 007 is outside the lines." : "Player 007 is eliminated.");
        }
        Vec3d home = at(12.5, 1, 49.5);
        c.shot(home.add(0, 16, -14), home.add(0, 30, -30), home, home, 200)
                .say("Masked Manager", Cast.GUARD, "Player " + s.playerTag() + " has won. The games are over.")
                .say("", Cast.CROWD, "Somewhere above the court, a glass jar full of gold starts to lower on its chain.")
                .during(30, () -> s.sound(ModSounds.COIN_RAIN, 1f, 1f))
                .fadeOut(40);
        s.playCutscene(c, () -> { phase = 3; finish(); });
    }

    @Override
    public void cleanup() {
        s.world.setWeather(20 * 60 * 20, 0, false, false);
        ServerPlayerEntity p = s.player();
        if (p != null) Choice.cancel(p);
    }
}
