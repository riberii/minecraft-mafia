package dev.riberii.mafia.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Pure game rules for Mafia Boss compass (nearest + target cycling),
 * Lights Out single-use team ability, and impostor damage multiplier. No Bukkit imports.
 */
public final class ImpostorRules {

    public record TargetCandidate(UUID uuid, String worldName, double x, double y, double z, boolean living, boolean online, boolean killer) {}

    public record RankedTarget(TargetCandidate candidate, double distance) {}

    public enum CycleStatus {
        NO_TARGETS,
        SINGLE_TARGET,
        LOCKED_TARGET,
        NEAREST_MODE
    }

    public record CycleResult(CycleStatus status, TargetCandidate target, int indexOneBased, int totalTargets) {}

    private ImpostorRules() {}

    /**
     * Returns all valid OTHER living, online impostors in the same world ordered by distance ascending.
     */
    public static List<RankedTarget> rankTargets(
            UUID bossUuid,
            String bossWorld,
            double bossX,
            double bossY,
            double bossZ,
            List<TargetCandidate> candidates
    ) {
        if (bossUuid == null || bossWorld == null || candidates == null) {
            return List.of();
        }
        List<RankedTarget> list = new ArrayList<>();
        for (TargetCandidate c : candidates) {
            if (c == null || c.uuid().equals(bossUuid)) continue;
            if (!c.killer() || !c.living() || !c.online()) continue;
            if (!bossWorld.equals(c.worldName())) continue;
            double dx = c.x() - bossX;
            double dy = c.y() - bossY;
            double dz = c.z() - bossZ;
            list.add(new RankedTarget(c, Math.sqrt(dx * dx + dy * dy + dz * dz)));
        }
        list.sort(Comparator.comparingDouble(RankedTarget::distance)
                .thenComparing(rt -> rt.candidate().uuid().toString()));
        return list;
    }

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
        List<RankedTarget> ranked = rankTargets(bossUuid, bossWorld, bossX, bossY, bossZ, candidates);
        return ranked.isEmpty() ? Optional.empty() : Optional.of(ranked.getFirst().candidate());
    }

    /**
     * Tracks per-boss target selection:
     * - Default (lockedTargetUuid == null): follows whoever is nearest.
     * - Right-click cycles: nearest -> 2nd nearest -> 3rd nearest -> ... -> back to nearest.
     * - Locked target stays locked on that player until next click, or until they die/leave/change world.
     */
    public static final class BossCompassState {
        private UUID lockedTargetUuid;
        // Snapshot order from the click sequence so repeated clicks cycle deterministically
        private List<UUID> cycleOrder = List.of();
        private int cycleIndex = 0; // 0 = nearest mode

        public void reset() {
            lockedTargetUuid = null;
            cycleOrder = List.of();
            cycleIndex = 0;
        }

        public boolean isLocked() {
            return lockedTargetUuid != null;
        }

        public UUID getLockedTargetUuid() {
            return lockedTargetUuid;
        }

        public Optional<RankedTarget> resolveCurrent(
                UUID bossUuid,
                String bossWorld,
                double bossX,
                double bossY,
                double bossZ,
                List<TargetCandidate> candidates
        ) {
            List<RankedTarget> ranked = rankTargets(bossUuid, bossWorld, bossX, bossY, bossZ, candidates);
            if (ranked.isEmpty()) {
                reset();
                return Optional.empty();
            }
            if (lockedTargetUuid != null) {
                for (RankedTarget rt : ranked) {
                    if (rt.candidate().uuid().equals(lockedTargetUuid)) {
                        return Optional.of(rt);
                    }
                }
                // Locked target died, left, or changed world -> fall back to nearest
                reset();
            }
            return Optional.of(ranked.getFirst());
        }

        public CycleResult cycleNext(
                UUID bossUuid,
                String bossWorld,
                double bossX,
                double bossY,
                double bossZ,
                List<TargetCandidate> candidates
        ) {
            List<RankedTarget> ranked = rankTargets(bossUuid, bossWorld, bossX, bossY, bossZ, candidates);
            if (ranked.isEmpty()) {
                reset();
                return new CycleResult(CycleStatus.NO_TARGETS, null, 0, 0);
            }
            if (ranked.size() == 1) {
                reset();
                return new CycleResult(CycleStatus.SINGLE_TARGET, ranked.getFirst().candidate(), 1, 1);
            }

            // If we're starting a new cycle from nearest mode or the roster changed size/membership, rebuild order
            List<UUID> currentIds = ranked.stream().map(rt -> rt.candidate().uuid()).toList();
            if (cycleOrder.isEmpty() || !sameMembers(cycleOrder, currentIds) || lockedTargetUuid == null) {
                cycleOrder = currentIds;
                cycleIndex = 1; // Advance from nearest (0) to 2nd nearest (1)
                lockedTargetUuid = cycleOrder.get(cycleIndex);
                TargetCandidate target = findByUuid(ranked, lockedTargetUuid);
                return new CycleResult(CycleStatus.LOCKED_TARGET, target, cycleIndex + 1, cycleOrder.size());
            }

            int nextIdx = (cycleIndex + 1) % cycleOrder.size();
            if (nextIdx == 0) {
                // Back to nearest mode
                reset();
                return new CycleResult(CycleStatus.NEAREST_MODE, ranked.getFirst().candidate(), 1, ranked.size());
            }

            cycleIndex = nextIdx;
            lockedTargetUuid = cycleOrder.get(cycleIndex);
            TargetCandidate target = findByUuid(ranked, lockedTargetUuid);
            return new CycleResult(CycleStatus.LOCKED_TARGET, target, cycleIndex + 1, cycleOrder.size());
        }

        private static boolean sameMembers(List<UUID> a, List<UUID> b) {
            if (a.size() != b.size()) return false;
            return a.containsAll(b);
        }

        private static TargetCandidate findByUuid(List<RankedTarget> ranked, UUID uuid) {
            for (RankedTarget rt : ranked) {
                if (rt.candidate().uuid().equals(uuid)) return rt.candidate();
            }
            return ranked.getFirst().candidate();
        }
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
         * Returns true only on the first valid call in a game (during SURVIVAL/FINAL_HUNT/FINAL_SHOWDOWN, never grace or meetings).
         */
        public boolean tryConsume(GamePhase phase, int durationSeconds, boolean attackerIsLivingImpostor) {
            if (used || durationSeconds <= 0 || !attackerIsLivingImpostor || phase == null || !phase.isCombatPhase()) {
                return false;
            }
            used = true;
            return true;
        }
    }
}
