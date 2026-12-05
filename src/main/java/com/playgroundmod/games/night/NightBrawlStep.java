package com.playgroundmod.games.night;

import com.playgroundmod.ModSounds;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Step;
import com.playgroundmod.games.story.DormSet;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LightBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The first night. Somebody worked out that every corpse makes the jar heavier. The lights go out and
 * Viktor's crew starts killing people in their bunks. Stay with Tomas, Dev and Grandma Sun, fight back,
 * and live until the guards turn the lights on.
 */
public class NightBrawlStep extends Step {
    public static void commonInit() {}

    private static final int SURVIVE_SECONDS = 90;
    private final Set<ContestantEntity> gang = new HashSet<>();
    private final Set<ContestantEntity> allies = new HashSet<>();
    private boolean fighting, over;
    private int timeLeft;
    private int flicker = -1;
    private boolean lightsOn = true;
    private int dead;

    @Override
    public void begin() {
        DormSet.build(s.world, origin);
        DormSet.buildJar(new Arena(s.world, origin), s.pot);
        Vec3d bunk = DormSet.playerBunk(origin);
        for (ServerPlayerEntity p : s.players()) {
            s.dress(p);
            s.teleport(p, bunk, -90, 0);
        }
        s.spawnAll(i -> DormSet.spot(origin, i, s.rng), 0);
        s.clearHud();
        s.hud().putString("game", "THE FIRST NIGHT");
        s.hud().putInt("time", 18000);
        s.markHud();

        // Who's who tonight.
        List<ContestantEntity> all = new ArrayList<>(s.aliveNpcs());
        int maxGang = Math.max(3, all.size() / 4);
        ContestantEntity viktor = s.npcNamed("Viktor");
        if (viktor != null) gang.add(viktor);
        for (ContestantEntity c : all) {
            if (gang.size() >= maxGang) break;
            if (c.data == null || c.data.named()) continue;
            if (c.data.aggression > 0.5f) gang.add(c);
        }
        for (String n : new String[]{"Tomas", "Dev", "Grandma Sun"}) {
            ContestantEntity c = s.npcNamed(n);
            if (c != null) allies.add(c);
        }
        // Allies start near you; the gang gathers at the far end.
        int i = 0;
        for (ContestantEntity c : allies) {
            Vec3d p = bunk.add(1.5 + i, 0, 1.5 - i * 1.5);
            c.refreshPositionAndAngles(p.x, p.y, p.z, -90, 0);
            i++;
        }
        ContestantEntity grandma = s.npcNamed("Grandma Sun");
        if (grandma != null) {
            // She climbs into a high bunk and stays there.
            Vec3d hide = Vec3d.of(origin).add(3.5, 8, 30.5);
            grandma.refreshPositionAndAngles(hide.x, hide.y, hide.z, 90, 0);
            grandma.setPoseId(3);
            grandma.frozen = true;
            allies.remove(grandma);
        }
        i = 0;
        for (ContestantEntity c : gang) {
            Vec3d p = Vec3d.of(origin).add(16 + (i % 5) * 1.6, 1, 56 - (i / 5) * 1.6);
            c.refreshPositionAndAngles(p.x, p.y, p.z, 180, 0);
            i++;
        }

        Vec3d mid = DormSet.center(origin);
        Cutscene c = new Cutscene()
                .shot(mid.add(-14, 13, -22), mid.add(12, 11, -20), mid, mid, 140).fadeIn(30)
                .title("THE FIRST NIGHT", "")
                .say("", Cast.CROWD, "Dinner was one boiled egg and a bottle of soda. Nobody is sleeping.");
        ContestantEntity tomas = s.npcNamed("Tomas");
        if (tomas != null) c.hold(tomas.getPos().add(-2, 1.7, 2.5), tomas.getPos().add(0, 1.5, 0), 120).lookAt(tomas, 1.6)
                .say("Tomas", Cast.FRIEND, "Did you see the jar after the last game? It's fuller. Every one of them made it fuller.")
                .say("Tomas", Cast.FRIEND, "There's no rule against... anything. At night. Is there?");
        if (viktor != null) c.hold(viktor.getPos().add(3, 1.8, -3), viktor.getPos().add(0, 1.5, 0), 130).lookAt(viktor, 1.6)
                .say("Viktor", Cast.RIVAL, "Fewer players, bigger share. When the lights go, you go for the ones in the bottom bunks.")
                .say("Viktor", Cast.RIVAL, "And the one with the number " + s.playerTag() + ". I don't like how they look at me.");
        ContestantEntity dev = s.npcNamed("Dev");
        if (dev != null) c.hold(dev.getPos().add(2, 1.7, 2), dev.getPos().add(0, 1.5, 0), 90).lookAt(dev, 1.6)
                .say("Dev", Cast.FRIEND, "Backs to the bunk. Nobody sleeps. If they come, we fight together.");
        c.hold(mid.add(0, 4, -14), mid.add(0, 12, 0), 70)
                .say("", Cast.CROWD, "Click.")
                .during(30, () -> setLights(false))
                .during(40, () -> s.sound(ModSounds.STING, 1f, 0.6f));
        s.playCutscene(c, this::startFight);
    }

    private void setLights(boolean on) {
        lightsOn = on;
        Arena a = new Arena(s.world, origin);
        BlockState dim = Blocks.LIGHT.getDefaultState().with(LightBlock.LEVEL_15, 2);
        for (int x = 4; x < DormSet.W; x += 6)
            for (int z = 4; z < DormSet.L; z += 6) {
                a.set(x, DormSet.H, z, on ? ModBlocks.CEILING_LIGHT.getDefaultState() : ModBlocks.FACILITY_CONCRETE.getDefaultState());
                a.set(x, DormSet.H - 1, z, on ? Blocks.AIR.getDefaultState() : ((x + z) % 12 == 8 ? dim : Blocks.AIR.getDefaultState()));
            }
    }

    private void startFight() {
        fighting = true;
        timeLeft = SURVIVE_SECONDS * 20;
        for (ServerPlayerEntity p : s.activePlayers()) {
            ItemStack slat = new ItemStack(Items.IRON_SHOVEL);
            slat.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Bunk slat").formatted(Formatting.GRAY).styled(st -> st.withItalic(false)));
            p.getInventory().insertStack(slat);
        }
        s.hud().putString("objective", "Survive until the lights come back on. Stay close to your friends.");
        s.hud().putInt("timer", SURVIVE_SECONDS);
        s.markHud();
        s.say("", Cast.CROWD, "Screaming at the far end of the hall. Running feet. Somebody falls off a top bunk.", 80);
    }

    @Override
    public void tick() {
        if (!fighting || over) return;
        timeLeft--;
        if (timeLeft % 20 == 0) {
            s.hud().putInt("timer", Math.max(0, timeLeft / 20));
            s.markHud();
        }
        // Lightning-like flickers: a second of light so you can see who's next to you.
        if (flicker > 0 && --flicker == 0) setLights(false);
        if (flicker <= 0 && lightsOn == false && s.rng.nextInt(160) == 0) {
            setLights(true);
            flicker = 4 + s.rng.nextInt(5);
        }
        if (t % 10 == 0) think();
        if (timeLeft <= 0) end();
    }

    private ServerPlayerEntity nearestPlayer(ContestantEntity c, double range) {
        ServerPlayerEntity best = null;
        double bd = range * range;
        for (ServerPlayerEntity p : s.activePlayers()) {
            double d = p.squaredDistanceTo(c);
            if (d < bd) { bd = d; best = p; }
        }
        return best;
    }

    private void think() {
        List<ContestantEntity> alive = new ArrayList<>(s.aliveNpcs());
        gang.removeIf(c -> !c.isAlive());
        allies.removeIf(c -> !c.isAlive());
        int elapsed = SURVIVE_SECONDS * 20 - timeLeft;
        for (ContestantEntity c : alive) {
            if (c.frozen) continue;
            if (gang.contains(c)) {
                LivingEntity tgt = c.fightTarget;
                if (tgt == null || !tgt.isAlive() || (tgt instanceof ServerPlayerEntity sp && s.isOut(sp))) {
                    boolean viktor = c.data != null && c.data.name.equals("Viktor");
                    ServerPlayerEntity p = nearestPlayer(c, viktor && elapsed > 600 ? 60 : 14);
                    if (p != null && (viktor || s.rng.nextFloat() < 0.4f)) tgt = p;
                    else tgt = nearestVictim(c, alive);
                    c.fightTarget = tgt;
                }
                c.goalSpeed = 1.25 + (c.data != null ? c.data.speed * 0.25 : 0);
                c.usePath = false;
            } else if (allies.contains(c)) {
                ServerPlayerEntity p = nearestPlayer(c, 80);
                ContestantEntity threat = null;
                double td = 6 * 6;
                for (ContestantEntity g : gang) {
                    double d = p != null ? g.squaredDistanceTo(p) : g.squaredDistanceTo(c);
                    if (d < td) { td = d; threat = g; }
                }
                if (threat != null) { c.fightTarget = threat; c.goalSpeed = 1.3; }
                else {
                    c.fightTarget = null;
                    if (p != null && c.squaredDistanceTo(p) > 3 * 3) { c.goal = p.getPos(); c.goalSpeed = 1.2; }
                    else c.goal = null;
                }
            } else {
                // Bystanders: the strong fight back, the rest cower or run.
                LivingEntity attacker = c.getAttacker();
                float str = c.data != null ? c.data.strength : 0.5f;
                if (attacker != null && attacker.isAlive() && str > 0.55f && c.getLastAttackedTime() > c.age - 100) {
                    c.fightTarget = attacker;
                    c.goalSpeed = 1.2;
                    c.setPoseId(0);
                } else if (attacker != null && c.getLastAttackedTime() > c.age - 60) {
                    c.fightTarget = null;
                    Vec3d away = c.getPos().subtract(attacker.getPos()).multiply(1, 0, 1).normalize().multiply(8);
                    c.goal = clampToHall(c.getPos().add(away));
                    c.goalSpeed = 1.5;
                    c.setPoseId(0);
                } else if (c.fightTarget == null && c.goal == null && s.rng.nextFloat() < 0.3f) {
                    c.setPoseId(3);
                }
            }
        }
    }

    private Vec3d clampToHall(Vec3d p) {
        double x = Math.max(origin.getX() + 8, Math.min(origin.getX() + DormSet.W - 8, p.x));
        double z = Math.max(origin.getZ() + 3, Math.min(origin.getZ() + DormSet.L - 3, p.z));
        return new Vec3d(x, origin.getY() + 1, z);
    }

    private ContestantEntity nearestVictim(ContestantEntity c, List<ContestantEntity> alive) {
        ContestantEntity best = null;
        double bd = Double.MAX_VALUE;
        for (ContestantEntity o : alive) {
            if (o == c || gang.contains(o) || o.frozen) continue;
            double d = o.squaredDistanceTo(c) * (allies.contains(o) ? 0.6 : 1.0);
            if (d < bd) { bd = d; best = o; }
        }
        return best;
    }

    private void end() {
        over = true;
        setLights(true);
        s.sound(ModSounds.ALARM, 1f, 1f);
        s.hud().remove("timer");
        s.hud().remove("objective");
        s.hud().putInt("time", 6000);
        s.markHud();
        for (ContestantEntity c : s.aliveNpcs()) {
            c.fightTarget = null;
            c.goal = null;
            c.setPoseId(1);
        }
        Vec3d door = DormSet.doorFront(origin);
        DormSet.openDoor(s.world, origin, true);
        List<GuardEntity> squad = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            GuardEntity g = s.spawnGuard(door.add(-5 + i * 2, 0, 1), 180, i == 0 ? 2 : i % 2);
            g.post = DormSet.center(origin).add(-5 + i * 2, 0, 8);
            squad.add(g);
        }
        Vec3d mid = DormSet.center(origin);
        int survivors = s.roster.size();
        Cutscene c = new Cutscene()
                .shot(door.add(0, 3, -14), door.add(0, 2.5, -9), door, door.add(0, 1, -6), 110)
                .during(10, () -> s.sound(ModSounds.RIFLE_SHOT, 1.5f, 0.9f))
                .during(16, () -> s.sound(ModSounds.RIFLE_SHOT, 1.5f, 1.0f))
                .say("Masked Manager", Cast.GUARD, "Stop. All players, stop.")
                .shot(mid.add(-10, 8, 10), mid.add(10, 8, 10), mid, mid, 170)
                .say("", Cast.CROWD, "Bodies between the bunks. The jar above them is brighter than it was this afternoon.")
                .say("Masked Manager", Cast.GUARD, "Fighting is not against the rules. But the games must go on. Tomorrow, " + survivors + " of you will play.");
        ContestantEntity viktor = s.npcNamed("Viktor");
        if (viktor != null) c.hold(viktor.getPos().add(2.5, 1.8, -2.5), viktor.getPos().add(0, 1.5, 0), 80).lookAt(viktor, 1.6)
                .say("Viktor", Cast.RIVAL, "Next time, " + s.playerTag() + ". Next time the lights stay off longer.");
        c.fadeOut(25);
        s.playCutscene(c, this::finish);
    }

    @Override
    public void cleanup() {
        if (!lightsOn) setLights(true);
    }

}
