package com.playgroundmod.games.marbles;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class MarblesGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Marbles"; }
    @Override public String rules() { return "Win all ten of your partner's marbles."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
