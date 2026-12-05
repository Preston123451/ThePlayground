package com.playgroundmod.test;

import com.playgroundmod.game.Smoke;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;

/** Runs every step of the story with no player: builds, spawns, cutscene events, a few hundred ticks each. */
public class PlaygroundGameTests implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 12000)
    public void wholeStorySmoke(TestContext ctx) {
        Smoke.start(ctx.getWorld().getServer());
        poll(ctx);
    }

    private void poll(TestContext ctx) {
        ctx.waitAndRun(40, () -> {
            if (!Smoke.done) { poll(ctx); return; }
            String failed = String.join("\n", Smoke.results().stream().filter(r -> r.contains("FAILED")).toList());
            if (!failed.isEmpty()) ctx.throwGameTestException("Smoke failures:\n" + failed);
            ctx.complete();
        });
    }
}
