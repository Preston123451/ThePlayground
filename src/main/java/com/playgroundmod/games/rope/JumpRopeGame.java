package com.playgroundmod.games.rope;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class JumpRopeGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Jump Rope"; }
    @Override public String rules() { return "Cross the broken bridge while the giant rope swings."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
