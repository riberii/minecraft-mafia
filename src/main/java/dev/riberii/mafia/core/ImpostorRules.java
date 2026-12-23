package dev.riberii.mafia.core;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Pure game rules for Mafia Boss compass, Lights Out single-use team ability,
 * and impostor damage multiplier. No Bukkit imports.
 */
public final class ImpostorRules {

    public record TargetCandidate(UUID uuid, String worldName, double x, double y, double z, boolean living, boolean online, boolean killer) {}

    private ImpostorRules() {}

    /**
     * Selects the nearest OTHER living, online impostor in the same world as the boss.
     * Returns empty when no valid target exists (compass should look broken).
     */
    public static Optional<TargetCandidate> selectNearestImpostor(
            UUID bossUuid,
            String bossWorld,
            double bossX,
            double bossY,
            double bossZ,
            List<TargetCandidate> candidates
    ) {
        if (bossUuid == null || bossWorld == null || candidates == null) {
            return Optional.empty();
        }
        TargetCandidate best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (TargetCandidate c : candidates) {
            if (c == null || c.uuid().equals(bossUuid)) continue;
            if (!c.killer() || !c.living() || !c.online()) continue;
            if (!bossWorld.equals(c.worldName())) continue;
            double dx = c.x() - bossX;
            double dy = c.y() - bossY;
            double dz = c.z() - bossZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = c;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Multiplies raw damage dealt to a player when the attacker is an impostor.
     * Safe for multipliers <= 1.0 or non-killer attackers.
     */
    public static double applyKillerDamageMultiplier(double rawDamage, Role attackerRole, double multiplier) {
        if (rawDamage <= 0.0 || attackerRole == null || !attackerRole.isKiller()) {
            return rawDamage;
        }
        double clamped = Math.max(1.0, Math.min(2.0, multiplier));
        return rawDamage * clamped;
    }

    /**
     * Tracks the single-use Lights Out team ability per game.
     */
    public static final class LightsOutState {
        private boolean used = false;

        public void reset() {
            this.used = false;
        }

        public boolean isUsed() {
            return used;
        }

        /**
         * Attempts to consume the team's single Lights Out use.
         * Returns true only on the first valid call in a game.
         */
        public boolean tryConsume(GamePhase phase, int durationSeconds, boolean attackerIsLivingImpostor) {
            if (used || durationSeconds <= 0 || !attackerIsLivingImpostor || phase != GamePhase.SURVIVAL) {
                return false;
            }
            used = true;
            return true;
        }
    }
}
