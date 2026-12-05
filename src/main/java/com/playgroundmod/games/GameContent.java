package com.playgroundmod.games;

/**
 * Common (both sides) init hooks for every game package: action handlers, blocks, entities.
 * Each game owns its own commonInit(); keep this list in Flow order.
 */
public final class GameContent {
    public static void commonInit() {
        com.playgroundmod.games.story.StoryContent.commonInit();
        com.playgroundmod.games.redlight.RedLightGame.commonInit();
        com.playgroundmod.games.honeycomb.HoneycombGame.commonInit();
        com.playgroundmod.games.night.NightBrawlStep.commonInit();
        com.playgroundmod.games.tug.TugOfWarGame.commonInit();
        com.playgroundmod.games.marbles.MarblesGame.commonInit();
        com.playgroundmod.games.glass.GlassBridgeGame.commonInit();
        com.playgroundmod.games.finalcourt.FinalCourtGame.commonInit();
        com.playgroundmod.games.pentathlon.PentathlonGame.commonInit();
        com.playgroundmod.games.mingle.MingleGame.commonInit();
        com.playgroundmod.games.uprising.UprisingGame.commonInit();
        com.playgroundmod.games.hide.HideSeekGame.commonInit();
        com.playgroundmod.games.rope.JumpRopeGame.commonInit();
        com.playgroundmod.games.sky.SkyFinalGame.commonInit();
    }
}
