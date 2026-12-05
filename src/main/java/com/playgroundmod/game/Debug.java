package com.playgroundmod.game;

/** Makes a jumped-to step playable: the right season and enough contestants for it. */
final class Debug {
    static void prepareFor(Session s, String id) {
        int idx = Flow.indexOf(id);
        int s2 = Flow.indexOf("wake_s2"), s3 = Flow.indexOf("wake_s3");
        int season = idx >= s3 ? 3 : idx >= s2 ? 2 : 1;
        if (s.season != season || s.roster.size() < 2) {
            s.season = season;
            s.roster = Roster.generate(season, wantedFor(id), s.playerNumber, s.rng);
        }
    }

    static int wantedFor(String id) {
        return switch (id) {
            case "g1_redlight", "g7_redlight", "wake_s1", "wake_s2", "recruit" -> 80;
            case "g2_honeycomb", "night_1", "vote_1" -> 44;
            case "g3_tug" -> 30;
            case "g4_marbles" -> 19;
            case "g5_glass" -> 15;
            case "g6_final" -> 1;
            case "g8_pentathlon", "vote_2" -> 44;
            case "g9_mingle", "vote_3" -> 30;
            case "vote_4", "uprising", "wake_s3" -> 20;
            case "g10_hide" -> 19;
            case "g11_rope" -> 11;
            case "g12_sky" -> 5;
            default -> 40;
        };
    }
}
