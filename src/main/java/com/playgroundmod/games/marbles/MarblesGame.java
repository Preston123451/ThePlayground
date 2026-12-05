package com.playgroundmod.games.marbles;

import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Choice;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Session;
import com.playgroundmod.games.story.Transitions;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.enums.SlabType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Game 4: Marbles. A painted village alley at sunset. Find a partner (they don't tell you why), then learn
 * you're playing against them: odd or even, ten marbles each, until one of you has all twenty.
 * The NPC reads your patterns, hides against your habits, bluffs in its "tells", and bets big when it's sure.
 * Sixteen rounds; if nobody has everything by then, you both die.
 */
public class MarblesGame extends Game {
    public static void commonInit() {}

    static final int W = 44, D = 44;
    static final int ROUNDS = 16;

    private final Map<UUID, Match> matches = new HashMap<>();
    private final List<ContestantEntity[]> pairs = new ArrayList<>();
    private ContestantEntity leftover;
    private int nextPairAt;
    private boolean playing, over;
    private int overT;

    @Override public String title() { return "Marbles"; }
    @Override public String rules() { return "Win all ten of your partner's marbles."; }

    /** One player's match against their partner. */
    private final class Match {
        final ServerPlayerEntity player;
        final ContestantEntity npc;
        final String name;
        final int color;
        final float lieRate, cunning;
        int mine = 10, theirs = 10, round = 0;
        boolean playerHides;
        final List<Integer> hiddenParity = new ArrayList<>(); // player's hides: 0 even 1 odd
        final List<Integer> guessParity = new ArrayList<>();  // player's guesses
        boolean done;
        int wait = -1;
        int pendingBet;

        Match(ServerPlayerEntity player, ContestantEntity npc) {
            this.player = player;
            this.npc = npc;
            String n = npc.data != null ? npc.data.name : "";
            this.name = npc.data != null ? npc.data.display() : "Your partner";
            switch (n) {
                case "Tomas" -> { color = Cast.FRIEND; lieRate = 0.25f; cunning = 0.55f; }
                case "Grandma Sun" -> { color = Cast.ELDER; lieRate = 0.35f; cunning = 0.8f; }
                case "Ruby" -> { color = Cast.RIVAL; lieRate = 0.62f; cunning = 0.92f; }
                default -> { color = Cast.CROWD; lieRate = 0.45f; cunning = 0.5f + (npc.data != null ? npc.data.skill * 0.35f : 0.2f); }
            }
        }

        boolean isGrandma() { return npc.data != null && npc.data.name.equals("Grandma Sun"); }
        boolean isTomas() { return npc.data != null && npc.data.name.equals("Tomas"); }
        boolean isRuby() { return npc.data != null && npc.data.name.equals("Ruby"); }

        void hud() {
            s.hud().putString("info", "You: " + mine + "   " + name + ": " + theirs + "   ·   Round " + Math.min(round, ROUNDS) + " / " + ROUNDS);
            s.markHud();
        }

        void next() {
            if (done || s.step() != MarblesGame.this) return;
            if (mine <= 0 || theirs <= 0) { finishMatch(mine > 0); return; }
            round++;
            if (round > ROUNDS) { timeUp(); return; }
            if (round == ROUNDS - 3) s.say("Loudspeaker", Cast.PA, "Four rounds remain. Players who have not won all the marbles will both be eliminated.", 90);
            hud();
            playerHides = round % 2 == 0;
            if (playerHides) askHide(); else npcHides();
        }

        // ---- the NPC hides, you guess -----------------------------------------------------------
        void npcHides() {
            int maxK = Math.min(theirs, 6);
            // Hide against the player's habits: predict their guess, hide the other parity.
            float pOddGuess = predict(guessParity);
            boolean wantOdd;
            if (s.rng.nextFloat() < cunning) wantOdd = pOddGuess < 0.5f; else wantOdd = s.rng.nextBoolean();
            // Grandma lets you win when it would kill you: she "forgets" and tells the truth.
            boolean mercy = isGrandma() && mine <= 3;
            int k = pickCount(maxK, wantOdd);
            boolean odd = k % 2 == 1;
            boolean lie = !mercy && s.rng.nextFloat() < lieRate;
            boolean claimOdd = lie != odd;
            String tell = tell(claimOdd, mercy);
            s.say(name, color, tell, 100);
            List<String> bets = betOptions(mine);
            Choice.ask(player, "GAME 4 · MARBLES", name + " holds out a closed fist.\n\"" + tell + "\"\n\nHow many marbles do you bet?",
                    bets, 25, i -> {
                        int bet = i < 0 ? 1 : parseBet(bets.get(i), mine);
                        pendingBet = bet;
                        Choice.ask(player, "GAME 4 · MARBLES", "You bet " + bet + ". Odd, or even?", List.of("Odd", "Even"), 20, g -> {
                            boolean guessOdd = g < 0 ? s.rng.nextBoolean() : g == 0;
                            guessParity.add(guessOdd ? 1 : 0);
                            boolean right = guessOdd == odd;
                            reveal(k, odd, right ? Math.min(pendingBet, theirs) : -Math.min(pendingBet, mine), true);
                        });
                    });
        }

        String tell(boolean claimOdd, boolean mercy) {
            if (mercy) return "Oh... what round is it? I forget things, dear. It's " + (claimOdd ? "odd" : "even") + ". I think it's " + (claimOdd ? "odd" : "even") + ".";
            String p = claimOdd ? "odd" : "even";
            if (isRuby()) return switch (s.rng.nextInt(3)) {
                case 0 -> "I'll be honest with you, because I like you. It's " + p + ".";
                case 1 -> "Listen to them click. That's an " + p + " sound.";
                default -> "Everybody says " + (claimOdd ? "even" : "odd") + " here. Don't be everybody.";
            };
            if (isTomas()) return s.rng.nextBoolean() ? "Don't look at me like that. It's... " + p + ". Probably." : "I'm not good at this. " + p.substring(0, 1).toUpperCase() + p.substring(1) + "? Yeah.";
            if (isGrandma()) return "When I was a girl we played this for sweets. " + p.substring(0, 1).toUpperCase() + p.substring(1) + ", I'd say.";
            return s.rng.nextBoolean() ? "It's " + p + ". Go on." : "Feel how heavy it is. " + p + ".";
        }

        // ---- you hide, the NPC guesses ----------------------------------------------------------
        void askHide() {
            int maxK = Math.min(mine, 6);
            List<String> opts = new ArrayList<>();
            for (int k = 1; k <= maxK; k++) opts.add(String.valueOf(k));
            Choice.ask(player, "GAME 4 · MARBLES", "Your turn to hide. How many marbles in your fist?\n(" + name + " will guess odd or even and bet on it.)",
                    opts, 25, i -> {
                        int k = i < 0 ? 1 + s.rng.nextInt(maxK) : i + 1;
                        boolean odd = k % 2 == 1;
                        float pOdd = predict(hiddenParity);
                        hiddenParity.add(odd ? 1 : 0);
                        boolean guessOdd = pOdd > 0.5f || (Math.abs(pOdd - 0.5f) < 0.02f && s.rng.nextBoolean());
                        float conf = Math.abs(pOdd - 0.5f) * 2;
                        int bet = Math.max(1, Math.round(theirs * (0.12f + conf * 0.7f * cunning)));
                        if (round >= ROUNDS - 4) bet = Math.max(bet, Math.min(theirs, mine)); // running out of time: all in
                        bet = Math.min(bet, theirs);
                        String line = conf > 0.4f ? "You keep doing the same thing, you know. " + (guessOdd ? "Odd" : "Even") + ". I bet " + bet + "."
                                : (guessOdd ? "Odd" : "Even") + ". " + bet + (bet == 1 ? " marble." : " marbles.");
                        if (isRuby() && conf > 0.3f) line = "Sweetheart, you're an open book. " + (guessOdd ? "Odd" : "Even") + ", and I'll take " + bet + ".";
                        s.say(name, color, line, 80);
                        boolean right = guessOdd == odd;
                        reveal(k, odd, right ? -Math.min(bet, mine) : Math.min(bet, theirs), false);
                    });
        }

        /** Probability the next value is 1 (odd), from the player's history: habit + what follows what. */
        float predict(List<Integer> h) {
            if (h.isEmpty()) return 0.45f; // people favour "even"... or say they do
            int ones = 0;
            for (int v : h) ones += v;
            float overall = (ones + 1f) / (h.size() + 2f);
            int last = h.get(h.size() - 1);
            int after = 0, afterOnes = 0;
            for (int i = 1; i < h.size(); i++) if (h.get(i - 1) == last) { after++; afterOnes += h.get(i); }
            float markov = (afterOnes + 1f) / (after + 2f);
            // Also catches strict alternation and repetition after a few rounds.
            float p = h.size() >= 3 ? 0.35f * overall + 0.65f * markov : overall;
            return p + (float) s.rng.nextGaussian() * 0.06f * (1 - cunning);
        }

        int pickCount(int maxK, boolean wantOdd) {
            List<Integer> l = new ArrayList<>();
            for (int k = 1; k <= maxK; k++) if ((k % 2 == 1) == wantOdd) l.add(k);
            if (l.isEmpty()) return 1;
            return l.get(s.rng.nextInt(l.size()));
        }

        /** delta > 0: player gains marbles. */
        void reveal(int k, boolean odd, int delta, boolean npcHid) {
            mine += delta;
            theirs -= delta;
            s.title(k + " — " + (odd ? "ODD" : "EVEN"), delta > 0 ? "You win " + delta : "You lose " + (-delta), 50);
            s.sound(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1f, delta > 0 ? 1.4f : 0.7f);
            hud();
            if (delta < 0 && npcHid && s.rng.nextFloat() < 0.5f) s.say(name, color, isRuby() ? "Never trust a smile, sweetheart." : isTomas() ? "Sorry. Sorry! I didn't— sorry." : "That's how it goes.", 50);
            wait = 55;
        }

        void tick() {
            if (wait > 0 && --wait == 0) { wait = -1; next(); }
        }

        void timeUp() {
            done = true;
            s.say("Loudspeaker", Cast.PA, "Time is up. Neither player won all of the marbles.", 70);
            GuardEntity g = s.nearestGuard(npc);
            s.eliminate(npc, g, 30);
            GuardEntity g2 = s.nearestGuard(player);
            if (g2 != null) g2.execute(player, 50); else s.eliminatePlayer(player, "Ran out of time");
        }

        void finishMatch(boolean playerWon) {
            done = true;
            s.hud().remove("info");
            s.markHud();
            Vec3d np = npc.getPos();
            Cutscene c = new Cutscene();
            if (playerWon) {
                String last;
                if (isGrandma()) last = "Take it. You were my partner. Partners share everything, even this. Don't cry, it's only a game.";
                else if (isTomas()) last = "It's okay. Hey. It's okay. You'd have done the same. ...Tell my mum it was quick, if you get out.";
                else if (isRuby()) last = "Well. I misread you. Nobody's done that in twenty years. Spend it on something stupid.";
                else last = "I don't even know your name.";
                c.hold(np.add(1.8, 1.6, -1.8), np.add(0, 1.4, 0), 160).lookAt(npc, 1.5)
                        .say(name, color, last)
                        .hold(np.add(-4, 2.5, 3), np.add(0, 1, 0), 90)
                        .during(10, () -> s.eliminate(npc, s.nearestGuard(npc), 30))
                        .say("", Cast.CROWD, "You don't turn around when the shot comes. You hear it anyway.");
                s.flags.putString("marbles_partner_lost", npc.data != null ? npc.data.name : "");
                s.playCutscene(c, () -> { s.title("YOU WIN", "Twenty marbles. One partner.", 60); playerDone(); });
            } else {
                String last = isRuby() ? "Don't take it personally. It was always going to be me." : isTomas() ? "I'm sorry. I'm so sorry. I have a kid." : isGrandma() ? "Oh, dear. Oh, my dear. Close your eyes." : "Sorry.";
                s.say(name, color, last, 80);
                GuardEntity g = s.nearestGuard(player);
                if (g != null) g.execute(player, 60); else s.eliminatePlayer(player, "Lost every marble");
            }
        }
    }

    static List<String> betOptions(int have) {
        Set<String> s = new LinkedHashSet<>();
        for (int b : new int[]{1, 2, 3, 5}) if (b <= have) s.add(String.valueOf(b));
        s.add("All " + have);
        return new ArrayList<>(s);
    }

    static int parseBet(String opt, int have) {
        return opt.startsWith("All") ? have : Integer.parseInt(opt);
    }

    // ------------------------------------------------------------------ setup

    @Override
    public void begin() {
        build();
        for (ServerPlayerEntity p : s.players()) s.dress(p);
        Vec3d plaza = at(W / 2.0, 1, 22);
        s.spawnAll(i -> at(3.5 + (i % 20) * 1.9, 1, 20.5 + (i / 20) * 1.5), 180);
        s.spawnGuard(at(13.5, 1, 1.5), 0, 0);
        s.spawnGuard(at(29.5, 1, 1.5), 0, 1);
        s.spawnGuard(at(1.5, 1, 22.5), -90, 2);
        s.spawnGuard(at(W - 1.5, 1, 22.5), 90, 0);
        s.spawnGuard(at(13.5, 1, 40.5), 180, 1);
        s.spawnGuard(at(29.5, 1, 40.5), 180, 0);
        s.clearHud();
        hudHeader(4);
        s.hud().putInt("time", 12400);
        s.markHud();
        Vec3d mid = at(W / 2.0, 1, D / 2.0);
        Cutscene intro = new Cutscene()
                .shot(mid.add(-20, 18, -20), mid.add(10, 12, -18), mid, mid, 150).fadeIn(25)
                .title("GAME 4", "")
                .say("", Cast.CROWD, "A village alley at sunset. Washing lines, street lamps, a painted sky. It smells like nobody's childhood.")
                .shot(plaza.add(-6, 3, -6), plaza.add(6, 3, -6), plaza, plaza, 140)
                .say("Loudspeaker", Cast.PA, "Each player receives a bag of ten marbles.")
                .say("Loudspeaker", Cast.PA, "For the next game, you will need a partner. Choose one now.");
        s.playCutscene(Transitions.march(s, "GAME 4"), () -> {
            s.teleportPlayers(yardPlayer(0), 180);
            s.playCutscene(intro, this::choosePartner);
        });
    }

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(-2, 0, -2, W + 2, 18, D + 2);
        for (int x = 0; x <= W; x++)
            for (int z = 0; z <= D; z++)
                a.set(x, 0, z, (x * 31 + z * 17) % 7 == 0 ? Blocks.GRAVEL.getDefaultState() : Blocks.PACKED_MUD.getDefaultState());
        // Painted sunset walls around everything.
        for (int y = 1; y <= 16; y++) {
            BlockState b = y > 10 ? ModBlocks.CLOUD_MURAL.getDefaultState() : ModBlocks.SKY_MURAL.getDefaultState();
            a.fill(0, y, 0, W, y, 0, b);
            a.fill(0, y, D, W, y, D, b);
            a.fill(0, y, 0, 0, y, D, b);
            a.fill(W, y, 0, W, y, D, b);
        }
        // Houses along two alleys (alleys run along z at x=12..15 and x=28..31, and along x at z=20..23).
        int[][] houses = {{2, 2, 10, 9}, {2, 11, 10, 18}, {2, 26, 10, 33}, {17, 2, 26, 9}, {17, 11, 26, 18},
                {17, 26, 26, 33}, {33, 2, 42, 9}, {33, 11, 42, 18}, {33, 26, 42, 33}};
        BlockState wall = ModBlocks.VILLAGE_WALL.getDefaultState();
        BlockState roof = ModBlocks.VILLAGE_ROOF.getDefaultState();
        for (int[] h : houses) {
            a.fill(h[0], 1, h[1], h[2], 4, h[3], wall);
            a.fill(h[0] + 1, 1, h[1] + 1, h[2] - 1, 4, h[3] - 1, Blocks.AIR.getDefaultState());
            // Roof: two stepped layers.
            a.fill(h[0] - 1, 5, h[1] - 1, h[2] + 1, 5, h[3] + 1, roof);
            a.fill(h[0], 6, h[1], h[2], 6, h[3], roof);
            a.fill(h[0] + 1, 7, h[1] + 1, h[2] - 1, 7, h[3] - 1, roof);
            // Door and windows.
            int dx = (h[0] + h[2]) / 2;
            a.fill(dx, 1, h[3], dx, 2, h[3], Blocks.AIR.getDefaultState());
            a.set(dx, 3, h[3], Blocks.SPRUCE_TRAPDOOR.getDefaultState());
            a.set(h[0] + 2, 3, h[3], Blocks.GLASS_PANE.getDefaultState());
            a.set(h[2] - 2, 3, h[3], Blocks.GLASS_PANE.getDefaultState());
            a.set(dx, 1, h[3] + 1, Blocks.FLOWER_POT.getDefaultState());
        }
        // Street lamps and washing lines.
        for (int z = 4; z < D - 2; z += 8) {
            lamp(a, 14, z);
            lamp(a, 30, z);
        }
        for (int x = 11; x <= 16; x++) a.set(x, 6, 10, Blocks.WHITE_CARPET.getDefaultState());
        for (int x = 27; x <= 32; x++) a.set(x, 6, 25, Blocks.PINK_CARPET.getDefaultState());
        // Low stone steps and benches where pairs sit.
        for (int i = 0; i < 8; i++) a.set(4 + i * 5, 1, 21, Blocks.SMOOTH_STONE_SLAB.getDefaultState().with(SlabBlock.TYPE, SlabType.BOTTOM));
        // The player's courtyard: a little yard by the well at the north.
        a.fill(19, 1, 36, 25, 1, 36, Blocks.COBBLESTONE_WALL.getDefaultState());
        a.fill(21, 0, 38, 23, 0, 40, Blocks.STONE_BRICKS.getDefaultState());
        a.set(22, 1, 39, Blocks.WATER_CAULDRON.getDefaultState());
    }

    private void lamp(Arena a, int x, int z) {
        a.fill(x, 1, z, x, 4, z, Blocks.DARK_OAK_FENCE.getDefaultState());
        a.set(x, 5, z, Blocks.LANTERN.getDefaultState());
    }

    private Vec3d yardPlayer(int i) { return at(20.5 + i * 3, 1, 37.5); }
    private Vec3d yardNpc(int i) { return at(20.5 + i * 3, 1, 41.5); }

    private void choosePartner() {
        ServerPlayerEntity owner = s.player();
        List<String> opts = new ArrayList<>();
        List<ContestantEntity> cands = new ArrayList<>();
        for (String n : new String[]{"Tomas", "Grandma Sun"}) {
            ContestantEntity c = s.npcNamed(n);
            if (c != null && !Session.marked(c)) { cands.add(c); opts.add(n); }
        }
        ContestantEntity stranger = s.npcNamed("Ruby");
        if (stranger == null) {
            for (ContestantEntity c : s.aliveNpcs()) if (c.data != null && !c.data.named()) { stranger = c; break; }
        }
        if (stranger != null) { cands.add(stranger); opts.add("A stranger" + (stranger.data != null && stranger.data.name.equals("Ruby") ? " (the woman with the card tricks)" : "")); }
        if (owner == null || cands.isEmpty()) { pairUp(new HashMap<>()); return; }
        final ContestantEntity fallback = cands.get(0);
        Choice.ask(owner, "GAME 4 · MARBLES", "Find a partner. Who do you walk over to?", opts, 30, i -> {
            Map<UUID, ContestantEntity> partner = new HashMap<>();
            partner.put(owner.getUuid(), i < 0 ? fallback : cands.get(i));
            pairUp(partner);
        });
    }

    private void pairUp(Map<UUID, ContestantEntity> chosen) {
        if (s.step() != this) return;
        Set<ContestantEntity> taken = new java.util.HashSet<>(chosen.values());
        List<ContestantEntity> free = new ArrayList<>();
        for (ContestantEntity c : s.aliveNpcs()) if (!taken.contains(c) && !Session.marked(c)) free.add(c);
        // Extra players get a stranger each.
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (chosen.containsKey(p.getUuid()) || free.isEmpty()) continue;
            ContestantEntity c = free.remove(free.size() - 1);
            chosen.put(p.getUuid(), c);
        }
        java.util.Collections.shuffle(free, new java.util.Random(s.rng.nextLong()));
        // Named survivors pair with strangers when possible.
        for (int i = 0; i + 1 < free.size(); i += 2) pairs.add(new ContestantEntity[]{free.get(i), free.get(i + 1)});
        if (free.size() % 2 == 1) leftover = free.get(free.size() - 1);
        // Seat everyone: pairs along the alleys facing each other.
        int k = 0;
        for (ContestantEntity[] pr : pairs) {
            double x = 13 + (k % 2) * 16 + 0.5, z = 3 + (k / 2) * 2.2;
            if (z > D - 12) { x = 4 + (k % 8) * 5; z = 22.5 + ((k / 8) % 2) * 1.0; }
            pr[0].refreshPositionAndAngles(origin.getX() + x, origin.getY() + 1, origin.getZ() + z, 90, 0);
            pr[1].refreshPositionAndAngles(origin.getX() + x + 1.8, origin.getY() + 1, origin.getZ() + z, -90, 0);
            pr[0].lookTarget = pr[1];
            pr[1].lookTarget = pr[0];
            k++;
        }
        if (leftover != null) leftover.refreshPositionAndAngles(origin.getX() + 22.5, origin.getY() + 1, origin.getZ() + 30, 0, 0);
        int i = 0;
        for (Map.Entry<UUID, ContestantEntity> e : chosen.entrySet()) {
            ServerPlayerEntity p = s.server.getPlayerManager().getPlayer(e.getKey());
            if (p == null) continue;
            ContestantEntity npc = e.getValue();
            s.teleport(p, yardPlayer(i), 0, 10);
            Vec3d np = yardNpc(i);
            npc.refreshPositionAndAngles(np.x, np.y, np.z, 180, 0);
            npc.lookTarget = p;
            npc.frozen = false;
            matches.put(p.getUuid(), new Match(p, npc));
            i++;
        }
        reveal();
    }

    private void reveal() {
        Match m = matches.values().stream().findFirst().orElse(null);
        Cutscene c = new Cutscene();
        if (m != null) {
            Vec3d np = m.npc.getPos();
            c.hold(np.add(-3, 2.2, -4), np.add(0, 1.4, 0), 150).lookAt(m.npc, 1.5)
                    .say("Loudspeaker", Cast.PA, "The fourth game is Marbles. You will play against your partner.")
                    .say("Loudspeaker", Cast.PA, "Any game is allowed. The player who takes all ten of their partner's marbles wins.");
            String react = m.isTomas() ? "Against... each other? No. No, there's got to be— we can share. Can't we share?"
                    : m.isGrandma() ? "Oh. Oh, I see. Well. Let's play nicely, then. Odd or even, like when I was little."
                    : m.isRuby() ? "Huh. And here I thought you picked me for my personality. Odd or even, then. My favourite."
                    : "...I didn't know. I swear I didn't know.";
            c.hold(np.add(1.6, 1.7, -1.6), np.add(0, 1.5, 0), 120).lookAt(m.npc, 1.6).say(m.name, m.color, react);
        }
        Vec3d mid = at(W / 2.0, 1, 12);
        c.shot(mid.add(-6, 8, -8), mid.add(6, 8, -8), mid, mid, 90)
                .say("", Cast.CROWD, "All along the alley, people who were holding hands a minute ago let go.");
        s.playCutscene(c, this::startPlay);
    }

    private void startPlay() {
        playing = true;
        nextPairAt = 160;
        s.hud().putString("objective", "Odd or even. Win all twenty marbles before the rounds run out.");
        s.markHud();
        for (Match m : matches.values()) m.next();
    }

    @Override
    public void tick() {
        if (over) { tickOver(); return; }
        if (!playing) return;
        for (Match m : matches.values()) m.tick();
        // Other pairs finish one by one, and the guards walk over.
        boolean playerDone = matches.values().stream().allMatch(m -> m.done);
        if (t >= nextPairAt && !pairs.isEmpty()) {
            ContestantEntity[] pr = pairs.remove(0);
            resolvePair(pr);
            nextPairAt = t + (playerDone ? 25 : 120 + s.rng.nextInt(160));
        }
        if (playerDone && pairs.isEmpty() && !s.activePlayers().isEmpty() && !over) endGame();
    }

    private int priority(ContestantEntity c) {
        if (c.data == null) return 0;
        return switch (c.data.name) {
            case "Viktor" -> 100;
            case "Ruby" -> 90;
            case "Tomas" -> 40;
            case "Dev" -> 30;
            case "Grandma Sun" -> 5; // she gives hers away
            default -> 10;
        };
    }

    private void resolvePair(ContestantEntity[] pr) {
        if (!pr[0].isAlive() || !pr[1].isAlive()) return;
        int a = priority(pr[0]), b = priority(pr[1]);
        float skillA = pr[0].data != null ? pr[0].data.skill : 0.5f, skillB = pr[1].data != null ? pr[1].data.skill : 0.5f;
        boolean aWins = a != b ? a > b : s.rng.nextFloat() < 0.5f + (skillA - skillB) * 0.6f;
        ContestantEntity win = aWins ? pr[0] : pr[1], lose = aWins ? pr[1] : pr[0];
        win.lookTarget = null;
        lose.setPoseId(3);
        s.eliminate(lose, null, 20);
        if (lose.data != null && lose.data.named()) s.feed(lose.data.display() + " lost every marble");
        if (win.data != null && win.data.name.equals("Viktor")) s.say("Viktor", Cast.RIVAL, "He cheated. So I took his bag. Nobody said I couldn't.", 70);
    }

    private void playerDone() {
        // nothing extra: tick notices all matches done.
    }

    private void endGame() {
        over = true;
        overT = 0;
        s.hud().remove("objective");
        s.hud().remove("info");
        s.markHud();
    }

    private void tickOver() {
        overT++;
        if (overT == 50) {
            Vec3d mid = at(W / 2.0, 1, D / 2.0);
            Cutscene c = new Cutscene()
                    .shot(mid.add(-14, 16, -18), mid.add(14, 16, -18), mid, mid, 140)
                    .say("Loudspeaker", Cast.PA, "Game four is over.")
                    .say("", Cast.CROWD, "The lamps come on in the painted village. Half the doorsteps are empty.")
                    .fadeOut(25);
            if (leftover != null && leftover.isAlive()) c.say("", Cast.CROWD, "One player was never chosen by anyone. They're still alive. Nobody looks at them.");
            s.playCutscene(c, this::finish);
        }
    }

    @Override
    public void cleanup() {
        for (ServerPlayerEntity p : s.players()) Choice.cancel(p);
    }

}
