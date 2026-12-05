package com.playgroundmod.game;

import com.playgroundmod.Playground;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** The island: an empty void dimension where every area is built from code. */
public final class Island {
    public static final RegistryKey<World> KEY = RegistryKey.of(RegistryKeys.WORLD, Playground.id("island"));
    /** Every Flow slot gets its own 1000-block strip along +X; each session gets its own row along +Z. */
    public static final int SLOT_SPACING = 1000;
    public static final int SESSION_SPACING = 2000;
    public static final int BASE_Y = 80;

    /** Smoke tests run on Fabric's game-test server, which has no custom dimensions: they build in its overworld. */
    static ServerWorld testWorld;

    public static ServerWorld world(MinecraftServer server) {
        ServerWorld w = server.getWorld(KEY);
        return w != null ? w : testWorld;
    }

    public static BlockPos origin(int slot, int sessionRow) {
        return new BlockPos(slot * SLOT_SPACING, BASE_Y, sessionRow * SESSION_SPACING);
    }
}
