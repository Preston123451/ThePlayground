package com.playgroundmod.game;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * One beat of the story: a game, a cutscene, a vote, a night in the dorm.
 * <p>Lifecycle: the Session calls {@link #begin()} once, then {@link #tick()} every server tick (paused while a
 * cutscene plays), until the step calls {@link #finish()}. Everything spawned through the Session
 * (contestants, guards, staff, props) is cleaned up automatically when the step ends or is retried.
 * <p>{@link #t} counts ticks since begin (excluding cutscene time). {@link #origin} is this step's own area in
 * the island dimension; build there with {@code new Arena(s.world, origin)}.
 */
public abstract class Step {
    protected Session s;
    protected BlockPos origin;
    protected int t;
    private boolean finished;

    void attach(Session session, BlockPos origin) {
        this.s = session;
        this.origin = origin;
        this.t = 0;
        this.finished = false;
    }

    public abstract void begin();

    public void tick() {}

    /** Called every tick while a cutscene plays (animate props: vans, doors...). {@link #t} does not advance. */
    public void cutsceneTick() {}

    /** Extra cleanup beyond what the Session removes automatically (e.g. block changes you want reverted). */
    public void cleanup() {}

    /** End this step; the session moves on to the next one in the Flow. */
    protected void finish() { finished = true; }

    public boolean isFinished() { return finished; }

    /**
     * A player was eliminated (killed, fell into the void, or the game called {@link Session#eliminatePlayer}).
     * Return true if the step handled it and the run continues (e.g. the night brawl just knocks you down).
     * Default false: the player is out; once every player is out, the retry screen opens.
     */
    public boolean onPlayerEliminated(ServerPlayerEntity player, String reason) { return false; }

    /** Players below this Y are eliminated (fell). */
    public int voidY() { return origin.getY() - 24; }

    /** World position relative to origin. */
    protected Vec3d at(double x, double y, double z) {
        return new Vec3d(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
    }

    protected BlockPos bp(int x, int y, int z) {
        return origin.add(x, y, z);
    }

    public int ticks() { return t; }

    void advanceTick() { t++; }
}
