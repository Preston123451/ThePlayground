package com.playgroundmod.games.tug;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class TugOfWarGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Tug of War"; }
    @Override public String rules() { return "Ten against ten. The losing team falls."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
