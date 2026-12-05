package com.playgroundmod.games.uprising;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class UprisingGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Uprising"; }
    @Override public String rules() { return "Take the control room."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
