package dev.riberii.mafia.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Tracks shields per doctor. Each doctor starts with {@code maxShields} permanent charges.
 * - Moving an active shield from one player to another preserves remaining charges.
 * - Popping a shield removes it and permanently decrements the owning doctor's remaining charges.
 * - A doctor cannot shield themselves.
 * - Only one shield per player (across all doctors).
 * - Dead players can be targeted so nothing reveals who is dead: placing a shield on a dead player
 *   returns PLACED and occupies a decoy visual slot for the doctor, but never protects anyone
 *   (isShielded(dead) is always false) and never pops.
 * - If a doctor dies, all of their active shields disappear.
 */
public final class ShieldRules {

    public enum PlaceResult {
        PLACED,
        NEED_MOVE_CHOICE,
        SELF_NOT_ALLOWED,
        ALREADY_SHIELDED,
        NO_SHIELDS_LEFT,
        TARGET_NOT_ALIVE,
        DOCTOR_NOT_ALIVE
    }

    private final Map<UUID, Integer> remainingByDoctor = new HashMap<>();
    private final Map<UUID, LinkedHashSet<UUID>> activeTargetsByDoctor = new HashMap<>();
    private final Map<UUID, UUID> doctorByRealTarget = new HashMap<>();
    private final Map<UUID, UUID> doctorByDecoyTarget = new HashMap<>();

    public void registerDoctor(UUID doctorUuid, int maxShields) {
        remainingByDoctor.put(doctorUuid, Math.max(0, maxShields));
        activeTargetsByDoctor.put(doctorUuid, new LinkedHashSet<>());
    }

    public void clear() {
        remainingByDoctor.clear();
        activeTargetsByDoctor.clear();
        doctorByRealTarget.clear();
        doctorByDecoyTarget.clear();
    }

    public int getRemainingCharges(UUID doctorUuid) {
        return remainingByDoctor.getOrDefault(doctorUuid, 0);
    }

    /** Returns all shield targets shown in this doctor's menu (real and decoy alike). */
    public Set<UUID> getActiveTargets(UUID doctorUuid) {
        Set<UUID> targets = activeTargetsByDoctor.get(doctorUuid);
        return targets == null ? Set.of() : Collections.unmodifiableSet(targets);
    }

    /** True only when the target has a REAL active shield (dead/decoy targets are always false). */
    public boolean isShielded(UUID targetUuid) {
        return doctorByRealTarget.containsKey(targetUuid);
    }

    public UUID getDoctorForTarget(UUID targetUuid) {
        return doctorByRealTarget.get(targetUuid);
    }

    private boolean isAnyShieldPresent(UUID targetUuid) {
        return doctorByRealTarget.containsKey(targetUuid) || doctorByDecoyTarget.containsKey(targetUuid);
    }

    public boolean needsMoveSelection(UUID doctorUuid) {
        int remaining = getRemainingCharges(doctorUuid);
        int active = getActiveTargets(doctorUuid).size();
        return remaining > 0 && active >= remaining;
    }

    public PlaceResult placeShield(UUID doctorUuid, UUID targetUuid, boolean doctorAlive, boolean targetAlive) {
        if (!doctorAlive) return PlaceResult.DOCTOR_NOT_ALIVE;
        if (doctorUuid.equals(targetUuid)) return PlaceResult.SELF_NOT_ALLOWED;
        int remaining = getRemainingCharges(doctorUuid);
        if (remaining <= 0) return PlaceResult.NO_SHIELDS_LEFT;
        if (isAnyShieldPresent(targetUuid)) return PlaceResult.ALREADY_SHIELDED;

        LinkedHashSet<UUID> targets = activeTargetsByDoctor.computeIfAbsent(doctorUuid, k -> new LinkedHashSet<>());
        if (targets.size() >= remaining) {
            return PlaceResult.NEED_MOVE_CHOICE;
        }
        targets.add(targetUuid);
        if (targetAlive) {
            doctorByRealTarget.put(targetUuid, doctorUuid);
        } else {
            // Decoy entry so doctor cannot tell the target is dead; does nothing functionally
            doctorByDecoyTarget.put(targetUuid, doctorUuid);
        }
        return PlaceResult.PLACED;
    }

    public PlaceResult moveShield(UUID doctorUuid, UUID fromTargetUuid, UUID toTargetUuid,
                                  boolean doctorAlive, boolean toTargetAlive) {
        if (!doctorAlive) return PlaceResult.DOCTOR_NOT_ALIVE;
        if (doctorUuid.equals(toTargetUuid)) return PlaceResult.SELF_NOT_ALLOWED;
        int remaining = getRemainingCharges(doctorUuid);
        if (remaining <= 0) return PlaceResult.NO_SHIELDS_LEFT;
        if (isAnyShieldPresent(toTargetUuid)) return PlaceResult.ALREADY_SHIELDED;

        LinkedHashSet<UUID> targets = activeTargetsByDoctor.get(doctorUuid);
        if (targets == null || !targets.remove(fromTargetUuid)) {
            return PlaceResult.TARGET_NOT_ALIVE;
        }
        doctorByRealTarget.remove(fromTargetUuid);
        doctorByDecoyTarget.remove(fromTargetUuid);
        targets.add(toTargetUuid);
        if (toTargetAlive) {
            doctorByRealTarget.put(toTargetUuid, doctorUuid);
        } else {
            doctorByDecoyTarget.put(toTargetUuid, doctorUuid);
        }
        return PlaceResult.PLACED;
    }

    /**
     * Converts a real shield on a player who just died into a silent decoy slot so the
     * owning doctor cannot deduce the player died from their menu or shield count.
     */
    public void onProtectedPlayerDied(UUID targetUuid) {
        UUID doctorUuid = doctorByRealTarget.remove(targetUuid);
        if (doctorUuid != null) {
            doctorByDecoyTarget.put(targetUuid, doctorUuid);
        }
    }

    /**
     * Pops a REAL shield on {@code targetUuid}, permanently consuming one charge from its doctor.
     * Returns true if a real shield was present and popped.
     */
    public boolean popShield(UUID targetUuid) {
        UUID doctorUuid = doctorByRealTarget.remove(targetUuid);
        if (doctorUuid == null) return false;
        LinkedHashSet<UUID> targets = activeTargetsByDoctor.get(doctorUuid);
        if (targets != null) {
            targets.remove(targetUuid);
        }
        int remaining = remainingByDoctor.getOrDefault(doctorUuid, 0);
        remainingByDoctor.put(doctorUuid, Math.max(0, remaining - 1));
        return true;
    }

    /**
     * Removes all active shields (real and decoy) belonging to a dead doctor.
     * Returns the UUIDs of players who had a real shield.
     */
    public Set<UUID> onDoctorDied(UUID doctorUuid) {
        LinkedHashSet<UUID> targets = activeTargetsByDoctor.remove(doctorUuid);
        remainingByDoctor.put(doctorUuid, 0);
        if (targets == null || targets.isEmpty()) {
            return Set.of();
        }
        Set<UUID> realLost = new LinkedHashSet<>();
        for (UUID target : targets) {
            if (doctorByRealTarget.remove(target) != null) {
                realLost.add(target);
            }
            doctorByDecoyTarget.remove(target);
        }
        return Collections.unmodifiableSet(realLost);
    }
}
