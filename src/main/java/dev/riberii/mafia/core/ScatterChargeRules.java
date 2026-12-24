package dev.riberii.mafia.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pure game rules for the impostor Scatter Charge ability (no Bukkit imports).
 * - Every impostor type has a Scatter Charge in hotbar slot index 5.
 * - Personal cooldown: default 300s (configurable via /mafia scatter <seconds>).
 * - Shared team cooldown: 30s (cannot use two within 30s of each other).
 * - Disabled during grace and meetings; works in SURVIVAL, FINAL_HUNT, and FINAL_SHOWDOWN.
 * - Affects ONLY living non-impostors within 8 blocks (no damage, no combat tag, Slowness 4s).
 */
public final class ScatterChargeRules {

    public static final int DEFAULT_PERSONAL_COOLDOWN_SECONDS = 300;
    public static final long TEAM_COOLDOWN_MS = 30L * 1000L;
    public static final double EFFECT_RADIUS_BLOCKS = 8.0;
    public static final int SLOWNESS_DURATION_TICKS = 4 * 20; // 4 seconds
    public static final int SLOWNESS_AMPLIFIER = 1;

    public enum UseResult {
        ALLOWED,
        FEATURE_DISABLED,
        BLOCKED_GRACE,
        BLOCKED_MEETING,
        BLOCKED_INACTIVE,
        PERSONAL_COOLDOWN,
        TEAM_COOLDOWN
    }

    private final Map<UUID, Long> personalCooldownEndMs = new HashMap<>();
    private long teamCooldownEndMs = 0L;

    public void reset() {
        personalCooldownEndMs.clear();
        teamCooldownEndMs = 0L;
    }

    public long getRemainingPersonalCooldownMs(UUID uuid, long nowMs) {
        return Math.max(0L, personalCooldownEndMs.getOrDefault(uuid, 0L) - nowMs);
    }

    public long getRemainingTeamCooldownMs(long nowMs) {
        return Math.max(0L, teamCooldownEndMs - nowMs);
    }

    public UseResult checkCanUse(boolean featureEnabled, GamePhase phase, UUID impostorUuid, long nowMs) {
        if (!featureEnabled) return UseResult.FEATURE_DISABLED;
        if (phase == null || !phase.isActive()) return UseResult.BLOCKED_INACTIVE;
        if (phase == GamePhase.GRACE) return UseResult.BLOCKED_GRACE;
        if (phase.isMeeting()) return UseResult.BLOCKED_MEETING;
        if (!phase.isCombatPhase()) return UseResult.BLOCKED_INACTIVE;
        if (getRemainingPersonalCooldownMs(impostorUuid, nowMs) > 0L) return UseResult.PERSONAL_COOLDOWN;
        if (getRemainingTeamCooldownMs(nowMs) > 0L) return UseResult.TEAM_COOLDOWN;
        return UseResult.ALLOWED;
    }

    public UseResult tryConsume(boolean featureEnabled, GamePhase phase, UUID impostorUuid,
                                long nowMs, long personalCooldownSeconds) {
        UseResult check = checkCanUse(featureEnabled, phase, impostorUuid, nowMs);
        if (check != UseResult.ALLOWED) {
            return check;
        }
        long personalMs = Math.max(0L, personalCooldownSeconds) * 1000L;
        personalCooldownEndMs.put(impostorUuid, nowMs + personalMs);
        teamCooldownEndMs = nowMs + TEAM_COOLDOWN_MS;
        return UseResult.ALLOWED;
    }

    public static boolean shouldAffectTarget(Role targetRole, boolean targetAlive, double distanceBlocks) {
        return targetAlive
                && targetRole != null
                && !targetRole.isKiller()
                && distanceBlocks <= EFFECT_RADIUS_BLOCKS;
    }

    /**
     * Computes a safe horizontal launch vector away from impact, clamped so a target will not
     * overshoot a given remaining distance to a boundary (border or Final Showdown platform).
     */
    public static double[] computeHorizontalVelocity(double dx, double dz, double strength, double maxDistanceAllowed) {
        double len = Math.sqrt(dx * dx + dz * dz);
        double nx = len < 0.001 ? 1.0 : dx / len;
        double nz = len < 0.001 ? 0.0 : dz / len;
        double clamped = Math.max(0.0, Math.min(strength, maxDistanceAllowed * 0.35));
        return new double[]{nx * clamped, nz * clamped};
    }
}
