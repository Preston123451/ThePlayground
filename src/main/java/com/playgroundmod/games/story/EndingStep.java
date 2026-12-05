package com.playgroundmod.games.story;

import com.playgroundmod.ModSounds;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Step;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** The end of the story, either as the last winner or as the one who burned it down. */
public class EndingStep extends Step {
    private final boolean rebel;

    public EndingStep(boolean rebel) {
        this.rebel = rebel;
    }

    @Override
    public void begin() {
        BlockPos street = Transitions.street(s);
        Vec3d plat = StreetSet.platform(street);
        Vec3d city = Vec3d.of(street).add(80, 1, 80);
        Vec3d corner = Vec3d.of(street).add(44, 1, 30);
        for (ServerPlayerEntity p : s.players()) {
            p.getInventory().clear();
            s.teleport(p, corner, 0, 0);
        }
        s.clearHud();
        s.hud().putInt("time", 18000);
        s.markHud();
        long total = s.pot + s.flags.getLong("won_s1");
        Cutscene c = new Cutscene();
        if (rebel) {
            c.hold(corner.add(0, 2, 0), corner.add(1, 2, 0), 80).black()
                    .say("", Cast.CROWD, "The control room was full of screens. Every screen was a contestant. Every contestant was a bet.")
                    .say("", Cast.CROWD, "You shot the screens out one by one. Then you opened every door on the island.")
                    .shot(city.add(-90, 60, -90), city.add(-40, 30, -100), city, city.add(10, 0, 0), 200).fadeIn(40)
                    .title("THE PLAYGROUND IS CLOSED", "")
                    .say("", Cast.CROWD, "The boats came at dawn. Nobody on them talked about the money.")
                    .say("Sergeant Okafor", Cast.FRIEND, "We did it. Whatever they build next... we'll know what to look for.");
        } else {
            StaffEntity host = s.spawnStaff(StaffEntity.CONDUCTOR, plat.add(2.2, 0, 0), 90);
            s.teleportPlayers(plat, -90);
            c.hold(plat.add(0, 2, 0), plat.add(1, 2, 0), 80).black()
                    .title("THE LAST PLAYER", "Player " + s.playerTag())
                    .shot(plat.add(-6, 1.6, -2.5), plat.add(-2, 1.6, -1.5), plat.add(2, 1.4, 0), plat.add(2, 1.7, 0), 300).fadeIn(30)
                    .lookAt(host, 1.75)
                    .say("The Conductor", Cast.CONDUCTOR, "Do you know why we play? Because out there, everyone is already playing. We only make it honest.")
                    .say("The Conductor", Cast.CONDUCTOR, "You won every game we had. Take your money. Go and live. If you can.")
                    .say("The Conductor", Cast.CONDUCTOR, "And if you ever find a card in your pocket again... you know what it means.")
                    .during(200, () -> s.sound(ModSounds.MUSIC_BOX, 0.8f, 1f))
                    .shot(city.add(-90, 60, -90), city.add(-40, 30, -100), city, city.add(10, 0, 0), 160)
                    .title("FREEDOM", String.format("Total winnings: %,d", total));
        }
        c.hold(city.add(0, 80, 0), city.add(0, 0, 1), 100).black()
                .title("THE PLAYGROUND", "Thanks for playing.")
                .hold(city.add(0, 80, 0), city.add(0, 0, 1), 100).black()
                .title("Your progress has been saved.", "Use the card to play again.");
        s.playCutscene(c, this::finish);
    }
}
