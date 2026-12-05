package com.playgroundmod.games.honeycomb;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class HoneycombGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Honeycomb"; }
    @Override public String rules() { return "Carve the shape out of the candy without cracking it."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
