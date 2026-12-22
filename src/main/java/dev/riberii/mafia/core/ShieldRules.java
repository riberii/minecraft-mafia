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
    private final Map<UUID, UUID> doctorByTarget = new HashMap<>();

    public void registerDoctor(UUID doctorUuid, int maxShields) {
        remainingByDoctor.put(doctorUuid, Math.max(0, maxShields));
        activeTargetsByDoctor.put(doctorUuid, new LinkedHashSet<>());
    }

    public void clear() {
        remainingByDoctor.clear();
        activeTargetsByDoctor.clear();
        doctorByTarget.clear();
    }

    public int getRemainingCharges(UUID doctorUuid) {
        return remainingByDoctor.getOrDefault(doctorUuid, 0);
    }

    public Set<UUID> getActiveTargets(UUID doctorUuid) {
        Set<UUID> targets = activeTargetsByDoctor.get(doctorUuid);
        return targets == null ? Set.of() : Collections.unmodifiableSet(targets);
    }

    public boolean isShielded(UUID targetUuid) {
        return doctorByTarget.containsKey(targetUuid);
    }

    public UUID getDoctorForTarget(UUID targetUuid) {
        return doctorByTarget.get(targetUuid);
    }

    public boolean needsMoveSelection(UUID doctorUuid) {
        int remaining = getRemainingCharges(doctorUuid);
        int active = getActiveTargets(doctorUuid).size();
        return remaining > 0 && active >= remaining;
    }

    public PlaceResult placeShield(UUID doctorUuid, UUID targetUuid, boolean doctorAlive, boolean targetAlive) {
        if (!doctorAlive) return PlaceResult.DOCTOR_NOT_ALIVE;
        if (!targetAlive) return PlaceResult.TARGET_NOT_ALIVE;
        if (doctorUuid.equals(targetUuid)) return PlaceResult.SELF_NOT_ALLOWED;
        int remaining = getRemainingCharges(doctorUuid);
        if (remaining <= 0) return PlaceResult.NO_SHIELDS_LEFT;
        if (doctorByTarget.containsKey(targetUuid)) return PlaceResult.ALREADY_SHIELDED;

        LinkedHashSet<UUID> targets = activeTargetsByDoctor.computeIfAbsent(doctorUuid, k -> new LinkedHashSet<>());
        if (targets.size() >= remaining) {
            return PlaceResult.NEED_MOVE_CHOICE;
        }
        targets.add(targetUuid);
        doctorByTarget.put(targetUuid, doctorUuid);
        return PlaceResult.PLACED;
    }

    public PlaceResult moveShield(UUID doctorUuid, UUID fromTargetUuid, UUID toTargetUuid,
                                  boolean doctorAlive, boolean toTargetAlive) {
        if (!doctorAlive) return PlaceResult.DOCTOR_NOT_ALIVE;
        if (!toTargetAlive) return PlaceResult.TARGET_NOT_ALIVE;
        if (doctorUuid.equals(toTargetUuid)) return PlaceResult.SELF_NOT_ALLOWED;
        int remaining = getRemainingCharges(doctorUuid);
        if (remaining <= 0) return PlaceResult.NO_SHIELDS_LEFT;
        if (doctorByTarget.containsKey(toTargetUuid)) return PlaceResult.ALREADY_SHIELDED;

        LinkedHashSet<UUID> targets = activeTargetsByDoctor.get(doctorUuid);
        if (targets == null || !targets.remove(fromTargetUuid)) {
            return PlaceResult.TARGET_NOT_ALIVE;
        }
        doctorByTarget.remove(fromTargetUuid);
        targets.add(toTargetUuid);
        doctorByTarget.put(toTargetUuid, doctorUuid);
        return PlaceResult.PLACED;
    }

    /**
     * Pops the shield on {@code targetUuid}, permanently consuming one charge from its doctor.
     * Returns true if a shield was present and popped.
     */
    public boolean popShield(UUID targetUuid) {
        UUID doctorUuid = doctorByTarget.remove(targetUuid);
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
     * Removes all active shields belonging to a dead doctor.
     * Returns the UUIDs of players who lost their shield.
     */
    public Set<UUID> onDoctorDied(UUID doctorUuid) {
        LinkedHashSet<UUID> targets = activeTargetsByDoctor.remove(doctorUuid);
        remainingByDoctor.put(doctorUuid, 0);
        if (targets == null || targets.isEmpty()) {
            return Set.of();
        }
        for (UUID target : targets) {
            doctorByTarget.remove(target);
        }
        return Collections.unmodifiableSet(targets);
    }
}
