package dev.riberii.mafia.core;

import java.util.List;
import java.util.Optional;

/**
 * Long-game player-count tiers used by {@code /mafia start auto}.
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
            new Tier(6, 8,   1, 1, 1, 1, 1, 2, 350, 80,  80,  10,  7, 5, 18, 150, 45),
            new Tier(9, 12,  2, 1, 1, 1, 2, 2, 450, 90,  90,  10,  9, 5, 18, 180, 45),
            new Tier(13, 17, 3, 1, 1, 1, 2, 2, 550, 100, 100, 10, 10, 5, 17, 210, 60),
            new Tier(18, 23, 4, 2, 1, 1, 2, 2, 700, 110, 100, 10, 11, 5, 15, 210, 60),
            new Tier(24, 30, 5, 2, 2, 1, 2, 2, 800, 130, 110, 10, 11, 5, 14, 240, 60)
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
