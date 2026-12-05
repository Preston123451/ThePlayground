package com.playgroundmod.games.story;

import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Session;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * The dormitory: a cavernous concrete hall stacked with towers of bunks, a balcony for the guards,
 * the prize jar hanging over the floor, and a pastel staircase behind the big door.
 * <pre>
 * x 0..40, z 0..64, floor y=0, ceiling y=17.  Door z=64 (x 17..23).  Stairs corridor z 65..112.
 * Balcony z 1..3, y=8.  Prize jar centred (20, 9..15, 32).
 * </pre>
 */
public final class DormSet {
    public static final int W = 40, L = 64, H = 17;

    public static Vec3d center(BlockPos o) { return Vec3d.of(o).add(20.5, 1, 32.5); }
    public static Vec3d doorFront(BlockPos o) { return Vec3d.of(o).add(20.5, 1, 61.5); }
    public static Vec3d balcony(BlockPos o) { return Vec3d.of(o).add(20.5, 9, 2.5); }
    public static Vec3d jar(BlockPos o) { return Vec3d.of(o).add(20.5, 12, 32.5); }
    /** Player's bunk (lower bed, left side). */
    public static Vec3d playerBunk(BlockPos o) { return Vec3d.of(o).add(8.5, 1, 30.5); }

    /** Floor spot for the i-th contestant, scattered around bunks and the floor. */
    public static Vec3d spot(BlockPos o, int i, net.minecraft.util.math.random.Random r) {
        int side = i % 2;
        double x = side == 0 ? 8 + r.nextDouble() * 10 : 23 + r.nextDouble() * 10;
        double z = 6 + r.nextDouble() * 52;
        return Vec3d.of(o).add(x, 1, z);
    }

    public static void build(ServerWorld world, BlockPos o) {
        Arena a = new Arena(world, o);
        BlockState floor = ModBlocks.DORM_TILE.getDefaultState();
        BlockState wall = ModBlocks.DORM_WALL.getDefaultState();
        BlockState frame = ModBlocks.BUNK_FRAME.getDefaultState();
        BlockState mat = ModBlocks.BUNK_MATTRESS.getDefaultState();
        a.clear(-1, -1, -1, W + 1, H + 1, L + 50);
        a.room(0, 0, 0, W, H, L, floor, wall, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        // Dado band along the walls.
        for (int x = 0; x <= W; x++) { a.set(x, 3, 0, ModBlocks.PASTEL_MINT.getDefaultState()); a.set(x, 3, L, ModBlocks.PASTEL_MINT.getDefaultState()); }
        for (int z = 0; z <= L; z++) { a.set(0, 3, z, ModBlocks.PASTEL_MINT.getDefaultState()); a.set(W, 3, z, ModBlocks.PASTEL_MINT.getDefaultState()); }
        // Ceiling lights.
        for (int x = 4; x < W; x += 6) for (int z = 4; z < L; z += 6) a.set(x, H, z, ModBlocks.CEILING_LIGHT.getDefaultState());
        // Bunk towers: both long walls, 4 levels.
        for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? 1 : W - 4;
            for (int z = 4; z + 2 < L - 4; z += 4) {
                for (int dx = 0; dx <= 3; dx += 3)
                    for (int dz = 0; dz <= 2; dz += 2)
                        a.fill(x0 + dx, 1, z + dz, x0 + dx, 13, z + dz, frame);
                for (int lvl = 0; lvl < 4; lvl++) {
                    int y = 1 + lvl * 3;
                    a.fill(x0, y, z, x0 + 3, y, z + 2, mat);
                    a.set(x0, y, z + 1, frame);
                    a.set(x0 + 3, y, z + 1, frame);
                }
                // Ladder up the side facing the floor.
                int lx = side == 0 ? x0 + 4 : x0 - 1;
                for (int y = 1; y <= 12; y++)
                    a.set(lx, y, z + 1, Arena.facing(Blocks.LADDER.getDefaultState(),
                            side == 0 ? net.minecraft.util.math.Direction.EAST : net.minecraft.util.math.Direction.WEST));
            }
        }
        // Guards' balcony at the north wall.
        a.fill(13, 8, 1, 27, 8, 4, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        a.fill(13, 9, 4, 27, 9, 4, frame);
        a.fill(16, 9, 1, 24, 13, 1, ModBlocks.FACILITY_DOOR.getDefaultState());
        // Big door at the south end + the staircase behind it.
        a.fill(17, 1, L, 23, 7, L, ModBlocks.FACILITY_DOOR.getDefaultState());
        buildStairs(a);
        buildJar(a, 0);
    }

    public static void openDoor(ServerWorld world, BlockPos o, boolean open) {
        Arena a = new Arena(world, o);
        a.fill(17, 1, L, 23, 7, L, open ? Blocks.AIR.getDefaultState() : ModBlocks.FACILITY_DOOR.getDefaultState());
    }

    /** Pastel switchback staircase: the walk from the dorm to every game. */
    private static void buildStairs(Arena a) {
        BlockState[] colors = {ModBlocks.PASTEL_PINK.getDefaultState(), ModBlocks.PASTEL_MINT.getDefaultState(),
                ModBlocks.PASTEL_YELLOW.getDefaultState(), ModBlocks.PASTEL_BLUE.getDefaultState(), ModBlocks.PASTEL_LILAC.getDefaultState()};
        int z0 = L + 1;
        // Shell
        a.fill(13, 0, z0, 27, 0, z0 + 46, colors[3]);
        for (int z = z0; z <= z0 + 46; z++) {
            a.fill(13, 1, z, 13, 30, z, colors[(z / 6) % 5]);
            a.fill(27, 1, z, 27, 30, z, colors[(z / 6 + 2) % 5]);
        }
        a.fill(13, 31, z0, 27, 31, z0 + 46, colors[4]);
        a.fill(13, 1, z0 + 46, 27, 30, z0 + 46, colors[0]);
        // Rising flights with landings, alternating colours.
        int y = 0;
        int z = z0 + 1;
        int flight = 0;
        while (y < 22 && z < z0 + 44) {
            BlockState c = colors[flight % 5];
            for (int i = 0; i < 4 && y < 22; i++) {
                a.fill(17, 0, z, 23, y, z, c);
                y++;
                z++;
            }
            // landing
            a.fill(14, 0, z, 26, y - 1, z + 1, colors[(flight + 2) % 5]);
            z += 2;
            flight++;
        }
        // Lights in the walls.
        for (int zz = z0 + 3; zz < z0 + 44; zz += 5) {
            a.set(14, 26, zz, ModBlocks.CEILING_LIGHT.getDefaultState());
            a.set(26, 26, zz, ModBlocks.CEILING_LIGHT.getDefaultState());
        }
    }

    /** The prize jar: a glass cylinder of gold, filled in proportion to the pot. */
    public static void buildJar(Arena a, long pot) {
        BlockState glass = Blocks.GLASS.getDefaultState();
        BlockState gold = ModBlocks.GOLD_PANEL.getDefaultState();
        a.fill(20, 15, 32, 20, H - 1, 32, Blocks.CHAIN.getDefaultState());
        for (int y = 8; y <= 14; y++) a.ring(20, y, y, 32, 2.5, y == 8 ? gold : glass);
        a.disc(20, 8, 32, 2.5, gold);
        a.disc(20, 15, 32, 2.6, gold);
        double frac = Math.min(1.0, pot / (Session.PRIZE_PER_HEAD * 150.0));
        int fill = (int) Math.round(frac * 6);
        for (int y = 9; y <= 14; y++) a.disc(20, y, 32, 1.6, y - 9 < fill ? Blocks.GOLD_BLOCK.getDefaultState() : Blocks.AIR.getDefaultState());
        a.set(20, 9, 32, Blocks.GLOWSTONE.getDefaultState());
    }

    /** Positions on the stairs path from bottom (t=0) to top (t=1). */
    public static Vec3d stairsPoint(BlockPos o, double t) {
        double z = L + 2 + t * 40;
        double y = 1 + Math.min(22, t * 26);
        return Vec3d.of(o).add(20.5, y, z);
    }
}
