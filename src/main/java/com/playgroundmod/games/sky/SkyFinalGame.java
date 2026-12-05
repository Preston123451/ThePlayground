package com.playgroundmod.games.sky;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class SkyFinalGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "The Sky Court"; }
    @Override public String rules() { return "Three towers. Each round, someone must fall."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
