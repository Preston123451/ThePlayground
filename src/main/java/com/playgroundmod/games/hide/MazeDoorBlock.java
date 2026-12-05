package com.playgroundmod.games.hide;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** A locked maze door (or exit). Right-click with a maze key to unlock the whole door panel. Works in adventure mode. */
public class MazeDoorBlock extends Block {
    public MazeDoorBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected ItemActionResult onUseWithItem(ItemStack stack, BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!stack.isOf(HideSeekGame.MAZE_KEY)) return ItemActionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!world.isClient) open(world, pos);
        return ItemActionResult.success(world.isClient);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient) player.sendMessage(Text.literal("Locked. Blue players carry the keys.").formatted(Formatting.GRAY), true);
        return ActionResult.SUCCESS;
    }

    /** Remove every connected block of this door (up to 40). */
    public static void open(World world, BlockPos start) {
        Block type = world.getBlockState(start).getBlock();
        if (!(type instanceof MazeDoorBlock)) return;
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start);
        while (!q.isEmpty() && seen.size() < 40) {
            BlockPos p = q.poll();
            if (!seen.add(p)) continue;
            world.setBlockState(p, net.minecraft.block.Blocks.AIR.getDefaultState(), 3);
            for (Direction d : Direction.values()) {
                BlockPos n = p.offset(d);
                if (!seen.contains(n) && world.getBlockState(n).isOf(type)) q.add(n);
            }
        }
        world.playSound(null, start, SoundEvents.BLOCK_IRON_DOOR_OPEN, SoundCategory.BLOCKS, 1.5f, 0.8f);
        if (world instanceof ServerWorld sw)
            sw.spawnParticles(ParticleTypes.CLOUD, start.getX() + 0.5, start.getY() + 1, start.getZ() + 0.5, 8, 0.6, 0.8, 0.6, 0.01);
    }
}
