package com.playgroundmod;

import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ModEntities;
import com.playgroundmod.game.Sessions;
import com.playgroundmod.game.PlaygroundCommand;
import com.playgroundmod.games.GameContent;
import com.playgroundmod.item.ModItems;
import com.playgroundmod.net.Net;
import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Playground implements ModInitializer {
    public static final String MOD_ID = "playground";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModSounds.init();
        ModBlocks.init();
        ModEntities.init();
        ModItems.init();
        Net.init();
        GameContent.commonInit();
        Sessions.init();
        PlaygroundCommand.init();
        com.playgroundmod.game.Choice.init();
        LOGGER.info("Welcome to the Playground. Please remain in your bed until the games begin.");
    }
}
