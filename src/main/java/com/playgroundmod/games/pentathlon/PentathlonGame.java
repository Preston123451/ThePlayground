package com.playgroundmod.games.pentathlon;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class PentathlonGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Five-Legged Pentathlon"; }
    @Override public String rules() { return "Five tied together. Five playground games. One clock."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
