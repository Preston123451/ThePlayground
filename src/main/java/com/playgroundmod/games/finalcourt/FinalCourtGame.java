package com.playgroundmod.games.finalcourt;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class FinalCourtGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "The Final Court"; }
    @Override public String rules() { return "Reach the head of the court, or put your opponent out of it."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
