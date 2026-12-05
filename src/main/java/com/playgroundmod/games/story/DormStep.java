package com.playgroundmod.games.story;

import com.playgroundmod.ModSounds;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Roster;
import com.playgroundmod.game.Step;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Waking up in the dorm at the start of each season: who's here, what the rules are. */
public class DormStep extends Step {
    public static final int WAKE_S1 = 1, WAKE_S2 = 2, WAKE_S3 = 3;
    private final int kind;
    private BlockPos dorm;

    public DormStep(int kind) {
        this.kind = kind;
    }

    @Override
    public void begin() {
        dorm = Transitions.dorm(s);
        if (kind == WAKE_S2) {
            s.season = 2;
            s.flags.putLong("won_s1", Math.max(s.flags.getLong("won_s1"), s.pot));
            s.pot = 0;
            s.roster = Roster.generate(2, 80, s.playerNumber, s.rng);
        } else if (kind == WAKE_S3) {
            s.season = 3;
            for (var c : com.playgroundmod.game.Cast.forSeason(3)) {
                if (s.roster.byNumber(c.number()) == null) {
                    Roster.Member m = new Roster.Member();
                    m.number = c.number(); m.variant = c.variant(); m.name = c.name();
                    m.skill = c.skill(); m.speed = c.speed(); m.strength = c.strength(); m.aggression = c.aggression(); m.nerve = c.nerve();
                    s.roster.members.add(m);
                }
            }
        } else if (s.roster.size() == 0) {
            s.roster = Roster.generate(1, 80, s.playerNumber, s.rng);
        }
        DormSet.buildJar(new com.playgroundmod.game.Arena(s.world, dorm), s.pot);
        Vec3d bunk = DormSet.playerBunk(dorm);
        for (ServerPlayerEntity p : s.players()) {
            s.dress(p);
            s.teleport(p, bunk, -90, 0);
        }
        s.spawnAll(i -> DormSet.spot(dorm, i, s.rng), 0);
        for (ContestantEntity c : s.npcs) c.lookTarget = null;
        Vec3d balc = DormSet.balcony(dorm);
        GuardEntity boss = s.spawnGuard(balc, 0, 2);
        boss.setYaw(180);
        s.spawnGuard(balc.add(-3, 0, 0), 180, 0);
        s.spawnGuard(balc.add(3, 0, 0), 180, 0);
        for (int i = 0; i < 4; i++) s.spawnGuard(DormSet.doorFront(dorm).add(-4.5 + i * 3, 0, 0), 180, i % 2);
        s.clearHud();

        Cutscene c = switch (kind) {
            case WAKE_S2 -> season2(bunk, balc);
            case WAKE_S3 -> season3(bunk, balc);
            default -> season1(bunk, balc);
        };
        s.playCutscene(c, this::finish);
    }

    private Cutscene season1(Vec3d bunk, Vec3d balc) {
        ContestantEntity tomas = placeNear("Tomas", bunk.add(1.6, 0, 1));
        ContestantEntity viktor = placeNear("Viktor", DormSet.center(dorm).add(-3, 0, 4));
        ContestantEntity grandma = placeNear("Grandma Sun", DormSet.center(dorm).add(4, 0, -6));
        ContestantEntity ruby = placeNear("Ruby", DormSet.center(dorm).add(6, 0, 8));
        ContestantEntity victim = s.npcs.stream().filter(n -> n.data != null && !n.data.named()).findFirst().orElse(null);
        if (victim != null && viktor != null) victim.refreshPositionAndAngles(viktor.getX() + 1.2, viktor.getY(), viktor.getZ(), 0, 0);
        Vec3d mid = DormSet.center(dorm);
        Vec3d jar = DormSet.jar(dorm);
        Cutscene c = new Cutscene()
                .hold(bunk.add(0, 1, 0), bunk.add(0, 1, 1), 60).black()
                .say("", Cast.CROWD, "...")
                .shot(bunk.add(0.2, 4.0, 0.3), bunk.add(0.6, 2.4, 0.6), bunk, bunk.add(0.5, 0.5, 0.5), 110).fadeIn(30)
                .say("Tomas", Cast.FRIEND, "Hey. Hey! You're awake. Where... where are we?");
        if (tomas != null) c.lookAt(tomas, 1.6);
        c.shot(mid.add(-16, 14, -24), mid.add(14, 14, -24), mid.add(-6, 0, 0), mid.add(6, 0, 0), 160)
                .title("PLAYER " + s.playerTag(), "")
                .say("Tomas", Cast.FRIEND, "There's... dozens of us. All in the same tracksuits. Look at the beds, they go up forever.")
                .during(20, () -> s.sound(ModSounds.ANNOUNCE, 1f, 1f))
                .shot(balc.add(0, -2, 10), balc.add(0, -1, 8), balc.add(0, 1.6, 0), balc.add(0, 1.6, 0), 260)
                .say("Masked Manager", Cast.GUARD, "Welcome, players. Every one of you owes more than you can ever repay.")
                .say("Masked Manager", Cast.GUARD, "We offer you a chance. Six games over six days. Win them all, and the prize is yours.")
                .say("Masked Manager", Cast.GUARD, "For every player eliminated, one hundred million is added to the jar.")
                .shot(jar.add(-6, -2, -6), jar.add(-4, 0, -4), jar, jar, 120)
                .say("", Cast.CROWD, "Something glitters inside the glass. Not very much. Not yet.")
                .shot(balc.add(-4, -3, 12), balc.add(-3, -3, 10), balc.add(0, 1.5, 0), balc.add(0, 1.5, 0), 240)
                .say("Masked Manager", Cast.GUARD, "Clause one: a player may not stop playing. Clause two: a player who refuses to play will be eliminated.")
                .say("Masked Manager", Cast.GUARD, "Clause three: the games end if the majority votes to end them.");
        if (viktor != null) {
            c.hold(viktor.getPos().add(3, 1.8, -3), viktor.getPos().add(0, 1.5, 0), 100).lookAt(viktor, 1.6)
                    .say("Viktor", Cast.RIVAL, "Games. Fine. Stay out of my way, and nobody gets hurt early.")
                    .during(50, () -> { if (victim != null) viktor.shove(victim, 1.2); });
        }
        if (grandma != null) {
            c.hold(grandma.getPos().add(-2, 1.8, 2.5), grandma.getPos().add(0, 1.4, 0), 90).lookAt(grandma, 1.5)
                    .say("Grandma Sun", Cast.ELDER, "Children's games, I think. I know every one. Stay near me, dear.");
        }
        if (ruby != null) {
            c.hold(ruby.getPos().add(2, 1.8, 2.5), ruby.getPos().add(0, 1.4, 0), 90).lookAt(ruby, 1.5)
                    .say("Ruby", Cast.RIVAL, "Every game can be won. You just have to know who's dealing.");
        }
        c.shot(DormSet.doorFront(dorm).add(0, 3, -10), DormSet.doorFront(dorm).add(0, 2, -6), DormSet.doorFront(dorm).add(0, 3, 0), DormSet.doorFront(dorm).add(0, 3, 0), 90)
                .say("Loudspeaker", Cast.PA, "The first game will now begin. Players, please follow the guards.")
                .during(10, () -> { s.sound(ModSounds.BELL, 1f, 1f); DormSet.openDoor(s.world, dorm, true); })
                .fadeOut(20);
        return c;
    }

    private Cutscene season2(Vec3d bunk, Vec3d balc) {
        ContestantEntity sarge = placeNear("Sergeant Okafor", bunk.add(2, 0, 1));
        ContestantEntity mae = placeNear("Mae", bunk.add(3, 0, -2));
        ContestantEntity lucky = placeNear("Lucky", DormSet.center(dorm).add(0, 0, 4));
        StaffEntity host = s.spawnStaff(StaffEntity.CONDUCTOR, balc.add(0, 0, -0.5), 180);
        Vec3d mid = DormSet.center(dorm);
        Cutscene c = new Cutscene()
                .hold(bunk.add(0, 1, 0), bunk.add(0, 1, 1), 80).black()
                .say("", Cast.CROWD, "Same ceiling. Same bed. Same tracksuit, with the same number.")
                .shot(bunk.add(0.2, 4.0, 0.3), bunk.add(0.6, 2.4, 0.6), bunk, bunk.add(0.5, 0.5, 0.5), 120).fadeIn(30)
                .title("SEASON TWO", "You came back. Or they brought you.");
        if (sarge != null) c.hold(sarge.getPos().add(-2, 1.8, 2.5), sarge.getPos().add(0, 1.5, 0), 160).lookAt(sarge, 1.6)
                .say("Sergeant Okafor", Cast.FRIEND, "You've been here before. I can see it on you. Good.")
                .say("Sergeant Okafor", Cast.FRIEND, "I'm not here for the money. I'm here for the people with the masks. Think about it.");
        if (mae != null) c.hold(mae.getPos().add(2, 1.8, 2), mae.getPos().add(0, 1.4, 0), 90).lookAt(mae, 1.5)
                .say("Mae", Cast.ELDER, "Paramedic. If anyone gets hurt... well. I suppose that's the point here.");
        if (lucky != null) c.hold(lucky.getPos().add(3, 1.8, 3), lucky.getPos().add(0, 1.4, 0), 90).lookAt(lucky, 1.5)
                .say("Lucky", Cast.RIVAL, "Ladies, gentlemen, degenerates: I've got a feeling. We're all getting rich.");
        c.shot(balc.add(0, -3, 12), balc.add(0, -1, 7), balc.add(0, 1.7, 0), balc.add(0, 1.7, 0), 240).lookAt(host, 1.75)
                .say("The Conductor", Cast.CONDUCTOR, "Player " + s.playerTag() + ". You won. You were free. And yet here you are.")
                .say("The Conductor", Cast.CONDUCTOR, "This season we have improved the rules. After every game, you will vote.")
                .say("The Conductor", Cast.CONDUCTOR, "Democracy. Isn't that what you all wanted?")
                .shot(mid.add(-14, 12, -20), mid.add(14, 12, -20), mid, mid, 90)
                .say("Loudspeaker", Cast.PA, "The first game will now begin.")
                .during(10, () -> { s.sound(ModSounds.BELL, 1f, 1f); DormSet.openDoor(s.world, dorm, true); })
                .fadeOut(20);
        return c;
    }

    private Cutscene season3(Vec3d bunk, Vec3d balc) {
        boolean rebelled = s.flags.getBoolean("rebelled");
        ContestantEntity jun = placeNear("Jun", DormSet.center(dorm).add(-2, 0, 2));
        ContestantEntity iris = placeNear("Iris", bunk.add(2, 0, 2));
        StaffEntity host = s.spawnStaff(StaffEntity.CONDUCTOR, balc.add(0, 0, -0.5), 180);
        Cutscene c = new Cutscene()
                .hold(bunk.add(0, 1, 0), bunk.add(0, 1, 1), 80).black()
                .say("", Cast.CROWD, rebelled ? "The shooting stopped before dawn." : "All night, gunfire somewhere in the building. Then nothing.")
                .shot(DormSet.center(dorm).add(-12, 10, -16), DormSet.center(dorm).add(10, 8, -16), DormSet.center(dorm), DormSet.center(dorm), 140).fadeIn(30)
                .title("SEASON THREE", "The last games.")
                .shot(balc.add(0, -3, 12), balc.add(0, -1, 7), balc.add(0, 1.7, 0), balc.add(0, 1.7, 0), 220).lookAt(host, 1.75)
                .say("The Conductor", Cast.CONDUCTOR, rebelled
                        ? "Some of you picked up rifles last night. They are no longer with us. Player " + s.playerTag() + ", you are... persistent."
                        : "Some players tried to end the games by force last night. They failed. The games continue.")
                .say("The Conductor", Cast.CONDUCTOR, "Three games remain. The last one will be played in the sky.");
        if (jun != null) c.hold(jun.getPos().add(2.5, 1.8, 2.5), jun.getPos().add(0, 1.5, 0), 90).lookAt(jun, 1.6)
                .say("Jun", Cast.RIVAL, "...");
        if (iris != null) c.hold(iris.getPos().add(-2, 1.8, 2), iris.getPos().add(0, 1.4, 0), 100).lookAt(iris, 1.5)
                .say("Iris", Cast.ELDER, "Don't stare at that one. Jun. He hasn't said a word in three games, and he's still here.");
        c.shot(DormSet.doorFront(dorm).add(0, 3, -10), DormSet.doorFront(dorm).add(0, 2, -6), DormSet.doorFront(dorm).add(0, 3, 0), DormSet.doorFront(dorm).add(0, 3, 0), 80)
                .during(10, () -> { s.sound(ModSounds.BELL, 1f, 1f); DormSet.openDoor(s.world, dorm, true); })
                .fadeOut(20);
        return c;
    }

    private ContestantEntity placeNear(String name, Vec3d pos) {
        ContestantEntity c = s.npcNamed(name);
        if (c != null) c.refreshPositionAndAngles(pos.x, pos.y, pos.z, s.rng.nextFloat() * 360, 0);
        return c;
    }

    @Override
    public void cleanup() {
        if (dorm != null) DormSet.openDoor(s.world, dorm, false);
    }
}
