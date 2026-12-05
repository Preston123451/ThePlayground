package com.playgroundmod.game;

import java.util.List;

/** The named characters. Original cast; each season brings its own faces. */
public final class Cast {
    public record Character(String name, int number, int variant, float skill, float speed, float strength,
                            float aggression, float nerve, String blurb) {}

    // Speaker colours for dialog.
    public static final int CONDUCTOR = 0xE9C46A;   // the host, gold mask
    public static final int PA = 0xF4A6B8;          // the facility loudspeaker
    public static final int PIP = 0xFF7AA8;         // Miss Pip, the giant music-box doll
    public static final int GENTLEMAN = 0xA9C1D9;   // the recruiter
    public static final int GUARD = 0xE05555;
    public static final int FRIEND = 0x8FE3B0;
    public static final int RIVAL = 0xFF9D5C;
    public static final int ELDER = 0xD7C7FF;
    public static final int YOU = 0x7FD3FF;
    public static final int CROWD = 0xCCCCCC;

    // Season 1
    public static final Character TOMAS = new Character("Tomas", 99, 3, 0.62f, 0.6f, 0.55f, 0.15f, 0.55f,
            "Delivery driver. Sat next to you in the van. Talks too much when he's scared.");
    public static final Character VIKTOR = new Character("Viktor", 7, 12, 0.92f, 0.82f, 0.97f, 0.95f, 0.9f,
            "Ex-boxer with debts to people who don't send letters. Will do anything.");
    public static final Character RUBY = new Character("Ruby", 333, 9, 0.9f, 0.75f, 0.4f, 0.6f, 0.85f,
            "Card sharp. Smiles at you while she counts your marbles.");
    public static final Character GRANDMA_SUN = new Character("Grandma Sun", 120, 6, 0.8f, 0.3f, 0.35f, 0.05f, 0.95f,
            "Knows every playground game. Shares her tricks, if you're kind to her.");
    public static final Character DEV = new Character("Dev", 271, 1, 0.78f, 0.7f, 0.6f, 0.3f, 0.7f,
            "Engineer. Counts everything. Was going to be the smart one.");

    // Season 2
    public static final Character SERGEANT = new Character("Sergeant Okafor", 404, 14, 0.95f, 0.85f, 0.9f, 0.5f, 1.0f,
            "Ex-soldier who came back on purpose. Wants the people running this, not the money.");
    public static final Character MAE = new Character("Mae", 222, 5, 0.75f, 0.85f, 0.45f, 0.2f, 0.6f,
            "Paramedic. Pregnant, and not telling anyone.");
    public static final Character LUCKY = new Character("Lucky", 88, 10, 0.6f, 0.65f, 0.7f, 0.8f, 0.4f,
            "Crypto influencer. Lost everyone's savings. Votes O every time.");

    // Season 3
    public static final Character JUN = new Character("Jun", 600, 15, 0.97f, 0.9f, 0.85f, 0.85f, 0.97f,
            "Quiet. Never blinks. You never see him lose.");
    public static final Character IRIS = new Character("Iris", 17, 8, 0.85f, 0.8f, 0.5f, 0.1f, 0.85f,
            "Ran the night shift of a mental hospital. Nothing in here scares her.");

    public static List<Character> forSeason(int season) {
        return switch (season) {
            case 1 -> List.of(TOMAS, VIKTOR, RUBY, GRANDMA_SUN, DEV);
            case 2 -> List.of(SERGEANT, MAE, LUCKY);
            default -> List.of(JUN, IRIS);
        };
    }
}
