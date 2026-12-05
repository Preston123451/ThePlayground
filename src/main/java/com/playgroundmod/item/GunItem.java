package com.playgroundmod.item;

import com.playgroundmod.ModSounds;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

import java.util.List;

public class GunItem extends Item {
    public final Guns.Spec spec;

    public GunItem(Guns.Spec spec, Settings settings) {
        super(settings);
        this.spec = spec;
    }

    public static int ammo(ItemStack stack) {
        Integer a = stack.get(ModItems.AMMO);
        return a == null ? 0 : a;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (hand != Hand.MAIN_HAND) return TypedActionResult.pass(stack);
        if (user.isSneaking() && ammo(stack) < spec.magazine()) {
            if (user instanceof ServerPlayerEntity sp) reload(sp, stack);
            return TypedActionResult.success(stack);
        }
        if (user.getItemCooldownManager().isCoolingDown(this)) return TypedActionResult.fail(stack);
        if (spec.automatic()) {
            user.setCurrentHand(hand);
            shoot(world, user, stack);
            return TypedActionResult.consume(stack);
        }
        shoot(world, user, stack);
        user.getItemCooldownManager().set(this, spec.fireInterval());
        return TypedActionResult.success(stack, false);
    }

    @Override
    public void usageTick(World world, LivingEntity user, ItemStack stack, int remainingUseTicks) {
        int used = getMaxUseTime(stack, user) - remainingUseTicks;
        if (used > 0 && used % spec.fireInterval() == 0 && user instanceof PlayerEntity p) {
            if (p.getItemCooldownManager().isCoolingDown(this)) return;
            shoot(world, p, stack);
        }
    }

    private void shoot(World world, PlayerEntity user, ItemStack stack) {
        if (world.isClient) return;
        int a = ammo(stack);
        if (a <= 0 && !user.isCreative()) {
            world.playSound(null, user.getX(), user.getY(), user.getZ(), ModSounds.DRY_FIRE, SoundCategory.PLAYERS, 1f, 1f);
            user.stopUsingItem();
            user.getItemCooldownManager().set(this, 10);
            return;
        }
        if (!user.isCreative()) stack.set(ModItems.AMMO, a - 1);
        Guns.playerFire((ServerPlayerEntity) user, spec);
    }

    public void reload(ServerPlayerEntity player, ItemStack stack) {
        if (ammo(stack) >= spec.magazine() || player.getItemCooldownManager().isCoolingDown(this)) return;
        Item ammoItem = spec == Guns.PISTOL ? ModItems.PISTOL_ROUNDS : ModItems.RIFLE_MAGAZINE;
        if (!player.isCreative()) {
            int slot = -1;
            for (int i = 0; i < player.getInventory().size(); i++) {
                if (player.getInventory().getStack(i).isOf(ammoItem)) { slot = i; break; }
            }
            if (slot < 0) {
                player.sendMessage(Text.literal("No " + (spec == Guns.PISTOL ? "rounds" : "magazines") + " left").formatted(Formatting.RED), true);
                return;
            }
            player.getInventory().getStack(slot).decrement(1);
        }
        player.stopUsingItem();
        player.getItemCooldownManager().set(this, spec.reloadTicks());
        stack.set(ModItems.AMMO, spec.magazine());
        player.getWorld().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.RELOAD, SoundCategory.PLAYERS, 1f, 1f);
    }

    @Override public UseAction getUseAction(ItemStack stack) { return UseAction.NONE; }
    @Override public int getMaxUseTime(ItemStack stack, LivingEntity user) { return 72000; }
    @Override public boolean isItemBarVisible(ItemStack stack) { return true; }
    @Override public int getItemBarStep(ItemStack stack) { return Math.round(13f * ammo(stack) / spec.magazine()); }
    @Override public int getItemBarColor(ItemStack stack) { return ammo(stack) > spec.magazine() / 4 ? 0xF2D16B : 0xE04A3A; }
    @Override public boolean allowComponentsUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) { return false; }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.literal("Ammo " + ammo(stack) + " / " + spec.magazine()).formatted(Formatting.GOLD));
        tooltip.add(Text.literal(spec.automatic() ? "Hold Use to fire" : "Use to fire").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("R or Sneak + Use to reload").formatted(Formatting.GRAY));
    }
}
