package com.playgroundmod.games.night;

import com.playgroundmod.game.Step;

/** STUB: the first night's lights-out brawl in the dorm. */
public class NightBrawlStep extends Step {
    public static void commonInit() {}

    @Override
    public void begin() {
        s.title("LIGHTS OUT", "(coming soon)", 60);
    }

    @Override
    public void tick() {
        if (t > 60) finish();
    }
}
