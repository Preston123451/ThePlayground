package com.playgroundmod.games.story;

import com.playgroundmod.ModSounds;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Choice;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Roster;
import com.playgroundmod.game.Step;
import com.playgroundmod.net.Net;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/**
 * The subway platform. A man in a grey suit offers you a game of red-or-black for money.
 * Then the phone call, the van, and the gas.
 */
public class RecruitmentStep extends Step {
    private StaffEntity gentleman;
    private int round;
    private int wins;
    private boolean asking;
    private StreetSet.XVan van;
    private double vanX;
    private int vanPhase;

    @Override
    public void begin() {
        Transitions.street(s);
        s.season = 1;
        if (s.roster.size() == 0) s.roster = Roster.generate(1, 80, s.playerNumber, s.rng);
        Vec3d plat = StreetSet.platform(origin);
        s.teleportPlayers(plat, -90);
        gentleman = s.spawnStaff(StaffEntity.GENTLEMAN, plat.add(2.2, 0, 0), 90);
        gentleman.getLookControl().lookAt(plat.add(0, 1.6, 0));
        s.clearHud();
        s.hud().putInt("time", 18000);
        s.markHud();

        Vec3d city = Vec3d.of(origin).add(80, 1, 80);
        Cutscene c = new Cutscene()
                .shot(city.add(-90, 50, -90), city.add(-60, 38, -100), city, city.add(10, 0, 0), 140).fadeIn(40)
                .title("THE PLAYGROUND", "Some debts can only be paid one way.")
                .shot(plat.add(-6, 1.6, -2.5), plat.add(-3, 1.4, -2.0), plat.add(2, 1.4, 0), plat.add(2, 1.5, 0), 120)
                .say("", Cast.CROWD, "Last train. Your card was declined at the convenience store. Again.")
                .shot(plat.add(-1.2, 1.7, 1.6), plat.add(-1.0, 1.7, 1.2), plat.add(2.2, 1.6, 0), plat.add(2.2, 1.65, 0), 220)
                .lookAt(gentleman, 1.65)
                .say("The Gentleman", Cast.GENTLEMAN, "Excuse me. You look like someone whose luck is about to change.")
                .say("The Gentleman", Cast.GENTLEMAN, "Do you like games? I have a very simple one. Red, or black.")
                .say("The Gentleman", Cast.GENTLEMAN, "Guess right, I pay you a hundred thousand. Guess wrong... you pay me another way.");
        s.playCutscene(c, () -> askRound());
    }

    private void askRound() {
        ServerPlayerEntity p = s.player();
        if (p == null) return;
        asking = true;
        s.hud().putString("game", "RED OR BLACK · ROUND " + (round + 1) + " OF 3");
        s.markHud();
        Choice.ask(p, "THE GENTLEMAN'S GAME", "He fans the deck, pulls one card, and holds it face-down.\nRed, or black?",
                List.of("♥ Red", "♠ Black"), 0, this::answer);
    }

    private void answer(int pick) {
        asking = false;
        if (pick < 0) pick = s.rng.nextInt(2);
        // Round 1 is rigged (he's a professional); after that it's honest.
        boolean red = round == 0 ? pick == 1 : s.rng.nextBoolean();
        String[] ranks = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};
        String card = ranks[s.rng.nextInt(13)] + (red ? (s.rng.nextBoolean() ? " ♥" : " ♦") : (s.rng.nextBoolean() ? " ♠" : " ♣"));
        boolean win = (pick == 0) == red;
        s.title(card, win ? "You win." : "You lose.", 50);
        if (win) {
            wins++;
            s.sound(ModSounds.COIN_RAIN, 0.6f, 1.4f);
            s.say("The Gentleman", Cast.GENTLEMAN, wins == 1 ? "There it is. Your luck. Here: one hundred thousand, in cash." : "Again! You're good at this. I was right about you.", 80);
        } else {
            NbtCompound n = new NbtCompound();
            n.putFloat("strength", 1.2f);
            s.ui("snap", n);
            s.sound(ModSounds.STING, 0.5f, 1.6f);
            s.say("The Gentleman", Cast.GENTLEMAN, round == 0 ? "*He snaps the card hard against your cheek.* That's how you pay. Again?" : "*Snap.* Again?", 80);
        }
        round++;
        t = 0;
    }

    @Override
    public void tick() {
        if (asking || round == 0) return;
        if (round < 3) {
            if (t == 70) askRound();
        } else if (t == 70) {
            ending();
        }
    }

    private void ending() {
        Vec3d plat = StreetSet.platform(origin);
        Vec3d road = Vec3d.of(origin).add(64, 1, 43.5);
        vanX = -30;
        van = new StreetSet.XVan(s, Vec3d.of(origin).add(vanX, 1, 43.5));
        Cutscene c = new Cutscene()
                .shot(plat.add(-1.2, 1.7, 1.6), plat.add(-0.6, 1.7, 0.9), plat.add(2.2, 1.6, 0), plat.add(2.2, 1.6, 0), 160)
                .lookAt(gentleman, 1.55)
                .say("The Gentleman", Cast.GENTLEMAN, "You " + (wins >= 2 ? "have a gift" : "don't give up") + ". The people I work for like that.")
                .say("The Gentleman", Cast.GENTLEMAN, "There is a bigger game. Much bigger. Call the number on the card.")
                .hold(plat.add(0, 1.5, 0), plat.add(1, 1.5, 0), 140).black()
                .say("Phone", Cast.PA, "...Name and date of birth, please.")
                .say("Phone", Cast.PA, "Thank you. You have been accepted. A car will collect you at midnight on Main Street.")
                .shot(road.add(-20, 3, 8), road.add(-6, 2.2, 7), road.add(-30, 1, 0), road.add(0, 1.2, 0), 150).fadeIn(20)
                .say("", Cast.CROWD, "Midnight. A black van with no plates.")
                .during(0, () -> vanPhase = 1)
                .shot(road.add(-4, 2, 5), road.add(22, 2.6, 5), road.add(-10, 1.5, 0), road.add(20, 1.5, 0), 160).linear()
                .say("Tomas", Cast.FRIEND, "You got a card too? I'm Tomas. Delivery driver. You think it's real, the money?")
                .say("Driver", Cast.GUARD, "...")
                .shot(road.add(22, 2, 4), road.add(44, 2, 4), road.add(20, 1.5, 0), road.add(43, 1.5, 0), 120).linear()
                .say("Tomas", Cast.FRIEND, "Hey... what's that hissing? Is that ga—")
                .fadeOut(50)
                .hold(road, road.add(1, 0, 0), 80).black()
                .title("SEASON ONE", "");
        s.playCutscene(c, this::finish);
    }

    @Override
    public void cutsceneTick() {
        if (vanPhase == 0 || van == null) return;
        vanX += vanX < 54 ? 0.6 : 0.19;
        van.move(Vec3d.of(origin).add(vanX, 1, 43.5));
    }

    @Override
    public void cleanup() {
        if (s.player() != null) Choice.cancel(s.player());
        for (ServerPlayerEntity p : s.players()) Net.send(p, "choice_close");
    }
}
