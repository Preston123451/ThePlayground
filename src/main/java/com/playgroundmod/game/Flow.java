package com.playgroundmod.game;

import com.playgroundmod.games.finalcourt.FinalCourtGame;
import com.playgroundmod.games.glass.GlassBridgeGame;
import com.playgroundmod.games.hide.HideSeekGame;
import com.playgroundmod.games.honeycomb.HoneycombGame;
import com.playgroundmod.games.marbles.MarblesGame;
import com.playgroundmod.games.mingle.MingleGame;
import com.playgroundmod.games.night.NightBrawlStep;
import com.playgroundmod.games.pentathlon.PentathlonGame;
import com.playgroundmod.games.redlight.RedLightGame;
import com.playgroundmod.games.rope.JumpRopeGame;
import com.playgroundmod.games.sky.SkyFinalGame;
import com.playgroundmod.games.story.DormStep;
import com.playgroundmod.games.story.EndingStep;
import com.playgroundmod.games.story.HomecomingStep;
import com.playgroundmod.games.story.RecruitmentStep;
import com.playgroundmod.games.story.VoteStep;
import com.playgroundmod.games.tug.TugOfWarGame;
import com.playgroundmod.games.uprising.UprisingGame;

import java.util.List;
import java.util.function.Supplier;

/**
 * The story, in order. Three seasons, like the three seasons of a show:
 * Season 1 (the first games), then you're dragged back for Season 2, which ends in the uprising
 * (if you choose to rebel), then Season 3 and the finale.
 * <p>{@code slot} picks the area on the island (steps sharing a slot share a set, e.g. the dorm).
 * Optional entries are only reached by {@link Session#jumpTo}.
 */
public final class Flow {
    public record Entry(String id, int slot, boolean optional, Supplier<Step> factory) {}

    public static final int SLOT_STREET = 0, SLOT_DORM = 1, SLOT_REDLIGHT = 2, SLOT_HONEYCOMB = 3, SLOT_TUG = 4,
            SLOT_MARBLES = 5, SLOT_GLASS = 6, SLOT_FINAL = 7, SLOT_PENTATHLON = 8, SLOT_MINGLE = 9, SLOT_UPRISING = 10,
            SLOT_HIDE = 11, SLOT_ROPE = 12, SLOT_SKY = 13, SLOT_NIGHT = 14;

    public static final List<Entry> ENTRIES = List.of(
            // ---------------- Season 1
            new Entry("recruit", SLOT_STREET, false, RecruitmentStep::new),
            new Entry("wake_s1", SLOT_DORM, false, () -> new DormStep(DormStep.WAKE_S1)),
            new Entry("g1_redlight", SLOT_REDLIGHT, false, () -> new RedLightGame(false)),
            new Entry("vote_1", SLOT_DORM, false, () -> new VoteStep(1)),
            new Entry("g2_honeycomb", SLOT_HONEYCOMB, false, HoneycombGame::new),
            new Entry("night_1", SLOT_NIGHT, false, NightBrawlStep::new),
            new Entry("g3_tug", SLOT_TUG, false, TugOfWarGame::new),
            new Entry("g4_marbles", SLOT_MARBLES, false, MarblesGame::new),
            new Entry("g5_glass", SLOT_GLASS, false, GlassBridgeGame::new),
            new Entry("g6_final", SLOT_FINAL, false, FinalCourtGame::new),
            new Entry("home_s1", SLOT_STREET, false, HomecomingStep::new),
            // ---------------- Season 2
            new Entry("wake_s2", SLOT_DORM, false, () -> new DormStep(DormStep.WAKE_S2)),
            new Entry("g7_redlight", SLOT_REDLIGHT, false, () -> new RedLightGame(true)),
            new Entry("vote_2", SLOT_DORM, false, () -> new VoteStep(2)),
            new Entry("g8_pentathlon", SLOT_PENTATHLON, false, PentathlonGame::new),
            new Entry("vote_3", SLOT_DORM, false, () -> new VoteStep(3)),
            new Entry("g9_mingle", SLOT_MINGLE, false, MingleGame::new),
            new Entry("vote_4", SLOT_DORM, false, () -> new VoteStep(4)),
            new Entry("uprising", SLOT_UPRISING, true, UprisingGame::new),
            // ---------------- Season 3
            new Entry("wake_s3", SLOT_DORM, false, () -> new DormStep(DormStep.WAKE_S3)),
            new Entry("g10_hide", SLOT_HIDE, false, HideSeekGame::new),
            new Entry("g11_rope", SLOT_ROPE, false, JumpRopeGame::new),
            new Entry("g12_sky", SLOT_SKY, false, SkyFinalGame::new),
            new Entry("ending", SLOT_STREET, false, () -> new EndingStep(false)),
            new Entry("ending_rebel", SLOT_STREET, true, () -> new EndingStep(true))
    );

    public static int indexOf(String id) {
        for (int i = 0; i < ENTRIES.size(); i++) if (ENTRIES.get(i).id().equals(id)) return i;
        throw new IllegalArgumentException("No step " + id);
    }
}
