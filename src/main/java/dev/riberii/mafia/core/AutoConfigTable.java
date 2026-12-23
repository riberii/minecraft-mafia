package dev.riberii.mafia.core;

import java.util.List;
import java.util.Optional;

/**
 * Player-count tiers used by {@code /mafia start auto}.
 * Refuses games outside [6, 30]. Experimental role (Vigilante) is always 0 in auto.
 */
public final class AutoConfigTable {

    public record Tier(
            int minPlayers,
            int maxPlayers,
            int killers,
            int detectives,
            int doctors,
            int scientists,
            int detectiveReveals,
            int doctorShields,
            double borderStart,
            double borderEnd,
            int borderShrinkMinutes,
            int graceMinutes,
            int killerCooldownMinutes,
            int innocentCountdownMinutes,
            int meetingIntervalMinutes,
            int discussionSeconds,
            int voteSeconds
    ) {
        public boolean matches(int playerCount) {
            return playerCount >= minPlayers && playerCount <= maxPlayers;
        }
    }

    public static final List<Tier> DEFAULT_TIERS = List.of(
            new Tier(6, 8,   1, 1, 1, 0, 1, 2, 250, 50,  60,  5,  8, 5, 15, 120, 30),
            new Tier(9, 12,  2, 1, 1, 1, 2, 2, 400, 60,  90,  7, 10, 5, 20, 150, 45),
            new Tier(13, 17, 3, 1, 1, 1, 2, 2, 500, 75,  120, 8, 10, 5, 20, 180, 45),
            new Tier(18, 23, 4, 2, 1, 1, 2, 2, 700, 100, 150, 10, 12, 5, 20, 180, 60),
            new Tier(24, 30, 5, 2, 2, 1, 2, 2, 900, 120, 180, 10, 12, 5, 20, 210, 60)
    );

    public static final int MIN_AUTO_PLAYERS = 6;
    public static final int MAX_AUTO_PLAYERS = 30;

    private AutoConfigTable() {}

    public static Optional<Tier> select(int playerCount, List<Tier> tiers) {
        if (playerCount < MIN_AUTO_PLAYERS || playerCount > MAX_AUTO_PLAYERS) {
            return Optional.empty();
        }
        List<Tier> source = (tiers == null || tiers.isEmpty()) ? DEFAULT_TIERS : tiers;
        for (Tier tier : source) {
            if (tier.matches(playerCount)) {
                return Optional.of(tier);
            }
        }
        return Optional.empty();
    }
}
