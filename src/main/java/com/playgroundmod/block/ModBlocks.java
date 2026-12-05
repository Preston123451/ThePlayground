package com.playgroundmod.block;

import com.playgroundmod.Playground;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * Set-dressing blocks for the island. All are plain full cubes with one texture
 * (textures/block/NAME.png), some glow. Games may register their own special blocks in their own packages.
 */
public final class ModBlocks {
    private static final List<Block> ALL = new ArrayList<>();

    // Dormitory
    public static final Block DORM_TILE = deco("dorm_tile", 0, MapColor.LIGHT_BLUE_GRAY, BlockSoundGroup.STONE);
    public static final Block DORM_WALL = deco("dorm_wall", 0, MapColor.LIGHT_GRAY, BlockSoundGroup.STONE);
    public static final Block BUNK_FRAME = deco("bunk_frame", 0, MapColor.IRON_GRAY, BlockSoundGroup.METAL);
    public static final Block BUNK_MATTRESS = deco("bunk_mattress", 0, MapColor.WHITE, BlockSoundGroup.WOOL);
    public static final Block CEILING_LIGHT = deco("ceiling_light", 15, MapColor.WHITE, BlockSoundGroup.GLASS);
    // The games' painted sets
    public static final Block SKY_MURAL = deco("sky_mural", 0, MapColor.LIGHT_BLUE, BlockSoundGroup.STONE);
    public static final Block CLOUD_MURAL = deco("cloud_mural", 0, MapColor.WHITE, BlockSoundGroup.STONE);
    public static final Block PLAYGROUND_MURAL = deco("playground_mural", 0, MapColor.PINK, BlockSoundGroup.STONE);
    public static final Block PASTEL_PINK = deco("pastel_pink", 0, MapColor.PINK, BlockSoundGroup.STONE);
    public static final Block PASTEL_MINT = deco("pastel_mint", 0, MapColor.LIME, BlockSoundGroup.STONE);
    public static final Block PASTEL_YELLOW = deco("pastel_yellow", 0, MapColor.YELLOW, BlockSoundGroup.STONE);
    public static final Block PASTEL_BLUE = deco("pastel_blue", 0, MapColor.LIGHT_BLUE, BlockSoundGroup.STONE);
    public static final Block PASTEL_LILAC = deco("pastel_lilac", 0, MapColor.PURPLE, BlockSoundGroup.STONE);
    public static final Block COURT_SAND = deco("court_sand", 0, MapColor.PALE_YELLOW, BlockSoundGroup.SAND);
    public static final Block COURT_LINE = deco("court_line", 0, MapColor.WHITE, BlockSoundGroup.SAND);
    public static final Block FIELD_DIRT = deco("field_dirt", 0, MapColor.DIRT_BROWN, BlockSoundGroup.GRAVEL);
    public static final Block VILLAGE_WALL = deco("village_wall", 0, MapColor.TERRACOTTA_WHITE, BlockSoundGroup.STONE);
    public static final Block VILLAGE_ROOF = deco("village_roof", 0, MapColor.TERRACOTTA_BLUE, BlockSoundGroup.STONE);
    // Facility
    public static final Block FACILITY_CONCRETE = deco("facility_concrete", 0, MapColor.GRAY, BlockSoundGroup.STONE);
    public static final Block FACILITY_DOOR = deco("facility_door", 0, MapColor.RED, BlockSoundGroup.METAL);
    public static final Block CONTROL_PANEL = deco("control_panel", 6, MapColor.BLACK, BlockSoundGroup.METAL);
    public static final Block NEON_PINK = deco("neon_pink", 15, MapColor.PINK, BlockSoundGroup.GLASS);
    public static final Block NEON_TEAL = deco("neon_teal", 15, MapColor.CYAN, BlockSoundGroup.GLASS);
    public static final Block GOLD_PANEL = deco("gold_panel", 0, MapColor.GOLD, BlockSoundGroup.METAL);
    // City
    public static final Block ASPHALT = deco("asphalt", 0, MapColor.BLACK, BlockSoundGroup.STONE);
    public static final Block ROAD_LINE = deco("road_line", 0, MapColor.YELLOW, BlockSoundGroup.STONE);
    public static final Block CITY_WINDOW = deco("city_window", 12, MapColor.YELLOW, BlockSoundGroup.GLASS);
    public static final Block SUBWAY_TILE = deco("subway_tile", 0, MapColor.WHITE, BlockSoundGroup.STONE);

    private static Block deco(String name, int light, MapColor color, BlockSoundGroup sound) {
        Block b = Registry.register(Registries.BLOCK, Playground.id(name),
                new Block(AbstractBlock.Settings.create().mapColor(color).strength(-1f, 3600000f).sounds(sound).luminance(s -> light).dropsNothing()));
        Registry.register(Registries.ITEM, Playground.id(name), new BlockItem(b, new Item.Settings()));
        ALL.add(b);
        return b;
    }

    public static List<Block> all() { return ALL; }

    public static void addToGroup(ItemGroup.Entries entries) {
        for (Block b : ALL) entries.add(b);
    }

    public static void init() {}
}
