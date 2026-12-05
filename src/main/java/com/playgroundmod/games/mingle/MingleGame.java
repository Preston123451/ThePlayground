package com.playgroundmod.games.mingle;

import com.playgroundmod.game.Game;

/** STUB: placeholder until the real game is written. Shows its title card and moves on. */
public class MingleGame extends Game {
    public static void commonInit() {}

    @Override public String title() { return "Mingle"; }
    @Override public String rules() { return "When the music stops, get into a room with exactly the number called."; }

    @Override
    public void begin() {
        s.title(title().toUpperCase(), "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
