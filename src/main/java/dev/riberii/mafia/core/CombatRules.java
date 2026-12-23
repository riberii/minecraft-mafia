package dev.riberii.mafia.core;

public final class CombatRules {

    public enum PenaltyAction {
        NONE,
        START_KILLER_COOLDOWN,
        START_INNOCENT_COUNTDOWN
    }

    private CombatRules() {}

    /**
     * Checks whether an attacker is blocked from dealing any damage to players right now
     * (grace period or killer cooldown).
     */
    public static boolean isPlayerAttackBlocked(GamePhase phase, PlayerRecord attacker, long nowMs) {
        if (phase == GamePhase.GRACE) {
            return true;
        }
        return attacker != null && attacker.isAlive() && attacker.isOnKillerCooldown(nowMs);
    }

    /**
     * Determines what penalty applies to the attacker when they either kill
     * the victim or pop the victim's doctor shield with a lethal blow.
     *
     * Rules:
     * - Killer hitting anyone: cooldown starts silently (no message, no penalty).
     * - Killer hitting killer: only victim dies; cooldown starts silently.
     * - Innocent team hitting killer: nothing happens.
     * - Vigilante hitting innocent: consumes a free innocent kill if available (no countdown);
     *   once exhausted, triggers the normal innocent countdown.
     * - Other innocent hitting innocent: warning + countdown starts (both on kill and on shield pop).
     */
    public static PenaltyAction evaluateAttackerPenalty(PlayerRecord attacker, Role victimRole) {
        if (attacker == null || victimRole == null) {
            return PenaltyAction.NONE;
        }
        Role attackerRole = attacker.getRole();
        if (attackerRole.isKiller()) {
            return PenaltyAction.START_KILLER_COOLDOWN;
        }
        if (!victimRole.isInnocentTeam()) {
            return PenaltyAction.NONE;
        }
        if (attackerRole == Role.VIGILANTE && attacker.consumeVigilanteFreeKill()) {
            return PenaltyAction.NONE;
        }
        return PenaltyAction.START_INNOCENT_COUNTDOWN;
    }

    public static PenaltyAction evaluateAttackerPenalty(Role attackerRole, Role victimRole) {
        if (attackerRole == null || victimRole == null) {
            return PenaltyAction.NONE;
        }
        if (attackerRole.isKiller()) {
            return PenaltyAction.START_KILLER_COOLDOWN;
        }
        return victimRole.isInnocentTeam()
                ? PenaltyAction.START_INNOCENT_COUNTDOWN
                : PenaltyAction.NONE;
    }
}
