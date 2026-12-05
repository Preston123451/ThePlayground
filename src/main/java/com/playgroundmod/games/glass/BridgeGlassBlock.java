package com.playgroundmod.games.glass;

import net.minecraft.block.BlockState;
import net.minecraft.block.TransparentBlock;
import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Bridge glass. Tempered and fragile panes look identical; fragile shatters the moment anything stands on it. */
public class BridgeGlassBlock extends TransparentBlock {
    private final boolean fragile;

    public BridgeGlassBlock(boolean fragile, Settings settings) {
        super(settings);
        this.fragile = fragile;
    }

    public boolean isFragile() { return fragile; }

    @Override
    public void onSteppedOn(World world, BlockPos pos, BlockState state, Entity entity) {
        if (fragile && !world.isClient && !entity.isSpectator()) GlassBridgeGame.shatter((ServerWorld) world, pos);
        super.onSteppedOn(world, pos, state, entity);
    }

    @Override
    public void onLandedUpon(World world, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        if (fragile && !world.isClient && !entity.isSpectator()) GlassBridgeGame.shatter((ServerWorld) world, pos);
        super.onLandedUpon(world, state, pos, entity, fallDistance);
    }
}
