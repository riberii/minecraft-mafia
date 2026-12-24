package dev.riberii.mafia.core;

import java.util.UUID;

/**
 * Pure rules for Detective Investigation (no Bukkit imports).
 * - Starts with 1 reveal when enabled, earns +1 every 6 minutes up to max configured reveals.
 * - Requires staying within 10 blocks with line of sight for 10 seconds to complete a reveal.
 * - If range, line of sight, phase, or target breaks, cancels without consuming a reveal.
 */
public final class InvestigationRules {

    public static final long EARN_INTERVAL_MS = 6L * 60L * 1000L; // 6 minutes
    public static final long REQUIRED_DURATION_MS = 10L * 1000L;  // 10 seconds
    public static final double MAX_DISTANCE_BLOCKS = 10.0;

    public enum TickStatus {
        NONE,
        IN_PROGRESS,
        COMPLETE,
        CANCELLED_RANGE,
        CANCELLED_LOS,
        CANCELLED_TARGET_INVALID,
        CANCELLED_MEETING
    }

    private UUID targetUuid;
    private long startedAtMs = 0L;

    public void reset() {
        targetUuid = null;
        startedAtMs = 0L;
    }

    public boolean isInvestigating() {
        return targetUuid != null;
    }

    public UUID getTargetUuid() {
        return targetUuid;
    }

    public long getElapsedMs(long nowMs) {
        return targetUuid != null ? Math.max(0L, nowMs - startedAtMs) : 0L;
    }

    public long getRemainingMs(long nowMs) {
        return targetUuid != null ? Math.max(0L, REQUIRED_DURATION_MS - getElapsedMs(nowMs)) : 0L;
    }

    public boolean start(UUID targetUuid, long nowMs) {
        if (targetUuid == null) return false;
        this.targetUuid = targetUuid;
        this.startedAtMs = nowMs;
        return true;
    }

    public TickStatus evaluate(GamePhase phase, boolean targetValid, double distanceBlocks,
                               boolean hasLineOfSight, long nowMs) {
        if (targetUuid == null) return TickStatus.NONE;
        if (phase != null && phase.isMeeting()) {
            reset();
            return TickStatus.CANCELLED_MEETING;
        }
        if (!targetValid) {
            reset();
            return TickStatus.CANCELLED_TARGET_INVALID;
        }
        if (distanceBlocks > MAX_DISTANCE_BLOCKS) {
            reset();
            return TickStatus.CANCELLED_RANGE;
        }
        if (!hasLineOfSight) {
            reset();
            return TickStatus.CANCELLED_LOS;
        }
        if (nowMs - startedAtMs >= REQUIRED_DURATION_MS) {
            reset();
            return TickStatus.COMPLETE;
        }
        return TickStatus.IN_PROGRESS;
    }

    public static int initialReveals(boolean investigationEnabled, int maxConfigured) {
        if (maxConfigured <= 0) return 0;
        return investigationEnabled ? 1 : maxConfigured;
    }
}
