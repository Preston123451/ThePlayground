package com.playgroundmod.games.glass;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class GlassBridgeGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Glass Stepping Stones"; }
    @Override public String rules() { return "Cross the bridge. One pane in each pair is tempered glass."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
