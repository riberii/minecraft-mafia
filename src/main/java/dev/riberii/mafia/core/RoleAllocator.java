package dev.riberii.mafia.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public final class RoleAllocator {

    public record ValidationResult(boolean valid, String errorMessage) {
        public static ValidationResult ok() {
            return new ValidationResult(true, null);
        }

        public static ValidationResult error(String message) {
            return new ValidationResult(false, message);
        }
    }

    private RoleAllocator() {}

    public static ValidationResult validate(int playerCount, int killers, int detectives, int doctors,
                                            int minPlayers, int maxPlayers) {
        return validate(playerCount, killers, Math.min(1, killers), 0, 0, detectives, doctors, 0, 0, 0, minPlayers, maxPlayers);
    }

    public static ValidationResult validate(int playerCount, int killers, int detectives, int doctors,
                                            int scientists, int vigilantes,
                                            int minPlayers, int maxPlayers) {
        return validate(playerCount, killers, Math.min(1, killers), 0, 0, detectives, doctors, scientists, 0, vigilantes, minPlayers, maxPlayers);
    }

    public static ValidationResult validate(int playerCount, int killers, int boss, int sneaky,
                                            int detectives, int doctors, int scientists, int vigilantes,
                                            int minPlayers, int maxPlayers) {
        return validate(playerCount, killers, boss, 0, sneaky, detectives, doctors, scientists, 0, vigilantes, minPlayers, maxPlayers);
    }

    public static ValidationResult validate(int playerCount, int killers, int boss, int sneaky,
                                            int detectives, int doctors, int scientists, int trackers, int vigilantes,
                                            int minPlayers, int maxPlayers) {
        return validate(playerCount, killers, boss, 0, sneaky, detectives, doctors, scientists, trackers, vigilantes, minPlayers, maxPlayers);
    }

    /**
     * Validates role counts including impostor subtypes (boss, saboteur, and sneaky are slots inside {@code killers})
     * and all town roles (detective, doctor, scientist, tracker, vigilante).
     */
    public static ValidationResult validate(int playerCount, int killers, int boss, int saboteur, int sneaky,
                                            int detectives, int doctors, int scientists, int trackers, int vigilantes,
                                            int minPlayers, int maxPlayers) {
        if (playerCount < minPlayers) {
            return ValidationResult.error("Need at least " + minPlayers + " players to start (currently " + playerCount + ").");
        }
        if (playerCount > maxPlayers) {
            return ValidationResult.error("Too many players to start (max " + maxPlayers + ", currently " + playerCount + ").");
        }
        if (killers < 0 || boss < 0 || saboteur < 0 || sneaky < 0 || detectives < 0 || doctors < 0
                || scientists < 0 || trackers < 0 || vigilantes < 0) {
            return ValidationResult.error("Role counts cannot be negative.");
        }
        if (boss > 1) {
            return ValidationResult.error("Mafia Boss count must be 0 or 1 (currently " + boss + ").");
        }
        if (saboteur > 1) {
            return ValidationResult.error("Saboteur count must be 0 or 1 (currently " + saboteur + ").");
        }
        if (boss + saboteur + sneaky > killers) {
            return ValidationResult.error("Mafia Boss (" + boss + ") + Saboteur (" + saboteur + ") + Sneaky Murderer (" + sneaky
                    + ") cannot exceed total impostors (" + killers + "). Adjust /mafia role killer|boss|saboteur|sneaky.");
        }
        int specialTotal = killers + detectives + doctors + scientists + trackers + vigilantes;
        if (specialTotal > playerCount) {
            return ValidationResult.error("Special roles (" + specialTotal + ") exceed player count (" + playerCount + ").");
        }
        if (killers * 2 >= playerCount) {
            return ValidationResult.error("Killers (" + killers + ") must be strictly less than half the players (" + playerCount + ").");
        }
        return ValidationResult.ok();
    }

    public static Map<UUID, Role> assign(List<UUID> players, int killers, int detectives, int doctors, Random random) {
        return assign(players, killers, Math.min(1, killers), 0, 0, detectives, doctors, 0, 0, 0, random);
    }

    public static Map<UUID, Role> assign(List<UUID> players, int killers, int boss, int sneaky,
                                         int detectives, int doctors, int scientists, int vigilantes, Random random) {
        return assign(players, killers, boss, 0, sneaky, detectives, doctors, scientists, 0, vigilantes, random);
    }

    public static Map<UUID, Role> assign(List<UUID> players, int killers, int boss, int sneaky,
                                         int detectives, int doctors, int scientists, int trackers, int vigilantes, Random random) {
        return assign(players, killers, boss, 0, sneaky, detectives, doctors, scientists, trackers, vigilantes, random);
    }

    /**
     * Assigns roles in order: Mafia Boss, then Saboteur, then Sneaky Murderer, then remaining normal Killers
     * inside the {@code killers} total.
     */
    public static Map<UUID, Role> assign(List<UUID> players, int killers, int boss, int saboteur, int sneaky,
                                         int detectives, int doctors, int scientists, int trackers, int vigilantes, Random random) {
        ValidationResult check = validate(players.size(), killers, boss, saboteur, sneaky,
                detectives, doctors, scientists, trackers, vigilantes, 0, Integer.MAX_VALUE);
        if (!check.valid()) {
            throw new IllegalArgumentException(check.errorMessage());
        }
        List<Role> pool = new ArrayList<>(players.size());
        int remainingKillers = killers;
        for (int i = 0; i < boss && remainingKillers > 0; i++) {
            pool.add(Role.MAFIA_BOSS);
            remainingKillers--;
        }
        for (int i = 0; i < saboteur && remainingKillers > 0; i++) {
            pool.add(Role.SABOTEUR);
            remainingKillers--;
        }
        for (int i = 0; i < sneaky && remainingKillers > 0; i++) {
            pool.add(Role.SNEAKY_MURDERER);
            remainingKillers--;
        }
        for (int i = 0; i < remainingKillers; i++) {
            pool.add(Role.KILLER);
        }
        for (int i = 0; i < detectives; i++) pool.add(Role.DETECTIVE);
        for (int i = 0; i < doctors; i++) pool.add(Role.DOCTOR);
        for (int i = 0; i < scientists; i++) pool.add(Role.SCIENTIST);
        for (int i = 0; i < trackers; i++) pool.add(Role.TRACKER);
        for (int i = 0; i < vigilantes; i++) pool.add(Role.VIGILANTE);
        while (pool.size() < players.size()) pool.add(Role.INNOCENT);

        Collections.shuffle(pool, random);

        Map<UUID, Role> assigned = new LinkedHashMap<>();
        for (int i = 0; i < players.size(); i++) {
            assigned.put(players.get(i), pool.get(i));
        }
        return assigned;
    }
}
