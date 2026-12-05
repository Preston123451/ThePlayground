package com.playgroundmod.games.story;

import com.playgroundmod.ModSounds;
import com.playgroundmod.entity.CarEntity;
import com.playgroundmod.entity.ModEntities;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Choice;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Props;
import com.playgroundmod.game.Step;
import com.playgroundmod.net.Net;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.List;

/**
 * Season 1 is won. You're dumped on a street with a fortune, and a car that's waiting for you.
 * You drive back to the subway to find the man in the grey suit... and he's expecting you.
 * The van, the gas: you're dragged into Season 2.
 */
public class HomecomingStep extends Step {
    private BlockPos street;
    private CarEntity car;
    private StaffEntity gentleman;
    private boolean driving, arrived;

    @Override
    public void begin() {
        street = Transitions.street(s);
        long won = s.pot;
        s.flags.putLong("won_s1", won);
        Vec3d start = Vec3d.of(street).add(140.5, 1, 115.5);
        Vec3d curb = StreetSet.curb(street);
        for (ServerPlayerEntity p : s.players()) {
            p.getInventory().clear();
            s.teleport(p, start, 90, 0);
        }
        car = s.prop(ModEntities.CAR.create(s.world));
        car.refreshPositionAndAngles(start.x - 3, start.y, start.z - 2.5, 90, 0);
        s.world.spawnEntity(car);
        gentleman = s.spawnStaff(StaffEntity.GENTLEMAN, StreetSet.platform(street).add(2.2, 0, 0), 90);
        Props.text(s, curb.add(0, 6, 0), Text.literal("▼ SUBWAY").formatted(Formatting.AQUA, Formatting.BOLD), 3f, 0x60000000);
        s.clearHud();
        s.hud().putInt("time", 18000);
        s.markHud();

        Cutscene c = new Cutscene()
                .hold(start.add(0, 2, 0), start.add(1, 2, 0), 70).black()
                .title("WINNER", "Player " + s.playerTag())
                .shot(start.add(-2, 12, -8), start.add(-1, 3, -4), start, start, 150).fadeIn(40)
                .say("", Cast.CROWD, "They dropped you on the pavement with a sack over your head and a bank card in your pocket.")
                .say("Bank", Cast.PA, String.format("Balance: %,d.", won))
                .follow(car, new Vec3d(-5, 2.2, 4), 0.8, 130)
                .say("", Cast.CROWD, "A car is idling at the curb. Keys inside. A playing card on the seat: a heart.")
                .say("", Cast.CROWD, "On the back, in pencil: the subway station where it started. He'll be there.");
        s.playCutscene(c, () -> {
            driving = true;
            s.hud().putString("game", "HOMECOMING");
            s.hud().putString("objective", "Get in the car (right-click) and drive to the subway on Main Street. W/S throttle, A/D steer.");
            s.markHud();
        });
    }

    @Override
    public void tick() {
        if (!driving || arrived) return;
        Vec3d curb = StreetSet.curb(street);
        if (t % 8 == 0) {
            for (int y = 0; y < 30; y += 2) s.world.spawnParticles(ParticleTypes.END_ROD, curb.x, curb.y + y, curb.z, 1, 0.1, 0.4, 0.1, 0.0);
        }
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (p.getPos().squaredDistanceTo(curb) < 9 * 9) {
                arrived = true;
                p.stopRiding();
                meetGentleman();
                return;
            }
        }
    }

    private void meetGentleman() {
        Vec3d plat = StreetSet.platform(street);
        s.teleportPlayers(plat, -90);
        s.hud().remove("objective");
        s.markHud();
        Cutscene c = new Cutscene()
                .shot(plat.add(-6, 1.6, -2.5), plat.add(-2, 1.6, -1.5), plat.add(2, 1.4, 0), plat.add(2, 1.6, 0), 120).fadeIn(20)
                .lookAt(gentleman, 1.6)
                .say("The Gentleman", Cast.GENTLEMAN, "There you are. The winners always come back to find me. Every single one.")
                .say("The Gentleman", Cast.GENTLEMAN, "You want to know who runs it. I can't tell you. But I can let you play again.");
        s.playCutscene(c, () -> {
            ServerPlayerEntity p = s.player();
            if (p == null) { dragged(); return; }
            Choice.ask(p, "THE GENTLEMAN'S GAME", "One more card. Red, or black?\nIf you win, he tells you where the island is.",
                    List.of("♥ Red", "♠ Black", "Walk away"), 0, i -> {
                        s.flags.putInt("homecoming_choice", i);
                        dragged();
                    });
        });
    }

    private void dragged() {
        Vec3d plat = StreetSet.platform(street);
        boolean walked = s.flags.getInt("homecoming_choice") == 2;
        Cutscene c = new Cutscene();
        if (walked) {
            c.hold(plat.add(-1.2, 1.7, 1.6), plat.add(2.2, 1.6, 0), 120).lookAt(gentleman, 1.6)
                    .say("The Gentleman", Cast.GENTLEMAN, "Walking away? Oh, no. You already said yes. You said it a year ago.");
        } else {
            c.hold(plat.add(-1.2, 1.7, 1.6), plat.add(2.2, 1.6, 0), 120).lookAt(gentleman, 1.6)
                    .say("The Gentleman", Cast.GENTLEMAN, "...Wrong. It's always wrong, against the house.")
                    .during(60, () -> { s.ui("snap", new net.minecraft.nbt.NbtCompound()); s.sound(ModSounds.STING, 0.5f, 1.6f); });
        }
        c.hold(plat.add(-2.5, 1.6, -1), plat.add(0, 1.4, 0), 60)
                .say("", Cast.CROWD, "Hands on your shoulders from behind. A cloth over your mouth. Sweet-smelling.")
                .shake(0.6f).fadeOut(30)
                .hold(plat, plat.add(1, 0, 0), 100).black()
                .title("SEASON TWO", "You're dragged back in.");
        s.playCutscene(c, this::finish);
    }

    @Override
    public void cleanup() {
        for (ServerPlayerEntity p : s.players()) {
            p.stopRiding();
            Net.send(p, "choice_close");
            if (p.isSpectator()) p.changeGameMode(GameMode.ADVENTURE);
        }
    }
}
