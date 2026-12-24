package dev.riberii.mafia.core;

import java.util.Optional;
import java.util.UUID;

/**
 * Pure game rules for the Tracker role (no Bukkit imports).
 */
public final class TrackerRules {

    public enum StartResult {
        STARTED,
        BLOCKED_PHASE,
        ON_COOLDOWN,
        SIGNAL_LOST,
        INVALID_TARGET
    }

    public enum TickResult {
        INACTIVE,
        ACTIVE,
        EXPIRED_WITH_LAST_POS,
        TARGET_VANISHED,
        TARGET_LOST
    }

    public record PositionSnapshot(String worldLabel, int x, int y, int z, long timestampMs) {}

    private UUID activeTargetUuid;
    private long activeEndMs = 0L;
    private long cooldownEndMs = 0L;
    private PositionSnapshot lastPosition;

    public void reset() {
        activeTargetUuid = null;
        activeEndMs = 0L;
        cooldownEndMs = 0L;
        lastPosition = null;
    }

    public static boolean isPhaseAllowed(GamePhase phase) {
        // Blocked during grace, meetings, and inactive states; allowed in SURVIVAL, FINAL_HUNT, FINAL_SHOWDOWN
        return phase != null && phase.isCombatPhase();
    }

    public boolean isOnCooldown(long nowMs) {
        return nowMs < cooldownEndMs;
    }

    public long getRemainingCooldownMs(long nowMs) {
        return Math.max(0L, cooldownEndMs - nowMs);
    }

    public boolean isTrackingActive() {
        return activeTargetUuid != null;
    }

    public UUID getActiveTargetUuid() {
        return activeTargetUuid;
    }

    public long getRemainingTrackingMs(long nowMs) {
        return activeTargetUuid != null ? Math.max(0L, activeEndMs - nowMs) : 0L;
    }

    public Optional<PositionSnapshot> getLastPosition() {
        return Optional.ofNullable(lastPosition);
    }

    public void updateLastPosition(PositionSnapshot snapshot) {
        if (activeTargetUuid != null && snapshot != null) {
            this.lastPosition = snapshot;
        }
    }

    public StartResult tryStart(GamePhase phase, UUID targetUuid, boolean targetAlive,
                                boolean targetOnline, boolean targetInvisibleSneaky,
                                long nowMs, long durationMs, long cooldownMs) {
        if (!isPhaseAllowed(phase)) {
            return StartResult.BLOCKED_PHASE;
        }
        if (isOnCooldown(nowMs)) {
            return StartResult.ON_COOLDOWN;
        }
        if (targetUuid == null || !targetAlive || !targetOnline) {
            return StartResult.INVALID_TARGET;
        }
        if (targetInvisibleSneaky) {
            // Do NOT start cooldown when target is invisible
            return StartResult.SIGNAL_LOST;
        }
        this.activeTargetUuid = targetUuid;
        this.activeEndMs = nowMs + Math.max(1000L, durationMs);
        this.cooldownEndMs = nowMs + Math.max(0L, cooldownMs);
        this.lastPosition = null;
        return StartResult.STARTED;
    }

    public TickResult evaluateTick(boolean targetAlive, boolean targetOnline, boolean targetInvisibleSneaky, long nowMs) {
        if (activeTargetUuid == null) {
            return TickResult.INACTIVE;
        }
        if (!targetAlive || !targetOnline) {
            stop();
            return TickResult.TARGET_LOST;
        }
        if (targetInvisibleSneaky) {
            // Stop updating and give NO last position from after he vanished
            stop();
            return TickResult.TARGET_VANISHED;
        }
        if (nowMs >= activeEndMs) {
            // Caller reads lastPosition before calling stop()
            return TickResult.EXPIRED_WITH_LAST_POS;
        }
        return TickResult.ACTIVE;
    }

    public void stop() {
        this.activeTargetUuid = null;
        this.activeEndMs = 0L;
        this.lastPosition = null;
    }
}
