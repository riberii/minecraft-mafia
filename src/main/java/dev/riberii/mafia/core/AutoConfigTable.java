package dev.riberii.mafia.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 25 exact per-player-count scenarios (6..30) used by {@code /mafia start auto}
 * and {@code /mafia settings auto <6-30>}.
 *
 * Every auto game has:
 * - exactly 1 Mafia Boss (included inside {@code impostors})
 * - Tracker: 0 (6-7), 1 (8-17), 2 (18-30)
 * - Vigilante: 0 (6-8), 1 (9-19), 2 (20-30)
 * - killer cooldown 0
 * - innocent countdown 1 minute
 * - Lights Out 15s
 * - Sneaky Murderer 20s / 180s
 * - Tracker 10s / 90s
 * - Final Hunt 3m / Final Showdown 60s
 * - killer damage multiplier 1.25x
 */
public final class AutoConfigTable {

    public record Row(
            int players,
            int impostors,
            int normalKillers,
            int boss,
            int sneaky,
            int detectives,
            int doctors,
            int scientists,
            int trackers,
            int vigilantes,
            int reveals,
            int shields,
            double borderStart,
            double borderEnd,
            int borderShrinkMinutes,
            int graceMinutes,
            int meetingIntervalMinutes,
            int discussionSeconds,
            int voteSeconds
    ) {}

    public static final int MIN_AUTO_PLAYERS = 6;
    public static final int MAX_AUTO_PLAYERS = 30;

    // Shared auto defaults
    public static final int SHARED_KILLER_COOLDOWN_MINUTES = 0;
    public static final int SHARED_INNOCENT_COUNTDOWN_MINUTES = 1;
    public static final int SHARED_LIGHTS_OUT_SECONDS = 15;
    public static final int SHARED_SNEAKY_DURATION_SECONDS = 20;
    public static final int SHARED_SNEAKY_COOLDOWN_SECONDS = 180;
    public static final int SHARED_TRACKER_DURATION_SECONDS = 10;
    public static final int SHARED_TRACKER_COOLDOWN_SECONDS = 90;
    public static final int SHARED_FINAL_HUNT_MINUTES = 3;
    public static final int SHARED_SHOWDOWN_SECONDS = 60;
    public static final double SHARED_KILLER_DAMAGE_MULTIPLIER = 1.25;

    public static final Map<Integer, Row> DEFAULT_TABLE = buildDefaultTable();

    public static int defaultTrackersFor(int playerCount) {
        if (playerCount <= 7) return 0;
        if (playerCount <= 17) return 1;
        return 2;
    }

    public static int defaultVigilantesFor(int playerCount) {
        if (playerCount <= 8) return 0;
        if (playerCount <= 19) return 1;
        return 2;
    }

    private static Map<Integer, Row> buildDefaultTable() {
        Map<Integer, Row> map = new LinkedHashMap<>();
        // Players, Impostors, Normal, Boss, Sneaky, Det, Doc, Sci, Reveals, Shields, BorderStart, BorderEnd, ShrinkMin, GraceMin, MeetMin, DiscussS, VoteS
        add(map,  6, 2, 1, 1, 0, 1, 1, 0, 1, 1, 150, 30, 20, 3, 6,  60, 30);
        add(map,  7, 2, 1, 1, 0, 1, 1, 0, 1, 1, 164, 32, 21, 3, 6,  65, 30);
        add(map,  8, 2, 1, 1, 0, 1, 1, 1, 1, 1, 178, 34, 22, 3, 6,  70, 30);
        add(map,  9, 3, 1, 1, 1, 1, 1, 1, 2, 1, 192, 36, 23, 3, 6,  75, 30);
        add(map, 10, 3, 1, 1, 1, 1, 1, 1, 2, 2, 206, 38, 24, 3, 6,  80, 30);
        add(map, 11, 3, 1, 1, 1, 1, 1, 1, 2, 2, 220, 40, 25, 3, 7,  85, 30);
        add(map, 12, 4, 2, 1, 1, 2, 1, 1, 2, 2, 234, 42, 26, 4, 7,  90, 30);
        add(map, 13, 4, 2, 1, 1, 2, 1, 1, 2, 2, 248, 44, 27, 4, 7,  95, 45);
        add(map, 14, 4, 2, 1, 1, 2, 2, 1, 2, 2, 262, 46, 28, 4, 7, 100, 45);
        add(map, 15, 4, 2, 1, 1, 2, 2, 1, 2, 2, 276, 48, 29, 4, 7, 105, 45);
        add(map, 16, 5, 2, 1, 2, 2, 2, 1, 2, 2, 290, 50, 30, 4, 7, 110, 45);
        add(map, 17, 5, 2, 1, 2, 2, 2, 1, 2, 2, 304, 52, 31, 4, 7, 115, 45);
        add(map, 18, 5, 2, 1, 2, 2, 2, 1, 2, 2, 318, 54, 32, 4, 8, 120, 45);
        add(map, 19, 6, 3, 1, 2, 2, 2, 1, 2, 2, 332, 56, 33, 4, 8, 125, 45);
        add(map, 20, 6, 3, 1, 2, 3, 2, 1, 2, 2, 346, 58, 34, 4, 8, 130, 45);
        add(map, 21, 6, 3, 1, 2, 3, 2, 1, 2, 2, 360, 60, 35, 5, 8, 135, 45);
        add(map, 22, 6, 3, 1, 2, 3, 2, 2, 2, 2, 374, 62, 36, 5, 8, 140, 45);
        add(map, 23, 7, 3, 1, 3, 3, 2, 2, 2, 2, 388, 64, 37, 5, 8, 145, 45);
        add(map, 24, 7, 3, 1, 3, 3, 3, 2, 2, 2, 402, 66, 38, 5, 8, 150, 45);
        add(map, 25, 7, 3, 1, 3, 3, 3, 2, 2, 2, 416, 68, 39, 5, 9, 155, 45);
        add(map, 26, 7, 3, 1, 3, 3, 3, 2, 2, 2, 430, 70, 40, 5, 9, 160, 45);
        add(map, 27, 8, 4, 1, 3, 3, 3, 2, 2, 2, 444, 72, 41, 5, 9, 165, 45);
        add(map, 28, 8, 4, 1, 3, 3, 3, 2, 2, 2, 458, 74, 42, 5, 9, 170, 45);
        add(map, 29, 8, 4, 1, 3, 3, 3, 2, 2, 2, 472, 76, 43, 5, 9, 175, 45);
        add(map, 30, 8, 4, 1, 3, 3, 3, 2, 2, 2, 486, 78, 44, 5, 9, 180, 45);
        return Collections.unmodifiableMap(map);
    }

    private static void add(Map<Integer, Row> map,
                            int players, int impostors, int normal, int boss, int sneaky,
                            int det, int doc, int sci, int reveals, int shields,
                            double borderStart, double borderEnd, int shrinkMin,
                            int graceMin, int meetMin, int discussS, int voteS) {
        map.put(players, new Row(
                players, impostors, normal, boss, sneaky,
                det, doc, sci, defaultTrackersFor(players), defaultVigilantesFor(players),
                reveals, shields,
                borderStart, borderEnd, shrinkMin,
                graceMin, meetMin, discussS, voteS
        ));
    }

    private AutoConfigTable() {}

    public static Optional<Row> select(int playerCount, Map<Integer, Row> table) {
        if (playerCount < MIN_AUTO_PLAYERS || playerCount > MAX_AUTO_PLAYERS) {
            return Optional.empty();
        }
        Map<Integer, Row> source = (table == null || table.isEmpty()) ? DEFAULT_TABLE : table;
        Row row = source.get(playerCount);
        if (row != null) return Optional.of(row);
        return Optional.ofNullable(DEFAULT_TABLE.get(playerCount));
    }

    /** Copies defaults into a mutable map for config writes/tests. */
    public static Map<Integer, Row> copyDefaults() {
        return new HashMap<>(DEFAULT_TABLE);
    }
}
