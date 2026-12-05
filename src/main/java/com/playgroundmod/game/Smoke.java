package com.playgroundmod.game;

import com.playgroundmod.Playground;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Developer smoke test: `/playground smoke` (server console). Runs every step of the Flow in order with no
 * player attached: builds each set, spawns everyone, fast-forwards cutscenes and ticks the step for a while.
 * Any exception is logged with the step id. Results print as "SMOKE ..." lines in the log.
 */
public final class Smoke {
    private static Session session;
    private static int index, ticks;
    private static final List<String> results = new ArrayList<>();
    private static final int TICKS_PER_STEP = 200;
    public static boolean done;

    public static List<String> results() { return results; }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Smoke::tick);
    }

    public static void start(MinecraftServer server) {
        if (server.getWorld(Island.KEY) == null) Island.testWorld = server.getOverworld();
        session = new Session(server, UUID.randomUUID(), 900);
        session.members.clear();
        session.playerNumber = 218;
        session.roster = Roster.generate(1, 80, 218, session.rng);
        index = 0;
        done = false;
        results.clear();
        enter();
    }

    private static void enter() {
        String id = Flow.ENTRIES.get(index).id();
        ticks = 0;
        try {
            Debug.prepareFor(session, id);
            session.enterStep(index);
            Playground.LOGGER.info("SMOKE begin {} ok ({} npcs)", id, session.npcs.size());
        } catch (Throwable t) {
            Playground.LOGGER.error("SMOKE begin {} FAILED", id, t);
            results.add(id + ": begin FAILED " + t);
            ticks = TICKS_PER_STEP;
        }
    }

    private static void tick(MinecraftServer server) {
        if (session == null) return;
        String id = Flow.ENTRIES.get(index).id();
        try {
            if (session.inCutscene()) session.skipCutsceneForTest();
            session.tick();
        } catch (Throwable t) {
            Playground.LOGGER.error("SMOKE tick {} FAILED at {}", id, ticks, t);
            results.add(id + ": tick FAILED " + t);
            ticks = TICKS_PER_STEP;
        }
        ticks++;
        boolean moved = session.index != Flow.indexOf(id);
        if (ticks >= TICKS_PER_STEP || moved) {
            if (moved) Playground.LOGGER.info("SMOKE {} advanced on its own to {}", id, session.stepId());
            else results.add(id + ": ok");
            index++;
            if (index >= Flow.ENTRIES.size()) {
                session.shutdown();
                session = null;
                Playground.LOGGER.info("SMOKE DONE");
                done = true;
                for (String r : results) Playground.LOGGER.info("SMOKE RESULT {}", r);
                return;
            }
            enter();
        }
    }
}
