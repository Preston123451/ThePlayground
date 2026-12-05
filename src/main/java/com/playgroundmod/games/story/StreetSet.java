package com.playgroundmod.games.story;

import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Props;
import com.playgroundmod.game.Session;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;

/**
 * A city block at night: a road grid, lit towers, a subway station under the corner of Main Street.
 * <pre>
 * Ground y=0 over x 0..160, z 0..160. Roads: x 40..47 and x 112..119 (north-south), z 40..47 and z 112..119.
 * Subway entrance at (60, 0, 50) going down to the platform at y=-9 (x 52..92, z 50..62).
 * </pre>
 */
public final class StreetSet {
    public static final int SIZE = 160;

    public static Vec3d platform(BlockPos o) { return Vec3d.of(o).add(72.5, -8, 56.5); }
    public static Vec3d curb(BlockPos o) { return Vec3d.of(o).add(64.5, 1, 49.5); }
    public static Vec3d roadStart(BlockPos o) { return Vec3d.of(o).add(-20, 1, 43.5); }
    public static Vec3d roadEnd(BlockPos o) { return Vec3d.of(o).add(180, 1, 43.5); }
    public static Vec3d farCorner(BlockPos o) { return Vec3d.of(o).add(115.5, 1, 140.5); }

    public static void build(ServerWorld world, BlockPos o) {
        Arena a = new Arena(world, o);
        Random r = Random.create(77);
        BlockState asphalt = ModBlocks.ASPHALT.getDefaultState();
        BlockState pave = Blocks.SMOOTH_STONE.getDefaultState();
        a.clear(-30, -12, -30, SIZE + 30, 48, SIZE + 30);
        a.fill(-30, 0, -30, SIZE + 30, 0, SIZE + 30, pave);
        int[] roads = {40, 112};
        for (int rd : roads) {
            a.fill(-30, 0, rd, SIZE + 30, 0, rd + 7, asphalt);
            a.fill(rd, 0, -30, rd + 7, 0, SIZE + 30, asphalt);
        }
        for (int rd : roads) {
            for (int i = -30; i < SIZE + 30; i += 4) {
                if (i < rd || i > rd + 7) {
                    a.set(i, 0, rd + 3, ModBlocks.ROAD_LINE.getDefaultState());
                    a.set(rd + 3, 0, i, ModBlocks.ROAD_LINE.getDefaultState());
                }
            }
        }
        // Street lamps.
        for (int rd : roads)
            for (int i = -24; i < SIZE + 24; i += 14) {
                lamp(a, i, rd - 1);
                lamp(a, i, rd + 8);
                lamp(a, rd - 1, i);
                lamp(a, rd + 8, i);
            }
        // Towers in the blocks between the roads.
        int[][] blocks = {{-28, 38}, {49, 110}, {121, 186}};
        for (int[] bx : blocks)
            for (int[] bz : blocks) {
                for (int x = bx[0] + 2; x < bx[1] - 10; x += 14)
                    for (int z = bz[0] + 2; z < bz[1] - 10; z += 14) {
                        if (x > 48 && x < 96 && z > 48 && z < 66) continue; // keep the subway corner open
                        tower(a, x, z, 10 + r.nextInt(3), 10 + r.nextInt(3), 14 + r.nextInt(30), r);
                    }
            }
        buildSubway(a);
    }

    private static void lamp(Arena a, int x, int z) {
        a.fill(x, 1, z, x, 6, z, Blocks.IRON_BARS.getDefaultState());
        a.set(x, 7, z, Blocks.SEA_LANTERN.getDefaultState());
    }

    private static void tower(Arena a, int x, int z, int w, int d, int h, Random r) {
        BlockState[] skins = {Blocks.GRAY_CONCRETE.getDefaultState(), Blocks.LIGHT_GRAY_CONCRETE.getDefaultState(),
                Blocks.BLACK_CONCRETE.getDefaultState(), Blocks.CYAN_TERRACOTTA.getDefaultState(), Blocks.BROWN_TERRACOTTA.getDefaultState()};
        BlockState skin = skins[r.nextInt(skins.length)];
        BlockState dark = Blocks.BLACK_STAINED_GLASS.getDefaultState();
        BlockState lit = ModBlocks.CITY_WINDOW.getDefaultState();
        for (int y = 1; y <= h; y++) {
            for (int i = 0; i <= w; i++) {
                for (int side = 0; side < 4; side++) {
                    int xx = side < 2 ? x + i : (side == 2 ? x : x + w);
                    int zz = side < 2 ? (side == 0 ? z : z + d) : z + Math.min(i, d);
                    if (side >= 2 && i > d) continue;
                    boolean corner = (xx == x || xx == x + w) && (zz == z || zz == z + d);
                    boolean window = !corner && y % 3 != 1 && ((xx + zz) % 2 == 0);
                    a.set(xx, y, zz, window ? (r.nextFloat() < 0.35f ? lit : dark) : skin);
                }
            }
        }
        a.fill(x, h + 1, z, x + w, h + 1, z + d, skin);
        if (r.nextFloat() < 0.4f) a.set(x + w / 2, h + 2, z + d / 2, Blocks.REDSTONE_LAMP.getDefaultState().with(net.minecraft.block.RedstoneLampBlock.LIT, true));
    }

    private static void buildSubway(Arena a) {
        BlockState tile = ModBlocks.SUBWAY_TILE.getDefaultState();
        // Entrance stairwell from street at (58..62, z 49) going down south-east.
        a.fill(50, -10, 48, 94, -1, 64, tile);
        a.clear(52, -8, 50, 92, -3, 62);
        a.fill(52, -9, 50, 92, -9, 62, Blocks.POLISHED_ANDESITE.getDefaultState());
        // Tracks pit along the south edge.
        a.fill(52, -9, 59, 92, -9, 62, Blocks.GRAVEL.getDefaultState());
        a.fill(52, -8, 60, 92, -8, 60, Blocks.RAIL.getDefaultState());
        a.fill(52, -8, 59, 92, -8, 59, Blocks.YELLOW_CONCRETE.getDefaultState());
        // Benches and lights.
        for (int x = 58; x < 90; x += 8) {
            a.set(x, -8, 52, Blocks.SPRUCE_STAIRS.getDefaultState());
            a.set(x + 1, -8, 52, Blocks.SPRUCE_STAIRS.getDefaultState());
            a.set(x, -3, 56, ModBlocks.CEILING_LIGHT.getDefaultState());
        }
        // Stairs down from the street.
        for (int i = 0; i < 9; i++) {
            a.clear(58, -1 - i, 50 + i, 62, 2, 50 + i);
            a.fill(58, -1 - i, 50 + i, 62, -1 - i, 50 + i, Blocks.STONE_BRICKS.getDefaultState());
        }
        a.clear(58, 0, 49, 62, 3, 49);
        a.fill(57, 1, 48, 57, 3, 49, Blocks.IRON_BARS.getDefaultState());
        a.fill(63, 1, 48, 63, 3, 49, Blocks.IRON_BARS.getDefaultState());
        a.set(60, 4, 48, ModBlocks.NEON_TEAL.getDefaultState());
    }

    /** The van rolling along the main road (X axis). Parts are re-oriented for X travel. */
    public static final class XVan {
        private final List<DisplayEntity.BlockDisplayEntity> parts = new ArrayList<>();
        private final List<Vec3d> offsets = new ArrayList<>();
        public Vec3d pos;

        public XVan(Session s, Vec3d pos) {
            this.pos = pos;
            part(s, Blocks.BLACK_CONCRETE.getDefaultState(), -2.6, 0.45, -1.1, 5.2, 1.6, 2.2);
            part(s, Blocks.BLACK_CONCRETE.getDefaultState(), -1.6, 2.05, -1.1, 4.2, 0.6, 2.2);
            part(s, Blocks.BLACK_STAINED_GLASS.getDefaultState(), 1.62, 1.4, -1.12, 1.0, 0.7, 2.24);
            part(s, Blocks.TINTED_GLASS.getDefaultState(), -2.2, 1.4, -1.13, 3.6, 0.6, 2.26);
            part(s, Blocks.SEA_LANTERN.getDefaultState(), 2.58, 0.75, -0.95, 0.05, 0.25, 0.35);
            part(s, Blocks.SEA_LANTERN.getDefaultState(), 2.58, 0.75, 0.6, 0.05, 0.25, 0.35);
            part(s, Blocks.REDSTONE_BLOCK.getDefaultState(), -2.63, 0.85, -0.95, 0.05, 0.3, 0.3);
            part(s, Blocks.REDSTONE_BLOCK.getDefaultState(), -2.63, 0.85, 0.65, 0.05, 0.3, 0.3);
            for (int i = 0; i < 4; i++) {
                double wz = i % 2 == 0 ? -1.2 : 0.85;
                double wx = i < 2 ? -1.9 : 1.2;
                part(s, Blocks.COAL_BLOCK.getDefaultState(), wx, 0, wz, 0.7, 0.7, 0.35);
            }
            move(pos);
        }

        private void part(Session s, BlockState st, double ox, double oy, double oz, double sx, double sy, double sz) {
            parts.add(Props.block(s, pos.add(ox, oy, oz), st, (float) sx, (float) sy, (float) sz, 3));
            offsets.add(new Vec3d(ox, oy, oz));
        }

        public void move(Vec3d p) {
            pos = p;
            for (int i = 0; i < parts.size(); i++) Props.move(parts.get(i), p.add(offsets.get(i)), 0);
        }
    }

}
