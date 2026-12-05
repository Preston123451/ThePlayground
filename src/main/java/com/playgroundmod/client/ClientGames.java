package com.playgroundmod.client;

/** Client hooks of every game package. */
public final class ClientGames {
    public static void init() {
        com.playgroundmod.games.redlight.client.RedLightClient.init();
        com.playgroundmod.games.honeycomb.client.HoneycombClient.init();
        com.playgroundmod.games.night.client.NightBrawlClient.init();
        com.playgroundmod.games.tug.client.TugOfWarClient.init();
        com.playgroundmod.games.marbles.client.MarblesClient.init();
        com.playgroundmod.games.glass.client.GlassBridgeClient.init();
        com.playgroundmod.games.finalcourt.client.FinalCourtClient.init();
        com.playgroundmod.games.pentathlon.client.PentathlonClient.init();
        com.playgroundmod.games.mingle.client.MingleClient.init();
        com.playgroundmod.games.uprising.client.UprisingClient.init();
        com.playgroundmod.games.hide.client.HideSeekClient.init();
        com.playgroundmod.games.rope.client.JumpRopeClient.init();
        com.playgroundmod.games.sky.client.SkyFinalClient.init();
    }
}
