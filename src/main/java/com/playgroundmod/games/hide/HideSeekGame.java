package com.playgroundmod.games.hide;

import com.playgroundmod.ModSounds;
import com.playgroundmod.Playground;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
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
import net.minecraft.block.StairsBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterials;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Game 10: Hide and Seek. A pastel maze with locked doors and three locked exits.
 * Lots are drawn. BLUE gets a key: escape through an exit, or survive until the clock runs out.
 * RED gets a knife: kill at least one blue before the clock runs out, or be eliminated.
 * Reds are released thirty seconds after the blues. Jun is red, and he never misses.
 */
public class HideSeekGame extends Game {
    public static final Block MAZE_DOOR = new MazeDoorBlock(AbstractBlock.Settings.create().mapColor(MapColor.PINK)
            .strength(-1f, 3600000f).sounds(BlockSoundGroup.METAL).dropsNothing());
    public static final Block MAZE_EXIT = new MazeDoorBlock(AbstractBlock.Settings.create().mapColor(MapColor.CYAN)
            .strength(-1f, 3600000f).sounds(BlockSoundGroup.METAL).luminance(s -> 8).dropsNothing());
    public static final Item MAZE_KEY = new Item(new Item.Settings().maxCount(1));
    public static final Item KNIFE = new SwordItem(ToolMaterials.IRON, new Item.Settings()
            .attributeModifiers(SwordItem.createAttributeModifiers(ToolMaterials.IRON, 4, -1.8f)));

    public static void commonInit() {
        Registry.register(Registries.BLOCK, Playground.id("maze_door"), MAZE_DOOR);
        Registry.register(Registries.BLOCK, Playground.id("maze_exit"), MAZE_EXIT);
        Registry.register(Registries.ITEM, Playground.id("maze_door"), new BlockItem(MAZE_DOOR, new Item.Settings()));
        Registry.register(Registries.ITEM, Playground.id("maze_exit"), new BlockItem(MAZE_EXIT, new Item.Settings()));
        Registry.register(Registries.ITEM, Playground.id("maze_key"), MAZE_KEY);
        Registry.register(Registries.ITEM, Playground.id("knife"), KNIFE);
    }

    static final int NC = 11, CELL = 4, SIZE = NC * CELL; // maze spans 0..44
    static final int TIME = 240, RELEASE = 30;

    private boolean[][] eastOpen = new boolean[NC][NC], southOpen = new boolean[NC][NC];
    private final List<int[]> deadEnds = new ArrayList<>();
    private boolean playerRed;
    private boolean started, released, over;
    private int playT;
    private final Set<ContestantEntity> blues = new HashSet<>(), reds = new HashSet<>();
    private final Set<ContestantEntity> escaped = new HashSet<>(), hiders = new HashSet<>();
    private final Set<LivingEntity> hasKill = new HashSet<>();
    private final Set<ContestantEntity> counted = new HashSet<>();
    private final Map<ContestantEntity, Integer> lostSight = new HashMap<>();
    private final Map<ContestantEntity, Integer> startDelay = new HashMap<>();
    private final Set<java.util.UUID> playersEscaped = new HashSet<>();
    private boolean irisWarned;
    private final com.playgroundmod.games.mingle.ExecutionQueue exec = new com.playgroundmod.games.mingle.ExecutionQueue();

    @Override public String title() { return "Hide and Seek"; }
    @Override public String rules() { return "Blue hides with keys. Red seeks with knives."; }

    Vec3d cell(int i, int j) { return at(i * CELL + 2.5, 1, j * CELL + 2.5); }
    Vec3d[] exitFronts() { return new Vec3d[]{cell(5, 0), cell(0, 5), cell(NC - 1, 5)}; }
    Vec3d[] exitOutside() { return new Vec3d[]{at(22.5, 1, -4), at(-4, 1, 22.5), at(SIZE + 4.5, 1, 22.5)}; }
    Vec3d redRoom() { return at(22.5, 1, SIZE + 4.5); }

    boolean outside(Vec3d p) {
        double x = p.x - origin.getX(), z = p.z - origin.getZ();
        return x < -0.4 || x > SIZE + 1.4 || z < -0.4;
    }

    @Override
    public void begin() {
        buildMaze();
        s.clearHud();
        hudHeader(10);
        s.hud().putInt("time", 12600);
        s.markHud();
        for (ServerPlayerEntity p : s.players()) s.dress(p);
        // Draw lots (decided now so the intro can play the right scene).
        playerRed = s.rng.nextBoolean();
        int[][] plaza = {{4, 4}, {6, 4}, {4, 6}, {6, 6}, {4, 5}, {6, 5}};
        List<ContestantEntity> all = s.spawnAll(i -> cell(plaza[i % 6][0], plaza[i % 6][1]).add(s.rng.nextDouble() - 0.5, 0, s.rng.nextDouble() - 0.5), 0);
        java.util.Collections.shuffle(all, new java.util.Random(s.rng.nextLong()));
        int wantRed = Math.max(1, (all.size() + s.players().size()) / 2 - (playerRed ? 1 : 0));
        for (ContestantEntity c : all) {
            String n = c.data != null ? c.data.name : "";
            if (n.equals("Jun")) { reds.add(c); continue; }
            if (n.equals("Iris")) { blues.add(c); continue; }
        }
        for (ContestantEntity c : all) {
            if (reds.contains(c) || blues.contains(c)) continue;
            if (reds.size() < wantRed) reds.add(c); else blues.add(c);
        }
        if (blues.isEmpty() && !reds.isEmpty() && playerRed) { ContestantEntity c = reds.iterator().next(); if (!c.data.name.equals("Jun")) { reds.remove(c); blues.add(c); } }
        for (ContestantEntity c : reds) {
            Vec3d p = redRoom().add(s.rng.nextDouble() * 6 - 3, 0, s.rng.nextDouble() * 3 - 1.5);
            c.refreshPositionAndAngles(p.x, p.y, p.z, 180, 0);
            c.equipStack(EquipmentSlot.MAINHAND, new ItemStack(KNIFE));
            c.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
            var dmg = c.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            boolean jun = c.data != null && c.data.name.equals("Jun");
            if (dmg != null) dmg.setBaseValue(jun ? 10 : 5 + (c.data != null ? c.data.strength * 3 : 1));
            c.usePath = true;
        }
        for (ContestantEntity c : blues) {
            c.usePath = true;
            boolean hide = c.data != null && c.data.nerve < 0.55f && s.rng.nextFloat() < 0.7f;
            if (hide) hiders.add(c);
            startDelay.put(c, s.rng.nextInt(hide ? 200 : 900));
        }
        for (int i = 0; i < 4; i++) {
            Vec3d gp = at(i % 2 == 0 ? 0.5 : SIZE + 0.5, 6, i < 2 ? 0.5 : SIZE + 0.5);
            s.spawnGuard(gp, i < 2 ? 0 : 180, i == 0 ? 2 : i % 2);
        }
        Vec3d center = cell(5, 5);
        Vec3d playerSpot = playerRed ? redRoom().add(-2, 0, 0) : cell(4, 4);
        ContestantEntity jun = s.npcNamed("Jun");
        ContestantEntity iris = s.npcNamed("Iris");
        Cutscene intro = new Cutscene()
                .shot(at(-20, 30, -20), at(-6, 24, -8), center, center, 140).fadeIn(30)
                .title("GAME 10", title())
                .shot(center.add(-8, 10, -8), center.add(8, 10, -8), center, center, 160)
                .say("Loudspeaker", Cast.PA, "Players have drawn blue or red. Blue players carry keys. Red players carry knives.")
                .say("Loudspeaker", Cast.PA, "Blue players pass by escaping through an exit, or by surviving until time runs out.")
                .say("Loudspeaker", Cast.PA, "Red players pass only by eliminating at least one blue player. Reds are released in thirty seconds.");
        if (jun != null) intro.hold(jun.getPos().add(2, 1.7, -2.5), jun.getPos().add(0, 1.5, 0), 100).lookAt(jun, 1.6)
                .say("", Cast.CROWD, "Jun drew red. He turns the knife over once in his hand, and for the first time, he smiles.");
        if (iris != null) {
            Vec3d ip = iris.getPos();
            intro.hold(ip.add(1.8, 1.7, 2.2), ip.add(0, 1.4, 0), 170).lookAt(iris, 1.5)
                    .say("Iris", Cast.ELDER, playerRed
                            ? "You drew red. ...I won't run from you. If you have to, make it quick. But look for someone else first."
                            : "Blue, like me. Walk, don't run; runners get heard. The key opens every door: right-click it.")
                    .say("Iris", Cast.ELDER, "And whatever you do, don't let Jun see you.");
        }
        Cutscene march = Transitions.march(s, "GAME 10");
        s.playCutscene(march, () -> {
            for (ServerPlayerEntity p : s.players()) s.teleport(p, playerSpot, playerRed ? 180 : 0, 0);
            s.playCutscene(intro, this::drawLots);
        });
    }

    private void drawLots() {
        ServerPlayerEntity p = s.player();
        if (p == null) { start(); return; }
        Choice.ask(p, "GAME 10 · THE DRAW", "A wooden box with a hole in the lid. Inside: blue balls and red balls.\nReach in.",
                List.of("Left side of the box", "Right side of the box"), 15, i -> start());
    }

    private void start() {
        if (started) return;
        started = true;
        for (ServerPlayerEntity p : s.players()) {
            ItemStack item = new ItemStack(playerRed ? KNIFE : MAZE_KEY);
            item.set(DataComponentTypes.CUSTOM_NAME, Text.literal(playerRed ? "Red player's knife" : "Blue player's key")
                    .formatted(playerRed ? Formatting.RED : Formatting.AQUA).styled(st -> st.withItalic(false)));
            p.getInventory().insertStack(item);
        }
        s.title(playerRed ? "RED" : "BLUE", playerRed ? "Find a blue player. Kill one." : "Find an exit, or survive.", 70);
        s.sound(ModSounds.BELL, 1f, 1f);
        s.hud().putString("objective", playerRed
                ? "RED: eliminate at least one blue player before time runs out."
                : "BLUE: open an exit with your key (right-click), or survive until time runs out.");
        s.markHud();
        startTimer(TIME);
    }

    // ------------------------------------------------------------------ build

    private void buildMaze() {
        Arena a = new Arena(s.world, origin);
        a.clear(-8, -1, -8, SIZE + 8, 10, SIZE + 10);
        // Perfect maze by recursive backtracking, then knock out extra walls for loops.
        eastOpen = new boolean[NC][NC];
        southOpen = new boolean[NC][NC];
        boolean[][] seen = new boolean[NC][NC];
        java.util.ArrayDeque<int[]> stack = new java.util.ArrayDeque<>();
        stack.push(new int[]{5, 5});
        seen[5][5] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!stack.isEmpty()) {
            int[] c = stack.peek();
            List<int[]> opts = new ArrayList<>();
            for (int[] d : dirs) {
                int x = c[0] + d[0], z = c[1] + d[1];
                if (x >= 0 && z >= 0 && x < NC && z < NC && !seen[x][z]) opts.add(new int[]{x, z});
            }
            if (opts.isEmpty()) { stack.pop(); continue; }
            int[] n = opts.get(s.rng.nextInt(opts.size()));
            link(c[0], c[1], n[0], n[1]);
            seen[n[0]][n[1]] = true;
            stack.push(n);
        }
        for (int i = 0; i < NC; i++)
            for (int j = 0; j < NC; j++) {
                if (i < NC - 1 && s.rng.nextFloat() < 0.16f) eastOpen[i][j] = true;
                if (j < NC - 1 && s.rng.nextFloat() < 0.16f) southOpen[i][j] = true;
            }
        // Open plaza in the middle.
        for (int i = 4; i <= 6; i++) for (int j = 4; j <= 6; j++) { if (i < 6) eastOpen[i][j] = true; if (j < 6) southOpen[i][j] = true; }

        BlockState floor = ModBlocks.DORM_TILE.getDefaultState();
        a.fill(0, 0, 0, SIZE, 0, SIZE, floor);
        BlockState[] cols = {ModBlocks.PASTEL_PINK.getDefaultState(), ModBlocks.PASTEL_MINT.getDefaultState(),
                ModBlocks.PASTEL_YELLOW.getDefaultState(), ModBlocks.PASTEL_BLUE.getDefaultState()};
        // Wall grid.
        for (int x = 0; x <= SIZE; x++)
            for (int z = 0; z <= SIZE; z++) {
                boolean onX = x % CELL == 0, onZ = z % CELL == 0;
                if (!onX && !onZ) continue;
                boolean wall;
                if (onX && onZ) wall = true;
                else if (onX) { // wall between cell (x/4-1) and (x/4), row z/4
                    int i = x / CELL - 1, j = z / CELL;
                    wall = i < 0 || i >= NC - 1 || !eastOpen[i][j];
                } else {
                    int i = x / CELL, j = z / CELL - 1;
                    wall = j < 0 || j >= NC - 1 || !southOpen[i][j];
                }
                if (!wall) continue;
                BlockState c = cols[(x < SIZE / 2 ? 0 : 1) + (z < SIZE / 2 ? 0 : 2)];
                for (int y = 1; y <= 4; y++) a.set(x, y, z, c);
                a.set(x, 5, z, (onX && onZ && (x + z) % 16 == 0) ? ModBlocks.NEON_PINK.getDefaultState() : ModBlocks.PASTEL_LILAC.getDefaultState());
            }
        // Catwalk on the outer wall for the guards.
        for (int i = 0; i <= SIZE; i++) {
            a.set(i, 5, 0, ModBlocks.FACILITY_CONCRETE.getDefaultState());
            a.set(i, 5, SIZE, ModBlocks.FACILITY_CONCRETE.getDefaultState());
            a.set(0, 5, i, ModBlocks.FACILITY_CONCRETE.getDefaultState());
            a.set(SIZE, 5, i, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        }
        // Plaza: a raised lookout with stairs.
        a.fill(20, 1, 20, 24, 2, 24, ModBlocks.PASTEL_LILAC.getDefaultState());
        a.fill(21, 1, 19, 23, 1, 19, ModBlocks.PASTEL_LILAC.getDefaultState());
        for (int x = 21; x <= 23; x++) {
            a.set(x, 1, 18, Blocks.QUARTZ_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
            a.set(x, 2, 19, Blocks.QUARTZ_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.SOUTH));
            a.set(x, 1, 26, Blocks.QUARTZ_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH));
            a.set(x, 1, 25, ModBlocks.PASTEL_LILAC.getDefaultState());
            a.set(x, 2, 25, Blocks.QUARTZ_STAIRS.getDefaultState().with(StairsBlock.FACING, Direction.NORTH));
        }
        a.set(22, 3, 22, ModBlocks.CEILING_LIGHT.getDefaultState());
        // Locked doors in some passages (not in the plaza, not next to the exits).
        List<int[]> passages = new ArrayList<>();
        for (int i = 0; i < NC; i++)
            for (int j = 0; j < NC; j++) {
                boolean plaza = i >= 3 && i <= 6 && j >= 3 && j <= 6;
                if (plaza) continue;
                if (i < NC - 1 && eastOpen[i][j]) passages.add(new int[]{i, j, 0});
                if (j < NC - 1 && southOpen[i][j]) passages.add(new int[]{i, j, 1});
            }
        java.util.Collections.shuffle(passages, new java.util.Random(s.rng.nextLong()));
        BlockState door = MAZE_DOOR.getDefaultState();
        for (int k = 0; k < Math.min(13, passages.size()); k++) {
            int[] p = passages.get(k);
            if (p[2] == 0) { int x = (p[0] + 1) * CELL; a.fill(x, 1, p[1] * CELL + 1, x, 4, p[1] * CELL + 3, door); }
            else { int z = (p[1] + 1) * CELL; a.fill(p[0] * CELL + 1, 1, z, p[0] * CELL + 3, 4, z, door); }
        }
        // Exits: north, west, east. Each opens onto a small fenced landing with a sign.
        BlockState exit = MAZE_EXIT.getDefaultState();
        a.fill(21, 1, 0, 23, 4, 0, exit);
        a.fill(0, 1, 21, 0, 4, 23, exit);
        a.fill(SIZE, 1, 21, SIZE, 4, 23, exit);
        a.fill(18, 0, -7, 26, 0, -1, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        a.fill(-7, 0, 18, -1, 0, 26, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        a.fill(SIZE + 1, 0, 18, SIZE + 7, 0, 26, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        for (int i = 0; i <= 6; i++) {
            a.set(18, 1, -1 - i, Blocks.IRON_BARS.getDefaultState()); a.set(26, 1, -1 - i, Blocks.IRON_BARS.getDefaultState());
            a.set(-1 - i, 1, 18, Blocks.IRON_BARS.getDefaultState()); a.set(-1 - i, 1, 26, Blocks.IRON_BARS.getDefaultState());
            a.set(SIZE + 1 + i, 1, 18, Blocks.IRON_BARS.getDefaultState()); a.set(SIZE + 1 + i, 1, 26, Blocks.IRON_BARS.getDefaultState());
        }
        a.fill(18, 1, -7, 26, 1, -7, Blocks.IRON_BARS.getDefaultState());
        a.fill(-7, 1, 18, -7, 1, 26, Blocks.IRON_BARS.getDefaultState());
        a.fill(SIZE + 7, 1, 18, SIZE + 7, 1, 26, Blocks.IRON_BARS.getDefaultState());
        for (Vec3d o : exitOutside()) Props.text(s, o.add(0, 4, 0), Text.literal("EXIT").formatted(Formatting.GREEN, Formatting.BOLD), 2.5f, 0x80000000);
        // Red room, behind a gate in the south wall.
        a.room(17, 0, SIZE, 27, 5, SIZE + 8, ModBlocks.FACILITY_CONCRETE.getDefaultState(), Blocks.RED_CONCRETE.getDefaultState(), ModBlocks.FACILITY_CONCRETE.getDefaultState());
        a.set(22, 5, SIZE + 4, ModBlocks.CEILING_LIGHT.getDefaultState());
        setRedGate(false);
        // Dead ends for hiders.
        deadEnds.clear();
        for (int i = 0; i < NC; i++)
            for (int j = 0; j < NC; j++) {
                int open = 0;
                if (i > 0 && eastOpen[i - 1][j]) open++;
                if (i < NC - 1 && eastOpen[i][j]) open++;
                if (j > 0 && southOpen[i][j - 1]) open++;
                if (j < NC - 1 && southOpen[i][j]) open++;
                if (open == 1 && (i < 4 || i > 6 || j < 4 || j > 6)) deadEnds.add(new int[]{i, j});
            }
        s.forceLoad(at(-8, 0, -8), at(SIZE + 8, 0, SIZE + 10));
    }

    private void link(int x1, int z1, int x2, int z2) {
        if (x1 != x2) eastOpen[Math.min(x1, x2)][z1] = true;
        else southOpen[x1][Math.min(z1, z2)] = true;
    }

    private void setRedGate(boolean open) {
        Arena a = new Arena(s.world, origin);
        a.fill(21, 1, SIZE, 23, 4, SIZE, open ? Blocks.AIR.getDefaultState() : ModBlocks.FACILITY_DOOR.getDefaultState());
    }

    // ------------------------------------------------------------------ play

    private List<LivingEntity> blueTargets() {
        List<LivingEntity> l = new ArrayList<>();
        for (ContestantEntity c : blues) if (c.isAlive() && !escaped.contains(c)) l.add(c);
        if (!playerRed) for (ServerPlayerEntity p : s.activePlayers()) if (!playersEscaped.contains(p.getUuid())) l.add(p);
        return l;
    }

    private List<LivingEntity> redThreats() {
        List<LivingEntity> l = new ArrayList<>();
        for (ContestantEntity c : reds) if (c.isAlive()) l.add(c);
        if (playerRed) l.addAll(s.activePlayers());
        return l;
    }

    @Override
    public void cutsceneTick() {
        exec.tick(s);
    }

    @Override
    public void tick() {
        exec.tick(s);
        if (!started || over) return;
        playT++;
        if (!released && playT >= RELEASE * 20) {
            released = true;
            setRedGate(true);
            s.sound(ModSounds.ALARM, 1f, 1.2f);
            s.say("Loudspeaker", Cast.PA, "Red players, begin.", 50);
            if (playerRed) s.title("GO", "", 30);
        }
        trackDeaths();
        if (t % 5 == 0) {
            tickBlues();
            if (released) tickReds();
        }
        checkPlayers();
        if (timerTick()) timeUp();
    }

    private void trackDeaths() {
        for (ContestantEntity c : blues) {
            if (c.isAlive() || counted.contains(c)) continue;
            counted.add(c);
            LivingEntity killer = c.getAttacker();
            if (killer != null) {
                hasKill.add(killer);
                if (killer instanceof ServerPlayerEntity sp && playerRed) {
                    s.title("DONE", "Now you only have to live with it.", 60);
                    s.hud().putString("objective", "You've eliminated a blue player. Survive the clock.");
                    s.markHud();
                    timeLeft = Math.min(timeLeft, 30 * 20);
                }
                if (killer instanceof ContestantEntity k && k.data != null && k.data.name.equals("Jun") && !irisWarned) {
                    irisWarned = true;
                    s.say("", Cast.CROWD, "Somewhere in the maze, a scream cuts off. Jun has found someone.", 60);
                }
            }
            if (c.data != null && c.data.name.equals("Iris")) s.say("", Cast.CROWD, "Iris doesn't make a sound.", 50);
        }
        for (ContestantEntity c : reds) {
            if (c.isAlive() || counted.contains(c)) continue;
            counted.add(c);
        }
    }

    private void tickBlues() {
        List<LivingEntity> threats = redThreats();
        for (ContestantEntity c : blues) {
            if (!c.isAlive() || escaped.contains(c) || Session.marked(c)) continue;
            // Open any door in reach: they have keys.
            BlockPos bp = c.getBlockPos();
            for (BlockPos q : BlockPos.iterate(bp.add(-2, 0, -2), bp.add(2, 2, 2))) {
                if (s.world.getBlockState(q).getBlock() instanceof MazeDoorBlock) {
                    if (c.goal != null && c.goal.squaredDistanceTo(Vec3d.ofCenter(q)) < c.getPos().squaredDistanceTo(c.goal) + 6) {
                        MazeDoorBlock.open(s.world, q.toImmutable());
                        break;
                    }
                }
            }
            if (outside(c.getPos())) {
                escaped.add(c);
                c.resetDirectives();
                c.setPoseId(1);
                s.feed(c.data.display() + " escaped");
                continue;
            }
            // Danger: a red close by and in sight.
            LivingEntity near = null;
            double nd = 7 * 7;
            for (LivingEntity r : threats) {
                double d = c.squaredDistanceTo(r);
                if (d < nd && c.canSee(r)) { nd = d; near = r; }
            }
            if (near != null) {
                boolean fight = c.data != null && c.data.aggression > 0.6f && nd < 2.5 * 2.5;
                if (fight) { c.fightTarget = near; c.goalSpeed = 1.3; continue; }
                c.fightTarget = null;
                hiders.remove(c);
                Vec3d away = c.getPos().subtract(near.getPos()).normalize().multiply(8);
                c.goal = c.getPos().add(away);
                c.goalSpeed = 1.45;
                c.timer = 30;
                continue;
            }
            c.fightTarget = null;
            if (c.timer > 0) { c.timer -= 5; continue; }
            int delay = startDelay.getOrDefault(c, 0);
            if (playT < delay) continue;
            if (hiders.contains(c)) {
                if (c.memoA == 0 && !deadEnds.isEmpty()) {
                    int[] d = deadEnds.get(Math.floorMod(c.getId() * 7, deadEnds.size()));
                    c.goal = cell(d[0], d[1]);
                    c.goalSpeed = 0.9;
                    c.memoA = 1;
                }
                if (c.goal != null && c.squaredDistanceTo(c.goal) < 1.5) { c.goal = null; c.setPoseId(3); }
                // Late in the game, hiders make a break for it.
                if (timeLeft < 60 * 20 && s.rng.nextFloat() < 0.05f) { hiders.remove(c); c.setPoseId(0); }
                continue;
            }
            c.setPoseId(0);
            Vec3d[] fronts = exitFronts(), outs = exitOutside();
            int best = 0;
            for (int i = 1; i < fronts.length; i++) if (c.squaredDistanceTo(fronts[i]) < c.squaredDistanceTo(fronts[best])) best = i;
            boolean atFront = c.squaredDistanceTo(fronts[best]) < 4;
            c.goal = atFront ? outs[best] : fronts[best];
            c.usePath = !atFront;
            c.goalSpeed = 1.0 + (c.data != null ? c.data.speed * 0.3 : 0.15);
            // Stuck behind a locked door the pathfinder can't route through: walk straight for a bit.
            if (c.getNavigation().isIdle() && !atFront && s.rng.nextFloat() < 0.3f) { c.usePath = false; c.timer = 30; }
        }
    }

    private void tickReds() {
        List<LivingEntity> prey = blueTargets();
        Vec3d[] fronts = exitFronts();
        for (ContestantEntity r : reds) {
            if (!r.isAlive() || Session.marked(r)) continue;
            boolean jun = r.data != null && r.data.name.equals("Jun");
            double sight = jun ? 26 : 18;
            LivingEntity best = null;
            double bd = sight * sight;
            for (LivingEntity b : prey) {
                double d = r.squaredDistanceTo(b);
                if (d < bd && r.canSee(b)) { bd = d; best = b; }
            }
            if (best != null) {
                r.fightTarget = best;
                r.goalSpeed = jun ? 1.55 : 1.25 + (r.data != null ? r.data.speed * 0.25 : 0.1);
                r.usePath = true;
                lostSight.put(r, 0);
                continue;
            }
            if (r.fightTarget != null) {
                int lost = lostSight.merge(r, 5, Integer::sum);
                if (lost < (jun ? 120 : 50) && r.fightTarget.isAlive()) continue; // keep chasing where they went
                r.fightTarget = null;
            }
            if (r.goal == null || r.squaredDistanceTo(r.goal) < 2 || r.getNavigation().isIdle() && s.rng.nextFloat() < 0.2f) {
                float skill = r.data != null ? r.data.skill : 0.5f;
                if (s.rng.nextFloat() < skill * 0.45f) r.goal = fronts[s.rng.nextInt(fronts.length)]; // camp an exit
                else if (!deadEnds.isEmpty() && s.rng.nextFloat() < 0.35f) { int[] d = deadEnds.get(s.rng.nextInt(deadEnds.size())); r.goal = cell(d[0], d[1]); }
                else r.goal = cell(s.rng.nextInt(NC), s.rng.nextInt(NC));
                r.goalSpeed = 1.0;
                r.usePath = true;
            }
        }
    }

    private void checkPlayers() {
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (!playerRed && !playersEscaped.contains(p.getUuid()) && outside(p.getPos())) {
                playersEscaped.add(p.getUuid());
                s.title("ESCAPED", "Blue player " + s.playerTag() + " passes.", 70);
                s.sound(ModSounds.BELL, 1f, 1.4f);
                s.hud().putString("objective", "You're out. Wait for the clock.");
                s.markHud();
                timeLeft = Math.min(timeLeft, 30 * 20);
            }
        }
    }

    private void timeUp() {
        over = true;
        stopTimer();
        s.sound(ModSounds.ALARM, 1f, 0.9f);
        s.say("Loudspeaker", Cast.PA, "Time is up. Red players who failed to eliminate a blue player will now be eliminated.", 90);
        int d = 15;
        for (ContestantEntity r : reds) {
            if (r.isAlive() && !hasKill.contains(r) && !Session.marked(r)) { exec.add(r, d); d += 6; }
        }
        for (ContestantEntity c : s.aliveNpcs()) { c.fightTarget = null; c.goal = null; }
        for (ServerPlayerEntity p : s.activePlayers()) {
            if (playerRed && !hasKill.contains(p)) {
                exec.addPlayer(p, 40);
            }
        }
        Vec3d c = cell(5, 5);
        Cutscene end = new Cutscene()
                .hold(c.add(0, 2, 0), c, 70)
                .shot(c.add(-24, 26, -24), c.add(-14, 20, -18), c, c, 140).fadeIn(10)
                .say("Loudspeaker", Cast.PA, "Game 10 is over.");
        ContestantEntity iris = s.npcNamed("Iris");
        if (iris != null && iris.isAlive()) end.hold(iris.getPos().add(1.8, 1.7, 2), iris.getPos().add(0, 1.4, 0), 120).lookAt(iris, 1.5)
                .say("Iris", Cast.ELDER, playerRed ? "You found someone else. I'm... glad it wasn't me. Isn't that awful?" : "You kept your head. Two games left. Keep it a little longer.");
        ContestantEntity jun = s.npcNamed("Jun");
        if (jun != null && jun.isAlive()) end.hold(jun.getPos().add(-2, 1.7, 2), jun.getPos().add(0, 1.5, 0), 80).lookAt(jun, 1.6)
                .say("", Cast.CROWD, "Jun wipes the knife on his sleeve and hands it back to the guard, handle first.");
        end.fadeOut(20);
        s.playCutscene(end, this::finish);
    }

    @Override
    public void cleanup() {
        ServerPlayerEntity p = s.player();
        if (p != null) Choice.cancel(p);
    }
}
