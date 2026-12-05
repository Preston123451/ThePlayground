package com.playgroundmod.games.story;

import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Flow;
import com.playgroundmod.game.Island;
import com.playgroundmod.game.Roster;
import com.playgroundmod.game.Session;
import com.playgroundmod.entity.ContestantEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/** Shared story beats games can drop in front of their intro. */
public final class Transitions {
    private static final java.util.Set<String> BUILT = new java.util.HashSet<>();

    /** Build the dorm (and its staircase) once per server run for this session's row. */
    public static BlockPos dorm(Session s) {
        BlockPos o = Island.origin(Flow.SLOT_DORM, s.row);
        if (BUILT.add("dorm" + s.row + "@" + System.identityHashCode(s.server))) DormSet.build(s.world, o);
        return o;
    }

    /** Build the night-city street set once per server run for this session's row. */
    public static BlockPos street(Session s) {
        BlockPos o = Island.origin(Flow.SLOT_STREET, s.row);
        if (BUILT.add("street" + s.row + "@" + System.identityHashCode(s.server))) StreetSet.build(s.world, o);
        return o;
    }

    /**
     * The march up the pastel staircase: a line of contestants climbing past the camera, the guards'
     * voices, then a fade to black. Append your game's intro after it:
     * {@code s.playCutscene(Transitions.march(s, "GAME 3"), () -> s.playCutscene(intro, this::play))}.
     * Teleports players to the dorm door (they're off camera); the game teleports them on after.
     */
    public static Cutscene march(Session s, String caption) {
        BlockPos o = dorm(s);
        DormSet.openDoor(s.world, o, true);
        s.teleportPlayers(DormSet.doorFront(o).add(0, 0, -4), 0);
        List<ContestantEntity> marchers = new ArrayList<>();
        List<Roster.Member> ms = new ArrayList<>(s.roster.members);
        int n = Math.min(16, ms.size());
        for (int i = 0; i < n; i++) {
            Vec3d start = DormSet.stairsPoint(o, 0).add((i % 3 - 1) * 1.3, 0, -1.5 - (i / 3) * 1.6);
            ContestantEntity c = s.spawn(ms.get(i), start, 0);
            c.goal = DormSet.stairsPoint(o, 1).add((i % 3 - 1) * 1.3, 0, 0);
            c.goalSpeed = 0.9;
            marchers.add(c);
        }
        Vec3d bottom = DormSet.stairsPoint(o, 0);
        Vec3d mid = DormSet.stairsPoint(o, 0.45);
        Vec3d top = DormSet.stairsPoint(o, 0.9);
        Cutscene c = new Cutscene()
                .shot(mid.add(5, 6, 0), mid.add(5, 9, 6), bottom, mid, 90).fadeIn(15)
                .say("Loudspeaker", Cast.PA, "Players, please proceed to the next game.")
                .shot(top.add(-5, 4, 4), top.add(-4, 6, 2), mid, top, 80).title(caption, "")
                .fadeOut(20)
                .during(79, () -> {
                    for (ContestantEntity m : marchers) { m.discard(); }
                    s.npcs.removeAll(marchers);
                    DormSet.openDoor(s.world, o, false);
                });
        return c;
    }
}
