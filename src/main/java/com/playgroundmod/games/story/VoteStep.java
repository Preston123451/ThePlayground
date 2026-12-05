package com.playgroundmod.games.story;

import com.playgroundmod.ModSounds;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Step;
import com.playgroundmod.item.ModItems;
import com.playgroundmod.net.Net;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * The vote under clause three. O = keep playing, X = stop the games, REBEL = pick up a rifle.
 * <p>Round 1 (Season 1): your vote is the deciding one. X sends everyone home... for a while.
 * Rounds 2-4 (Season 2): O always edges it out. In round 4 the Sergeant is going to fight no matter how it ends.
 */
public class VoteStep extends Step {
    private final int round;
    private BlockPos dorm;
    private DisplayEntity.TextDisplayEntity board;
    private int playerChoice = -1;
    private int tallyO, tallyX, targetO, targetX;
    private boolean tallying;
    private int phase;

    public VoteStep(int round) {
        this.round = round;
    }

    @Override
    public void begin() {
        dorm = Transitions.dorm(s);
        DormSet.buildJar(new com.playgroundmod.game.Arena(s.world, dorm), s.pot);
        Vec3d mid = DormSet.center(dorm);
        for (ServerPlayerEntity p : s.players()) {
            s.dress(p);
            s.teleport(p, mid.add(0, 0, 6), 180, 0);
        }
        s.spawnAll(i -> mid.add((i % 10 - 4.5) * 1.6, 0, 4 + (i / 10) * 1.8), 180);
        Vec3d balc = DormSet.balcony(dorm);
        StaffEntity host = s.season >= 2 ? s.spawnStaff(StaffEntity.CONDUCTOR, balc, 180) : null;
        if (host == null) s.spawnGuard(balc, 180, 2);
        s.spawnGuard(balc.add(-3, 0, 0), 180, 0);
        s.spawnGuard(balc.add(3, 0, 0), 180, 0);
        board = com.playgroundmod.game.Props.text(s, balc.add(0, 5.2, 0.6),
                Text.literal("O  0   :   0  X").formatted(Formatting.WHITE, Formatting.BOLD), 3.2f, 0x90101010);
        s.clearHud();
        s.hud().putString("game", "THE VOTE");
        s.hud().putString("info", "Survivors: " + (s.roster.size() + s.activePlayers().size()) + " · Prize: " + String.format("%,d", s.pot));
        s.markHud();

        String speaker = host != null ? "The Conductor" : "Masked Manager";
        int color = host != null ? Cast.CONDUCTOR : Cast.GUARD;
        Cutscene c = new Cutscene()
                .shot(mid.add(-10, 8, 18), mid.add(-4, 6, 14), balc, balc, 130).fadeIn(20)
                .say(speaker, color, round == 1
                        ? "Under clause three, the games may end by a majority vote. We will now vote."
                        : "As promised: after each game, a vote. Those who wish to leave may share the prize... if the majority agrees.");
        if (round >= 3) {
            ContestantEntity sarge = s.npcNamed("Sergeant Okafor");
            if (sarge != null) c.hold(sarge.getPos().add(2, 1.8, -2.5), sarge.getPos().add(0, 1.5, 0), 140).lookAt(sarge, 1.6)
                    .say("Sergeant Okafor", Cast.FRIEND, round == 4
                            ? "Tonight, when they come to count us, I take the guard's rifle. If you're with me, vote REBEL."
                            : "They let us vote so we think it's fair. It isn't. When I move, be ready.");
        }
        c.shot(mid.add(0, 3, 14), mid.add(0, 4, 10), balc.add(0, 4, 0), balc.add(0, 5, 0), 60)
                .say("Loudspeaker", Cast.PA, "Players, cast your vote.");
        s.playCutscene(c, () -> {
            phase = 1;
            NbtCompound n = new NbtCompound();
            n.putInt("round", round);
            n.putBoolean("rebel", true);
            n.putString("hint", round == 1 ? "The vote is tied. Yours decides it." : round == 4 ? "The Sergeant is waiting for your answer." : "");
            s.ui("vote", n);
        });
    }

    public void onVote(ServerPlayerEntity p, int choice) {
        if (phase != 1) return;
        playerChoice = choice;
        phase = 2;
        int voters = s.roster.size() + s.activePlayers().size();
        boolean xWins;
        if (choice == 2) {
            rebel();
            return;
        }
        if (round == 1) xWins = choice == 1;
        else xWins = false;
        int half = voters / 2;
        if (xWins) { targetX = half + 1; targetO = voters - targetX; }
        else { targetO = half + 1; targetX = voters - targetO; }
        s.flags.putInt("vote_" + round, choice);
        tallying = true;
        t = 0;
    }

    @Override
    public void tick() {
        if (!tallying) return;
        if (t % 3 == 0 && (tallyO < targetO || tallyX < targetX)) {
            boolean o = tallyX >= targetX || (tallyO < targetO && s.rng.nextFloat() < (float) (targetO - tallyO) / ((targetO - tallyO) + (targetX - tallyX)));
            if (o) tallyO++; else tallyX++;
            s.sound(ModSounds.DRUM, 0.4f, o ? 1.3f : 0.8f);
            updateBoard();
            NbtCompound n = new NbtCompound();
            n.putInt("o", tallyO);
            n.putInt("x", tallyX);
            s.ui("vote_tally", n);
        }
        if (tallyO >= targetO && tallyX >= targetX && t > 20) {
            tallying = false;
            resolve(tallyX > tallyO);
        }
    }

    private void updateBoard() {
        if (board == null) return;
        NbtCompound n = new NbtCompound();
        board.writeNbt(n);
        n.putString("text", Text.Serialization.toJsonString(Text.literal("O  " + tallyO + "   :   " + tallyX + "  X")
                .formatted(Formatting.WHITE, Formatting.BOLD), s.world.getRegistryManager()));
        board.readNbt(n);
    }

    private void resolve(boolean xWon) {
        s.ui("vote_close", new NbtCompound());
        Vec3d mid = DormSet.center(dorm);
        Vec3d balc = DormSet.balcony(dorm);
        if (xWon) {
            s.title("X", "The games are suspended.", 60);
            Vec3d street = Vec3d.of(Transitions.street(s)).add(44, 1, 30);
            Cutscene c = new Cutscene()
                    .hold(mid.add(0, 6, 14), balc, 100)
                    .say("Masked Manager", Cast.GUARD, "The majority has voted to stop. You will be returned to where you were found. Your debts go with you.")
                    .fadeOut(30)
                    .hold(street.add(0, 8, -10), street.add(20, 2, 20), 120).fadeIn(30)
                    .during(0, () -> s.teleportPlayers(street.add(0, 0, 4), 0))
                    .title("TWELVE DAYS LATER", "")
                    .say("", Cast.CROWD, "The bank called. The landlord called. Tomas called: he had a new card, too.")
                    .say("", Cast.CROWD, "Out here, nobody gives you a fair chance. In there, at least everyone plays by the same rules.")
                    .hold(street.add(0, 1.6, 0), street.add(5, 1.6, 0), 90).black()
                    .say("Phone", Cast.PA, "Would you like to play again?")
                    .title("O", "")
                    .during(80, () -> s.teleportPlayers(mid.add(0, 0, 6), 180));
            s.playCutscene(c, this::finish);
        } else {
            s.title("O", round == 1 ? "The games continue." : "The games continue. Narrowly.", 60);
            Cutscene c = new Cutscene().hold(mid.add(0, 6, 14), balc.add(0, 3, 0), 80);
            if (round >= 2) {
                ContestantEntity lucky = s.npcNamed("Lucky");
                if (lucky != null) c.hold(lucky.getPos().add(2, 1.8, 2), lucky.getPos().add(0, 1.4, 0), 80).lookAt(lucky, 1.5)
                        .say("Lucky", Cast.RIVAL, "O! O, baby! What did I tell you? We're all getting rich!");
            }
            if (round == 4) {
                c.hold(mid.add(-8, 10, 10), mid, 140).fadeOut(30)
                        .say("", Cast.CROWD, "That night, the Sergeant goes without you. You hear it start: shouting, then rifles.")
                        .say("", Cast.CROWD, "You stay in your bunk with your hands over your ears until it stops.");
                s.flags.putBoolean("stayed_out", true);
            }
            s.playCutscene(c, this::finish);
        }
    }

    private void rebel() {
        s.ui("vote_close", new NbtCompound());
        s.flags.putBoolean("rebelled", true);
        s.flags.putString("resume", s.nextStepId());
        Vec3d mid = DormSet.center(dorm);
        ContestantEntity sarge = s.npcNamed("Sergeant Okafor");
        ContestantEntity ally = sarge != null ? sarge : s.npcNamed("Tomas");
        Cutscene c = new Cutscene()
                .hold(mid.add(0, 3, 12), DormSet.balcony(dorm), 50)
                .say("", Cast.YOU, "You don't raise an O or an X. You stand up.")
                .during(30, () -> {
                    s.sound(ModSounds.ALARM, 1f, 1f);
                    for (ServerPlayerEntity p : s.players()) {
                        p.getInventory().insertStack(new ItemStack(ModItems.GUARD_RIFLE));
                        p.getInventory().insertStack(new ItemStack(ModItems.RIFLE_MAGAZINE, 4));
                    }
                });
        if (ally != null) c.hold(ally.getPos().add(2, 1.8, 2), ally.getPos().add(0, 1.5, 0), 120).lookAt(ally, 1.6)
                .say(ally.data.name, Cast.FRIEND, sarge != null
                        ? "That's my answer too. Take this. We go for the control room, now, while they're counting votes."
                        : "Are you insane? ...Fine. If we're dying, we're dying on our feet.");
        c.fadeOut(20);
        s.playCutscene(c, () -> s.jumpTo("uprising"));
    }

    @Override
    public void cleanup() {
        for (ServerPlayerEntity p : s.players()) Net.send(p, "vote_close");
    }
}
