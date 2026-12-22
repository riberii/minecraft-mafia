package dev.riberii.mafia.core;

public final class CombatRules {

    public enum PenaltyAction {
        NONE,
        START_KILLER_COOLDOWN,
        REMIND_AND_START_KILLER_COOLDOWN,
        START_INNOCENT_COUNTDOWN
    }

    private CombatRules() {}

    /**
     * Checks whether an attacker is blocked from delivering a finishing blow right now.
     */
    public static boolean isFinishingBlowBlocked(PlayerRecord attacker, long nowMs) {
        return attacker != null && attacker.isAlive() && attacker.isOnKillerCooldown(nowMs);
    }

    /**
     * Determines what penalty/notification applies to the attacker when they either kill
     * the victim or pop the victim's doctor shield with a lethal blow.
     *
     * Rules:
     * - Killer hitting anyone: cooldown starts (no penalty). If victim is innocent, private reminder.
     * - Killer hitting killer: only victim dies; cooldown starts.
     * - Innocent hitting innocent: warning + countdown starts (both on kill and on shield pop per host setting).
     * - Innocent hitting killer: nothing happens.
     */
    public static PenaltyAction evaluateAttackerPenalty(Role attackerRole, Role victimRole) {
        if (attackerRole == null || victimRole == null) {
            return PenaltyAction.NONE;
        }
        if (attackerRole.isKiller()) {
            return victimRole.isInnocentTeam()
                    ? PenaltyAction.REMIND_AND_START_KILLER_COOLDOWN
                    : PenaltyAction.START_KILLER_COOLDOWN;
        }
        return victimRole.isInnocentTeam()
                ? PenaltyAction.START_INNOCENT_COUNTDOWN
                : PenaltyAction.NONE;
    }
}
