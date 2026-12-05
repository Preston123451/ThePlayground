package com.playgroundmod.item;

import com.mojang.serialization.Codec;
import com.playgroundmod.Playground;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.component.ComponentType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;

public final class ModItems {
    public static final ComponentType<Integer> AMMO = Registry.register(Registries.DATA_COMPONENT_TYPE, Playground.id("ammo"),
            ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());

    public static final Item GUARD_RIFLE = reg("guard_rifle", new GunItem(Guns.RIFLE,
            new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON).component(AMMO, Guns.RIFLE.magazine())));
    public static final Item CONDUCTOR_PISTOL = reg("conductor_pistol", new GunItem(Guns.PISTOL,
            new Item.Settings().maxCount(1).rarity(Rarity.EPIC).component(AMMO, Guns.PISTOL.magazine())));
    public static final Item RIFLE_MAGAZINE = reg("rifle_magazine", new Item(new Item.Settings().maxCount(16)));
    public static final Item PISTOL_ROUNDS = reg("pistol_rounds", new Item(new Item.Settings().maxCount(32)));
    public static final Item INVITATION_CARD = reg("invitation_card", new InvitationCardItem(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));
    public static final Item GOLD_CHIP = reg("gold_chip", new Item(new Item.Settings().maxCount(64).rarity(Rarity.UNCOMMON)));

    public static final RegistryKey<ItemGroup> GROUP = RegistryKey.of(RegistryKeys.ITEM_GROUP, Playground.id("main"));

    private static Item reg(String name, Item item) {
        return Registry.register(Registries.ITEM, Playground.id(name), item);
    }

    public static void init() {
        Registry.register(Registries.ITEM_GROUP, GROUP, FabricItemGroup.builder()
                .icon(() -> new ItemStack(INVITATION_CARD))
                .displayName(Text.literal("The Playground"))
                .entries((ctx, entries) -> {
                    entries.add(INVITATION_CARD);
                    entries.add(GUARD_RIFLE);
                    entries.add(CONDUCTOR_PISTOL);
                    entries.add(RIFLE_MAGAZINE);
                    entries.add(PISTOL_ROUNDS);
                    entries.add(GOLD_CHIP);
                    com.playgroundmod.block.ModBlocks.addToGroup(entries);
                })
                .build());
        Guns.init();
    }
}
