package dev.riberii.mafia.core;

import java.util.Optional;

/**
 * Pure state helper for the post-border endgame sequence:
 * - When the border finishes shrinking:
 *   - If in a meeting, mark {@code pendingFinalHuntAfterMeeting = true}.
 *   - Otherwise, transition straight into {@code FINAL_HUNT}.
 * - When {@code FINAL_HUNT} ends, enter {@code FINAL_SHOWDOWN} with a 3-second damage grace window,
 *   then count down the showdown timer.
 * - If {@code FINAL_SHOWDOWN} timer reaches zero with no prior win, INNOCENTS WIN ({@code TOWN_WIN}).
 */
public final class EndgameRules {

    public static final long SHOWDOWN_GRACE_SECONDS = 3L;

    public enum EndgameAction {
        NONE,
        START_FINAL_HUNT,
        START_FINAL_SHOWDOWN,
        SHOWDOWN_GRACE_ENDED,
        INNOCENTS_WIN_TIMEOUT
    }

    private boolean borderFinished = false;
    private boolean pendingFinalHuntAfterMeeting = false;
    private boolean showdownGraceActive = false;
    private long showdownGraceEndMs = 0L;

    public void reset() {
        borderFinished = false;
        pendingFinalHuntAfterMeeting = false;
        showdownGraceActive = false;
        showdownGraceEndMs = 0L;
    }

    public boolean isBorderFinished() {
        return borderFinished;
    }

    public boolean isPendingFinalHuntAfterMeeting() {
        return pendingFinalHuntAfterMeeting;
    }

    public boolean isShowdownGraceActive(long nowMs) {
        return showdownGraceActive && nowMs < showdownGraceEndMs;
    }

    public long getShowdownGraceRemainingMs(long nowMs) {
        return showdownGraceActive ? Math.max(0L, showdownGraceEndMs - nowMs) : 0L;
    }

    public boolean areMeetingsDisabled() {
        return borderFinished;
    }

    /**
     * Call whenever the border is observed at or below its final size.
     */
    public EndgameAction onBorderFinished(GamePhase currentPhase) {
        if (borderFinished || currentPhase == null || !currentPhase.isActive()) {
            return EndgameAction.NONE;
        }
        borderFinished = true;
        if (currentPhase.isEndgame()) {
            return EndgameAction.NONE;
        }
        if (currentPhase.isMeeting()) {
            pendingFinalHuntAfterMeeting = true;
            return EndgameAction.NONE;
        }
        return EndgameAction.START_FINAL_HUNT;
    }

    /**
     * Call when a meeting finishes to launch a deferred Final Hunt immediately.
     */
    public EndgameAction onMeetingEnded() {
        if (pendingFinalHuntAfterMeeting) {
            pendingFinalHuntAfterMeeting = false;
            return EndgameAction.START_FINAL_HUNT;
        }
        return EndgameAction.NONE;
    }

    public void beginShowdownGrace(long nowMs) {
        this.showdownGraceActive = true;
        this.showdownGraceEndMs = nowMs + SHOWDOWN_GRACE_SECONDS * 1000L;
    }

    /**
     * Evaluates endgame timers on each tick.
     */
    public EndgameAction evaluateTick(GamePhase phase, long phaseEndMs, long nowMs) {
        if (phase == GamePhase.FINAL_HUNT && nowMs >= phaseEndMs) {
            return EndgameAction.START_FINAL_SHOWDOWN;
        }
        if (phase == GamePhase.FINAL_SHOWDOWN) {
            if (showdownGraceActive && nowMs >= showdownGraceEndMs) {
                showdownGraceActive = false;
                return EndgameAction.SHOWDOWN_GRACE_ENDED;
            }
            if (!showdownGraceActive && nowMs >= phaseEndMs) {
                return EndgameAction.INNOCENTS_WIN_TIMEOUT;
            }
        }
        return EndgameAction.NONE;
    }

    public static Optional<WinResult> timeoutResult() {
        return Optional.of(WinResult.TOWN_WIN);
    }

    /**
     * Checks whether a special role item or role menu may be used in the given phase.
     * Role items are always blocked during meetings (DISCUSSION, VOTE, TALLY).
     */
    public static boolean isRoleItemBlocked(GamePhase phase) {
        return phase != null && phase.isMeeting();
    }
}
