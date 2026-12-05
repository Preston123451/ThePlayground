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
        world.setBlockState(m.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z), s, FLAGS);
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
        fill(x1, y1, z1, x2, y2, z2, Blocks.AIR.getDefaultState());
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
