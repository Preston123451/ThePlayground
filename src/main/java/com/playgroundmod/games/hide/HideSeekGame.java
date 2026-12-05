package com.playgroundmod.games.hide;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class HideSeekGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Hide and Seek"; }
    @Override public String rules() { return "Blue hides with keys. Red seeks with knives."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
