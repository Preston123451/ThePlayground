package com.playgroundmod.game;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.state.property.Properties;

/** Block-building helpers in coordinates relative to an origin. Writes without neighbour updates (fast, no physics). */
public final class Arena {
    public final ServerWorld world;
    public final BlockPos origin;
    private final BlockPos.Mutable m = new BlockPos.Mutable();
    private static final int FLAGS = 2 | 16; // notify clients, skip neighbour shape updates

    public Arena(ServerWorld world, BlockPos origin) {
        this.world = world;
        this.origin = origin;
    }

    public void set(int x, int y, int z, BlockState s) {
        m.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
        if (world.getBlockState(m) == s) return;
        world.setBlockState(m, s, FLAGS);
    }

    public BlockState get(int x, int y, int z) {
        return world.getBlockState(m.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z));
    }

    /** Fill an inclusive box. */
    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, s);
    }

    /** Hollow box: floor, ceiling (if ceiling != null) and four walls. */
    public void room(int x1, int y1, int z1, int x2, int y2, int z2, BlockState floor, BlockState wall, BlockState ceiling) {
        fill(x1, y1, z1, x2, y1, z2, floor);
        if (ceiling != null) fill(x1, y2, z1, x2, y2, z2, ceiling);
        fill(x1, y1 + 1, z1, x1, y2 - (ceiling != null ? 1 : 0), z2, wall);
        fill(x2, y1 + 1, z1, x2, y2 - (ceiling != null ? 1 : 0), z2, wall);
        fill(x1, y1 + 1, z1, x2, y2 - (ceiling != null ? 1 : 0), z1, wall);
        fill(x1, y1 + 1, z2, x2, y2 - (ceiling != null ? 1 : 0), z2, wall);
    }

    /** Air out an inclusive box. */
    public void clear(int x1, int y1, int z1, int x2, int y2, int z2) {
        // Fast path: only visit 16x16x16 sections that actually contain blocks (fresh void is free).
        int ax1 = origin.getX() + Math.min(x1, x2), ax2 = origin.getX() + Math.max(x1, x2);
        int ay1 = origin.getY() + Math.min(y1, y2), ay2 = origin.getY() + Math.max(y1, y2);
        int az1 = origin.getZ() + Math.min(z1, z2), az2 = origin.getZ() + Math.max(z1, z2);
        BlockState air = Blocks.AIR.getDefaultState();
        BlockPos.Mutable p = new BlockPos.Mutable();
        for (int cx = ax1 >> 4; cx <= ax2 >> 4; cx++)
            for (int cz = az1 >> 4; cz <= az2 >> 4; cz++) {
                net.minecraft.world.chunk.WorldChunk chunk = world.getChunk(cx, cz);
                for (int sy = Math.max(ay1, world.getBottomY()) >> 4; sy <= Math.min(ay2, world.getTopY() - 1) >> 4; sy++) {
                    int idx = chunk.sectionCoordToIndex(sy);
                    if (idx < 0 || idx >= chunk.getSectionArray().length || chunk.getSectionArray()[idx].isEmpty()) continue;
                    for (int x = Math.max(ax1, cx << 4); x <= Math.min(ax2, (cx << 4) + 15); x++)
                        for (int z = Math.max(az1, cz << 4); z <= Math.min(az2, (cz << 4) + 15); z++)
                            for (int y = Math.max(ay1, sy << 4); y <= Math.min(ay2, (sy << 4) + 15); y++) {
                                p.set(x, y, z);
                                if (!chunk.getBlockState(p).isAir()) world.setBlockState(p, air, FLAGS);
                            }
                }
            }
    }

    /** Filled disc of radius r in the XZ plane. */
    public void disc(int cx, int y, int cz, double r, BlockState s) {
        int ri = (int) Math.ceil(r);
        for (int x = -ri; x <= ri; x++)
            for (int z = -ri; z <= ri; z++)
                if (x * x + z * z <= r * r) set(cx + x, y, cz + z, s);
    }

    /** Vertical cylinder wall (ring) of radius r. */
    public void ring(int cx, int y1, int y2, int cz, double r, BlockState s) {
        int ri = (int) Math.ceil(r) + 1;
        for (int x = -ri; x <= ri; x++)
            for (int z = -ri; z <= ri; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d <= r + 0.5 && d > r - 0.5) for (int y = y1; y <= y2; y++) set(cx + x, y, cz + z, s);
            }
    }

    /** Blocks with a horizontal facing property, facing {@code dir}. */
    public static BlockState facing(BlockState s, Direction dir) {
        return s.contains(Properties.HORIZONTAL_FACING) ? s.with(Properties.HORIZONTAL_FACING, dir) : s;
    }

    public BlockPos abs(int x, int y, int z) {
        return origin.add(x, y, z);
    }
}
