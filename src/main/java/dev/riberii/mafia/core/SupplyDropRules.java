package dev.riberii.mafia.core;

/**
 * Pure rules for Supply Drops (no Bukkit imports).
 * - Every 4 minutes after grace, spawn 1 drop per 6 living players (min 2).
 * - Expires after 2 minutes.
 * - Claiming takes 5s standing on the drop with at most 1 other living player within 10 blocks.
 */
public final class SupplyDropRules {

    public static final long SPAWN_INTERVAL_MS = 4L * 60L * 1000L; // 4 minutes
    public static final long EXPIRY_MS = 2L * 60L * 1000L;         // 2 minutes
    public static final long CLAIM_DURATION_MS = 5L * 1000L;       // 5 seconds
    public static final double CROWD_RADIUS_BLOCKS = 10.0;
    public static final int MAX_OTHER_PLAYERS_WITHIN_RADIUS = 1;
    public static final double CLAIM_RADIUS_BLOCKS = 2.5;
    public static final double MIN_SEPARATION_BLOCKS = 45.0;

    public enum ClaimState {
        NOT_CLAIMING,
        TOO_CROWDED,
        PROGRESSING,
        CLAIMED
    }

    private SupplyDropRules() {}

    public static int computeDropCount(int livingPlayers) {
        return Math.max(2, livingPlayers / 6);
    }

    public static boolean isPhaseAllowedForSpawning(GamePhase phase) {
        return phase == GamePhase.SURVIVAL || phase == GamePhase.FINAL_HUNT;
    }

    public static boolean isTooCrowded(int otherLivingPlayersWithin10Blocks) {
        return otherLivingPlayersWithin10Blocks > MAX_OTHER_PLAYERS_WITHIN_RADIUS;
    }

    public static ClaimState evaluateClaim(boolean claimantOnPoint, boolean claimantAlive,
                                           int otherLivingWithin10Blocks,
                                           long elapsedMs) {
        if (!claimantOnPoint || !claimantAlive) {
            return ClaimState.NOT_CLAIMING;
        }
        if (isTooCrowded(otherLivingWithin10Blocks)) {
            return ClaimState.TOO_CROWDED;
        }
        if (elapsedMs >= CLAIM_DURATION_MS) {
            return ClaimState.CLAIMED;
        }
        return ClaimState.PROGRESSING;
    }
}
