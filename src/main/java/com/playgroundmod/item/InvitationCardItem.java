package com.playgroundmod.item;

import com.playgroundmod.game.Sessions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/** The calling card. Use it to dial the number on the back and be taken to the Playground (or back to where you left off). */
public class InvitationCardItem extends Item {
    public InvitationCardItem(Settings settings) { super(settings); }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        if (user instanceof ServerPlayerEntity sp) Sessions.startOrResume(sp);
        return TypedActionResult.success(user.getStackInHand(hand), world.isClient);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.literal("Just a phone number and a playing-card heart.").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("Use to call. Do you want to play a game?").formatted(Formatting.GOLD));
    }
}
