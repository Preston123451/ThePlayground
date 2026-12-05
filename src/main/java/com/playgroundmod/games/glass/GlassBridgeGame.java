package com.playgroundmod.games.glass;

import com.playgroundmod.ModSounds;
import com.playgroundmod.Playground;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Choice;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Props;
import com.playgroundmod.game.Session;
import com.playgroundmod.games.story.Transitions;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Game 5: Glass Stepping Stones. Eighteen rows of paired panes over a black drop. One pane of each pair is
 * tempered; the other shatters. You cross in the order of your vest number. Whoever is at the front has to
 * guess; everyone behind learns from the guesses. The clock pushes; so do the people behind you.
 * <pre>
 * Geometry (relative to origin, bridge surface y=0, walkers stand at y=1):
 *   start platform x 12..26, z -10..4      row r panes: z 7+3r..8+3r, left x 17..18, right x 20..21
 *   end platform   x 12..26, z 61..72      hall x 0..40, z -16..80, y -50..30 (dark), VIP gallery at x 33..39
 * </pre>
 */
public class GlassBridgeGame extends Game {
    public static final Block TEMPERED = registerGlass("tempered_glass", false);
    public static final Block FRAGILE = registerGlass("fragile_glass", true);

    private static Block registerGlass(String name, boolean fragile) {
        Block b = Registry.register(Registries.BLOCK, Playground.id(name), new BridgeGlassBlock(fragile,
                AbstractBlock.Settings.create().mapColor(MapColor.CLEAR).strength(-1f, 3600000f).sounds(BlockSoundGroup.GLASS)
                        .nonOpaque().dropsNothing().allowsSpawning(Blocks::never).solidBlock(Blocks::never)
                        .suffocates(Blocks::never).blockVision(Blocks::never)));
        Registry.register(Registries.ITEM, Playground.id(name), new BlockItem(b, new Item.Settings()));
        return b;
    }

    public static void commonInit() {}

    static final int ROWS = 18, END_Z = 61, LEFT_X = 17, RIGHT_X = 20;
    static final int TIME = 150;

    private boolean[] safeLeft = new boolean[ROWS];
    /** -1 unknown, 0 = left is safe, 1 = right is safe. */
    private final int[] known = new int[ROWS];

    private final List<ContestantEntity> npcs = new ArrayList<>();
    private final Map<ContestantEntity, Integer> vest = new HashMap<>();
    private final Map<UUID, Integer> playerVest = new HashMap<>();
    private final Map<ContestantEntity, Integer> row = new HashMap<>();
    private final Map<ContestantEntity, Hop> hops = new HashMap<>();
    private final Map<ContestantEntity, Integer> cooldown = new HashMap<>();
    private final Map<ContestantEntity, Integer> hesitate = new HashMap<>();
    private final Map<ContestantEntity, Integer> blocked = new HashMap<>();
    private final Set<ContestantEntity> doneNpcs = new HashSet<>();
    private final Set<UUID> safePlayers = new HashSet<>();
    private final Map<UUID, Integer> playerRowSince = new HashMap<>();
    private final Map<UUID, Integer> playerLastRow = new HashMap<>();
    private boolean playing, collapsing, over;
    private int collapseT;
    private final Set<String> said = new HashSet<>();

    private record Hop(Vec3d from, Vec3d to, int dur, int[] t) {}

    @Override public String title() { return "Glass Stepping Stones"; }
    @Override public String rules() { return "Cross in vest order. One pane in each pair is tempered glass. The other is not."; }

    @Override
    public int voidY() {
        return origin.getY() - 5;
    }

    // ------------------------------------------------------------------ build

    private void build() {
        Arena a = new Arena(s.world, origin);
        a.clear(-1, -51, -17, 41, 31, 81);
        BlockState black = Blocks.BLACK_CONCRETE.getDefaultState();
        BlockState dark = Blocks.GRAY_CONCRETE.getDefaultState();
        a.room(0, -50, -16, 40, 30, 80, black, black, black);
        // Distant floor lights so the drop reads as deep.
        for (int x = 4; x < 40; x += 7)
            for (int z = -12; z < 80; z += 9)
                a.set(x + (z % 2), -50, z, Blocks.SEA_LANTERN.getDefaultState());
        // Wall light strips and a dim band at bridge level.
        for (int z = -16; z <= 80; z++) {
            if (z % 4 == 0) {
                a.set(0, 2, z, ModBlocks.NEON_TEAL.getDefaultState());
                a.set(40, 2, z, ModBlocks.NEON_TEAL.getDefaultState());
            }
            a.set(0, -20, z, dark);
            a.set(40, -20, z, dark);
        }
        // Platforms.
        BlockState conc = ModBlocks.FACILITY_CONCRETE.getDefaultState();
        a.fill(12, -1, -10, 26, 0, 4, conc);
        a.fill(12, -1, END_Z, 26, 0, END_Z + 11, conc);
        a.fill(12, 0, 4, 16, 0, 4, ModBlocks.COURT_LINE.getDefaultState());
        a.fill(22, 0, 4, 26, 0, 4, ModBlocks.COURT_LINE.getDefaultState());
        a.fill(12, 1, -10, 12, 1, 4, Blocks.IRON_BARS.getDefaultState());
        a.fill(26, 1, -10, 26, 1, 4, Blocks.IRON_BARS.getDefaultState());
        a.fill(12, 1, END_Z, 12, 1, END_Z + 11, Blocks.IRON_BARS.getDefaultState());
        a.fill(26, 1, END_Z, 26, 1, END_Z + 11, Blocks.IRON_BARS.getDefaultState());
        // Exit door at the far end.
        a.fill(16, 1, 80, 22, 6, 80, ModBlocks.FACILITY_DOOR.getDefaultState());
        // Rows of panes, chains, and spotlights.
        for (int r = 0; r < ROWS; r++) {
            int z = paneZ(r);
            placePane(a, r, 0, safeLeft[r] ? TEMPERED : FRAGILE);
            placePane(a, r, 1, safeLeft[r] ? FRAGILE : TEMPERED);
            for (int y = 4; y < 30; y++) {
                a.set(LEFT_X - 1, y, z, Blocks.CHAIN.getDefaultState());
                a.set(RIGHT_X + 2, y, z + 1, Blocks.CHAIN.getDefaultState());
            }
            if (r % 2 == 0) a.set(19, 30, z, ModBlocks.CEILING_LIGHT.getDefaultState());
        }
        // VIP gallery.
        a.fill(33, 6, 20, 39, 6, 44, ModBlocks.GOLD_PANEL.getDefaultState());
        a.fill(33, 7, 20, 33, 11, 44, Blocks.TINTED_GLASS.getDefaultState());
        a.fill(33, 12, 20, 39, 12, 44, ModBlocks.GOLD_PANEL.getDefaultState());
        for (int z = 22; z < 44; z += 5) a.set(39, 11, z, Blocks.GLOWSTONE.getDefaultState());
    }

    private static int paneZ(int r) { return 7 + r * 3; }

    private void placePane(Arena a, int r, int side, Block b) {
        int x = side == 0 ? LEFT_X : RIGHT_X, z = paneZ(r);
        a.fill(x, 0, z, x + 1, 0, z + 1, b.getDefaultState());
    }

    private boolean paneIntact(int r, int side) {
        int x = side == 0 ? LEFT_X : RIGHT_X;
        return !s.world.getBlockState(bp(x, 0, paneZ(r))).isAir() || !s.world.getBlockState(bp(x + 1, 0, paneZ(r) + 1)).isAir();
    }

    private Vec3d paneCenter(int r, int side) {
        return at((side == 0 ? LEFT_X : RIGHT_X) + 1.0, 1, paneZ(r) + 1.0);
    }

    private Vec3d endSpot(int i) {
        return at(14.5 + (i % 6) * 2, 1, END_Z + 4.5 + (i / 6) * 1.6);
    }

    private Vec3d startSpot(int k) {
        return at(14.5 + (k % 5) * 2.2, 1, 2.5 - (k / 5) * 1.7);
    }

    /** Fragile glass under something: break the whole pane (connected fragile blocks at this height). */
    public static void shatter(ServerWorld world, BlockPos pos) {
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        q.add(pos);
        while (!q.isEmpty() && seen.size() < 9) {
            BlockPos p = q.poll();
            if (!seen.add(p) || !world.getBlockState(p).isOf(FRAGILE)) continue;
            world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
            world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.GLASS.getDefaultState()),
                    p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 30, 0.4, 0.2, 0.4, 0.2);
            world.spawnParticles(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 0.4, p.getZ() + 0.5, 4, 0.4, 0.1, 0.4, 0.02);
            for (var d : net.minecraft.util.math.Direction.Type.HORIZONTAL) q.add(p.offset(d));
        }
        if (seen.size() > 0) {
            world.playSound(null, pos, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.BLOCKS, 3.0f, 0.6f);
            world.playSound(null, pos, SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.BLOCKS, 2.0f, 0.9f);
        }
    }

    // ------------------------------------------------------------------ begin

    @Override
    public void begin() {
        for (int r = 0; r < ROWS; r++) { safeLeft[r] = s.rng.nextBoolean(); known[r] = -1; }
        build();
        s.forceLoad(at(0, 0, -16), at(40, 0, 80));
        hudHeader(5);
        s.hud().putInt("time", 18000);
        s.markHud();

        List<ServerPlayerEntity> ps = s.players();
        int total = s.roster.size() + ps.size();
        int k = 0;
        for (ServerPlayerEntity p : ps) {
            s.dress(p);
            s.teleport(p, startSpot(k++), 0, 0);
        }
        final int off = k;
        npcs.addAll(s.spawnAll(i -> startSpot(off + i), 0));
        for (ContestantEntity c : npcs) { c.frozen = true; row.put(c, -1); }
        for (int i = 0; i < 3; i++) s.spawnStaff(StaffEntity.VIP, at(36.5, 7, 24.5 + i * 7), 90);
        s.spawnGuard(at(14, 1, -8), 0, 0);
        s.spawnGuard(at(24, 1, -8), 0, 0);
        s.spawnGuard(at(19, 1, END_Z + 9), 180, 2);
        Props.sign(s, at(19.5, 6, 4.2), 180, Text.literal("18").formatted(Formatting.WHITE, Formatting.BOLD), 6f, 0);

        Vec3d mid = at(19.5, 1, 35);
        Vec3d start = at(19.5, 1, 0);
        Cutscene intro = new Cutscene()
                .shot(at(19.5, 18, 90), at(19.5, 12, 70), start, mid, 150).fadeIn(30)
                .title("GAME 5", title())
                .shot(at(26, -6, 30), at(14, -4, 40), at(19, 0, 30), at(19, 0, 44), 140)
                .say("Masked Manager", Cast.GUARD, "Eighteen pairs of glass. In each pair, one pane is tempered glass, strong enough to hold two players.")
                .say("Masked Manager", Cast.GUARD, "The other is ordinary glass.")
                .during(90, () -> s.sound(ModSounds.STING, 0.7f, 0.6f))
                .shot(at(30, 9, 30), at(30, 9, 34), at(36, 9, 30), at(36, 9, 34), 100)
                .say("", Cast.CROWD, "Behind dark glass, people in gold masks are already placing bets.")
                .shot(start.add(-6, 4, 10), start.add(6, 4, 10), start, start, 140)
                .say("Masked Manager", Cast.GUARD, "You will cross in the order of your number. You have " + TIME + " seconds.")
                .say("Masked Manager", Cast.GUARD, "Players who have not crossed when time runs out will be eliminated.")
                .fadeOut(15);
        s.playCutscene(Transitions.march(s, "GAME 5"), () -> {
            int j = 0;
            for (ServerPlayerEntity p : s.players()) s.teleport(p, startSpot(j++), 0, 0);
            s.playCutscene(intro, () -> chooseVests(total));
        });
    }

    private void chooseVests(int total) {
        List<ServerPlayerEntity> ps = s.players();
        ServerPlayerEntity owner = s.player();
        LinkedHashSet<Integer> opts = new LinkedHashSet<>();
        for (int i = 0; i < 6; i++) opts.add(Math.max(1, Math.round(1 + i * (total - 1) / 5f)));
        List<Integer> nums = new ArrayList<>(opts);
        List<String> labels = new ArrayList<>();
        for (int n : nums) labels.add("Vest " + n);
        if (owner == null) { assignVests(total, -1); return; }
        Choice.ask(owner, "GAME 5 · GLASS STEPPING STONES",
                "Pick a number. Number 1 crosses first and guesses every pane.\nThe last numbers learn from everyone else's mistakes... if there's time left.",
                labels, 20, i -> assignVests(total, i < 0 ? nums.get(s.rng.nextInt(nums.size())) : nums.get(i)));
    }

    private void assignVests(int total, int ownerVest) {
        List<Integer> pool = new ArrayList<>();
        for (int i = 1; i <= total; i++) pool.add(i);
        if (ownerVest > 0) pool.remove(Integer.valueOf(ownerVest));
        Collections.shuffle(pool, new java.util.Random(s.rng.nextLong()));
        int idx = 0;
        for (ServerPlayerEntity p : s.players()) {
            int v = p.getUuid().equals(s.owner) && ownerVest > 0 ? ownerVest : pool.remove(0);
            playerVest.put(p.getUuid(), v);
        }
        for (ContestantEntity c : npcs) vest.put(c, pool.isEmpty() ? 99 + idx++ : pool.remove(0));
        // Line everyone up in order.
        for (ServerPlayerEntity p : s.players()) s.teleport(p, startSpot(playerVest.get(p.getUuid()) - 1), 0, 0);
        for (ContestantEntity c : npcs) {
            Vec3d v = startSpot(vest.get(c) - 1);
            c.refreshPositionAndAngles(v.x, v.y, v.z, 0, 0);
        }
        int pv = playerVest.getOrDefault(s.owner, 0);
        s.title("VEST " + pv, pv <= 3 ? "You go first. Good luck." : pv >= total - 2 ? "You go last. Watch the clock." : "Watch the ones in front of you.", 60);
        startTimer(TIME);
        playing = true;
        s.hud().putString("objective", "Cross the bridge. Jump from pane to pane. Learn from the people in front of you.");
        s.hud().putString("info", "Your vest: " + pv + " of " + total);
        s.markHud();
        ContestantEntity dev = s.npcNamed("Dev");
        if (dev != null) s.say("Dev", Cast.FRIEND, "Tempered glass doesn't look different. But it might catch the light differently. Maybe.", 90);
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        if (over) return;
        if (collapsing) { tickCollapse(); return; }
        tickHops();
        killFallen();
        if (!playing) return;
        if (timerTick()) { timeUp(); return; }
        updateKnowledge();
        tickPlayers();
        tickNpcs();
        if (allResolved()) endGame();
    }

    private void updateKnowledge() {
        for (int r = 0; r < ROWS; r++) {
            if (known[r] >= 0) continue;
            int fragileSide = safeLeft[r] ? 1 : 0;
            if (!paneIntact(r, fragileSide)) known[r] = 1 - fragileSide;
        }
    }

    /** Row from a position: -1 start platform, 0..17 panes, ROWS end platform, -2 in a gap/unknown. */
    private int rowAt(Vec3d p) {
        double z = p.z - origin.getZ();
        if (z < 6.5) return -1;
        if (z >= END_Z - 0.3) return ROWS;
        int r = (int) Math.floor((z - 7) / 3);
        if (r < 0 || r >= ROWS) return -2;
        double inRow = z - paneZ(r);
        return inRow >= -0.3 && inRow <= 2.3 ? r : -2;
    }

    private int sideAt(Vec3d p) {
        return p.x - origin.getX() < 19.5 ? 0 : 1;
    }

    private void tickPlayers() {
        for (ServerPlayerEntity p : s.activePlayers()) {
            UUID u = p.getUuid();
            if (safePlayers.contains(u)) continue;
            int r = rowAt(p.getPos());
            if (p.isOnGround() && r >= 0 && r < ROWS && Math.abs(p.getY() - (origin.getY() + 1)) < 0.6) {
                int side = sideAt(p.getPos());
                boolean tempered = safeLeft[r] == (side == 0);
                if (tempered && known[r] < 0) known[r] = side;
            }
            if (r == ROWS && p.isOnGround() && p.getY() > origin.getY()) {
                safePlayers.add(u);
                s.title("SAFE", "You crossed.", 50);
                s.sound(ModSounds.BELL, 1f, 1.3f);
                s.hud().putString("objective", "You made it. Watch the rest.");
                s.markHud();
            }
            if (r != -2) {
                Integer last = playerLastRow.get(u);
                if (last == null || r != last) { playerLastRow.put(u, r); playerRowSince.put(u, t); }
            }
        }
    }

    private int playerRow(ServerPlayerEntity p) {
        return playerLastRow.getOrDefault(p.getUuid(), -1);
    }

    /** Everyone still crossing, in vest order. Entries are ContestantEntity or ServerPlayerEntity. */
    private List<Object> crossingOrder() {
        List<Object[]> l = new ArrayList<>();
        for (ContestantEntity c : npcs) if (c.isAlive() && !doneNpcs.contains(c) && !Session.marked(c)) l.add(new Object[]{c, vest.get(c)});
        for (ServerPlayerEntity p : s.activePlayers()) if (!safePlayers.contains(p.getUuid())) l.add(new Object[]{p, playerVest.getOrDefault(p.getUuid(), 99)});
        l.sort((a, b) -> Integer.compare((Integer) a[1], (Integer) b[1]));
        List<Object> out = new ArrayList<>();
        for (Object[] o : l) out.add(o[0]);
        return out;
    }

    private int rowOf(Object o) {
        if (o instanceof ContestantEntity c) return row.getOrDefault(c, -1);
        return playerRow((ServerPlayerEntity) o);
    }

    private void tickNpcs() {
        List<Object> order = crossingOrder();
        int aheadMin = Integer.MAX_VALUE;
        Object ahead = null;
        float timePressure = timeLeft < 0 ? 1f : Math.max(0f, 1f - timeLeft / (20f * 45));
        for (Object o : order) {
            int limit = aheadMin == Integer.MAX_VALUE ? ROWS : aheadMin - 1;
            if (o instanceof ContestantEntity c && !hops.containsKey(c)) {
                int r = row.getOrDefault(c, -1);
                int cd = cooldown.getOrDefault(c, 0);
                if (cd > 0) cooldown.put(c, cd - 1);
                else if (c.isOnGround() || r == -1) {
                    int next = r + 1;
                    if (r == -1 && next <= limit && c.getZ() - origin.getZ() < 3.0) {
                        // Walk up to the edge of the platform first.
                        c.frozen = false;
                        c.goal = at(19.5 + (c.getX() - origin.getX() < 19.5 ? -1 : 1), 1, 3.6);
                        c.goalSpeed = 1.0;
                    } else if (next > limit) {
                        tickBlocked(c, ahead);
                    } else {
                        blocked.remove(c);
                        if (next >= ROWS) {
                            hop(c, endSpot(doneNpcs.size() + safePlayers.size()), ROWS);
                        } else if (known[next] >= 0) {
                            hop(c, paneCenter(next, known[next]).add(s.rng.nextGaussian() * 0.15, 0, -0.3), next);
                            cooldown.put(c, 8 + (int) ((1 - c.data.speed) * 14));
                        } else {
                            frontier(c, next, timePressure, order);
                        }
                    }
                }
            }
            int r = rowOf(o);
            if (r < aheadMin) { aheadMin = r; ahead = o; }
            if (r == aheadMin) ahead = o;
        }
    }

    /** At the edge of the unknown: hesitate, then guess. */
    private void frontier(ContestantEntity c, int next, float pressure, List<Object> order) {
        Integer h = hesitate.get(c);
        if (h == null) {
            float nerve = c.data.nerve;
            int base = (int) (25 + (1 - nerve) * 110 + s.rng.nextInt(30));
            if ("Dev".equals(c.data.name)) base += 50;
            if (nerve < 0.3f) base += 220; // frozen with fear
            base = (int) (base * (1 - pressure * 0.8f));
            hesitate.put(c, base);
            if ("Dev".equals(c.data.name) && said.add("dev" + next)) s.say("Dev", Cast.FRIEND, "Wait. Look at the reflection on that one... it's flatter. Give me a second.", 70);
            else if (nerve < 0.3f && said.add("fear" + c.getId())) s.say(c.data.display(), Cast.CROWD, "I can't. I can't do it. Please...", 60);
            return;
        }
        // Someone behind loses patience with a frozen leader.
        if (h > 150) {
            ContestantEntity behind = nextBehind(c, order);
            if (behind != null && behind.data.aggression > 0.55f && behind.squaredDistanceTo(c) < 16) {
                s.say(behind.data.display(), Cast.RIVAL, "Go! GO!", 30);
                behind.shove(c, 0.3);
                hesitate.put(c, 0);
                h = 0;
            }
        }
        if (h > 0) { hesitate.put(c, h - 1); return; }
        hesitate.remove(c);
        double acc = "Dev".equals(c.data.name) ? 0.78 : 0.5;
        int correct = safeLeft[next] ? 0 : 1;
        int side = s.rng.nextDouble() < acc ? correct : 1 - correct;
        hop(c, paneCenter(next, side), next);
        cooldown.put(c, 10);
    }

    private ContestantEntity nextBehind(Object who, List<Object> order) {
        int i = order.indexOf(who);
        for (int j = i + 1; j < order.size(); j++) if (order.get(j) instanceof ContestantEntity c && !hops.containsKey(c)) return c;
        return null;
    }

    /** An NPC can't advance because someone ahead is in the way. If that someone is you, they get impatient. */
    private void tickBlocked(ContestantEntity c, Object ahead) {
        if (!(ahead instanceof ServerPlayerEntity p)) return;
        int since = playerRowSince.getOrDefault(p.getUuid(), t);
        int stuck = t - since;
        int r = row.getOrDefault(c, -1);
        if (rowOf(p) - r > 1 || c.squaredDistanceTo(p) > 4.5 * 4.5) return;
        float ag = c.data.aggression;
        int warnAt = ag > 0.6f ? 140 : 260, shoveAt = ag > 0.6f ? 220 : 420;
        if (stuck == warnAt && said.add("warn" + c.getId() + "_" + since)) {
            s.say(c.data.display(), Cast.RIVAL, ag > 0.6f ? "Move. Or I'll move you." : "Please... we're running out of time.", 50);
        }
        if (stuck >= shoveAt && said.add("shove" + c.getId() + "_" + since)) {
            s.say(c.data.display(), Cast.RIVAL, "Sorry. It's you or me.", 40);
            c.shove(p, 1.0);
            p.addVelocity(0, 0.25, 0.35);
            p.velocityModified = true;
            playerRowSince.put(p.getUuid(), t);
        }
    }

    private void hop(ContestantEntity c, Vec3d to, int newRow) {
        if (hops.containsKey(c)) return;
        c.frozen = true;
        c.goal = null;
        c.setNoGravity(true);
        int dur = newRow >= ROWS ? 16 : 10;
        hops.put(c, new Hop(c.getPos(), to, dur, new int[]{0}));
        row.put(c, newRow);
        float yaw = 0;
        c.setYaw(yaw);
        c.setHeadYaw(yaw);
        c.setBodyYaw(yaw);
    }

    private void tickHops() {
        List<ContestantEntity> landed = new ArrayList<>();
        for (Map.Entry<ContestantEntity, Hop> e : hops.entrySet()) {
            ContestantEntity c = e.getKey();
            Hop h = e.getValue();
            if (!c.isAlive()) { landed.add(c); continue; }
            int tt = ++h.t()[0];
            float f = Math.min(1f, tt / (float) h.dur());
            Vec3d p = h.from().lerp(h.to(), f).add(0, Math.sin(Math.PI * f) * 1.1, 0);
            c.refreshPositionAndAngles(p.x, p.y, p.z, c.getYaw(), 0);
            c.setVelocity(Vec3d.ZERO);
            if (f >= 1f) landed.add(c);
        }
        for (ContestantEntity c : landed) {
            hops.remove(c);
            c.setNoGravity(false);
            if (!c.isAlive()) continue;
            int r = row.getOrDefault(c, -1);
            if (r >= ROWS) {
                doneNpcs.add(c);
                c.frozen = true;
                continue;
            }
            if (r < 0) continue;
            int side = sideAt(c.getPos());
            boolean tempered = safeLeft[r] == (side == 0);
            if (tempered) {
                if (known[r] < 0) known[r] = side;
            } else {
                BlockPos below = BlockPos.ofFloored(c.getX(), origin.getY(), c.getZ());
                shatter(s.world, below);
                shatter(s.world, bp(side == 0 ? LEFT_X : RIGHT_X, 0, paneZ(r)));
                c.frozen = false;
                c.setPoseId(1);
                known[r] = 1 - side;
            }
        }
    }

    private void killFallen() {
        for (ContestantEntity c : s.aliveNpcs()) {
            if (c.getY() < origin.getY() - 6 && !hops.containsKey(c)) {
                c.damage(s.world.getDamageSources().outOfWorld(), 1000f);
            }
        }
    }

    private boolean allResolved() {
        for (ContestantEntity c : npcs) if (c.isAlive() && !doneNpcs.contains(c)) return false;
        for (ServerPlayerEntity p : s.activePlayers()) if (!safePlayers.contains(p.getUuid())) return false;
        return true;
    }

    private void timeUp() {
        s.say("Masked Manager", Cast.GUARD, "Time is up.", 60);
        s.sound(ModSounds.ALARM, 1f, 0.8f);
        int i = 0;
        for (ContestantEntity c : npcs) {
            if (c.isAlive() && !doneNpcs.contains(c) && row.getOrDefault(c, -1) == -1) s.eliminate(c, null, 5 + 4 * i++);
        }
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (!safePlayers.contains(p.getUuid()) && playerRow(p) < 0) {
                var g = s.nearestGuard(p);
                if (g != null) g.execute(p, 20); else s.eliminatePlayer(p, "Out of time");
            }
        }
        endGame();
    }

    private void endGame() {
        playing = false;
        stopTimer();
        s.hud().remove("objective");
        s.markHud();
        collapsing = true;
        collapseT = 0;
    }

    /** The bridge falls away, row by row, with whoever is still on it. */
    private void tickCollapse() {
        tickHops();
        killFallen();
        collapseT++;
        if (collapseT % 3 == 0) {
            int r = collapseT / 3 - 1;
            if (r < ROWS) {
                Arena a = new Arena(s.world, origin);
                for (int side = 0; side < 2; side++) {
                    int x = side == 0 ? LEFT_X : RIGHT_X;
                    if (paneIntact(r, side)) {
                        for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++) {
                            BlockPos p = bp(x + dx, 0, paneZ(r) + dz);
                            s.world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.GLASS.getDefaultState()),
                                    p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 12, 0.3, 0.2, 0.3, 0.2);
                        }
                        a.fill(x, 0, paneZ(r), x + 1, 0, paneZ(r) + 1, Blocks.AIR.getDefaultState());
                        s.world.playSound(null, bp(x, 0, paneZ(r)), SoundEvents.BLOCK_GLASS_BREAK, SoundCategory.BLOCKS, 2f, 0.5f + r * 0.03f);
                    }
                }
                for (ContestantEntity c : s.aliveNpcs()) { if (!doneNpcs.contains(c)) { c.frozen = false; c.setNoGravity(false); } }
            }
        }
        if (collapseT == ROWS * 3 + 60 && !s.activePlayers().isEmpty()) {
            over = true;
            Vec3d endP = at(19.5, 1, END_Z + 5);
            int survivors = doneNpcs.size() + safePlayers.size();
            Cutscene c = new Cutscene()
                    .shot(at(19.5, 10, END_Z + 14), at(19.5, 14, END_Z + 18), at(19.5, 0, 20), at(19.5, 0, 0), 140).fadeIn(10)
                    .say("Masked Manager", Cast.GUARD, "Game 5 is over. " + survivors + (survivors == 1 ? " player has" : " players have") + " crossed.")
                    .shot(endP.add(-5, 2, 4), endP.add(5, 2, 4), endP, endP, 120)
                    .say("", Cast.CROWD, "Behind them there is nothing left. Just chains, swinging over the dark.")
                    .fadeOut(20);
            s.playCutscene(c, this::finish);
        }
    }

    @Override
    public void cleanup() {
        for (ContestantEntity c : npcs) c.setNoGravity(false);
        ServerPlayerEntity p = s.player();
        if (p != null) Choice.cancel(p);
    }
}
