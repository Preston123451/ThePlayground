package com.playgroundmod.games.mingle;

import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.game.Session;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Mass eliminations. A guard can only aim at one target at a time, so jobs wait until a free guard is near.
 * Tick it from both tick() and cutsceneTick() so shots keep landing during the end cutscene.
 */
public final class ExecutionQueue {
    private record Job(LivingEntity target, int due) {}
    private final List<Job> jobs = new ArrayList<>();
    private int now;

    public void add(ContestantEntity c, int delay) {
        if (Session.marked(c)) return;
        c.memoB = -999;
        c.frozen = true;
        c.fightTarget = null;
        c.goal = null;
        jobs.add(new Job(c, now + delay));
    }

    public void addPlayer(ServerPlayerEntity p, int delay) {
        jobs.add(new Job(p, now + delay));
    }

    public boolean idle() { return jobs.isEmpty(); }

    public void tick(Session s) {
        now++;
        Iterator<Job> it = jobs.iterator();
        while (it.hasNext()) {
            Job j = it.next();
            if (j.due > now) continue;
            LivingEntity t = j.target;
            if (!t.isAlive() || t.isRemoved() || (t instanceof ServerPlayerEntity p && (s.isOut(p) || p.isSpectator()))) { it.remove(); continue; }
            GuardEntity best = null;
            double bd = Double.MAX_VALUE;
            boolean any = false;
            for (GuardEntity g : s.guards) {
                if (!g.isAlive()) continue;
                any = true;
                if (g.busy()) continue;
                double d = g.squaredDistanceTo(t);
                if (d < bd) { bd = d; best = g; }
            }
            if (best != null) { best.execute(t, 3); it.remove(); }
            else if (!any) {
                if (t instanceof ServerPlayerEntity p) s.eliminatePlayer(p, "Eliminated");
                else t.damage(s.world.getDamageSources().genericKill(), 1000f);
                it.remove();
            }
        }
    }
}
