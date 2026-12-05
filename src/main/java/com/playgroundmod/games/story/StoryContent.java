package com.playgroundmod.games.story;

import com.playgroundmod.game.Session;
import com.playgroundmod.game.Sessions;
import com.playgroundmod.net.Net;

public final class StoryContent {
    public static void commonInit() {
        Net.onAction("vote", (p, d) -> {
            Session s = Sessions.of(p);
            if (s != null && s.step() instanceof VoteStep v) v.onVote(p, d.getInt("choice"));
        });
    }
}
