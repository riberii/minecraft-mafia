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
        return validate(playerCount, killers, detectives, doctors, 0, 0, minPlayers, maxPlayers);
    }

    public static ValidationResult validate(int playerCount, int killers, int detectives, int doctors,
                                            int scientists, int vigilantes,
                                            int minPlayers, int maxPlayers) {
        if (playerCount < minPlayers) {
            return ValidationResult.error("Need at least " + minPlayers + " players to start (currently " + playerCount + ").");
        }
        if (playerCount > maxPlayers) {
            return ValidationResult.error("Too many players to start (max " + maxPlayers + ", currently " + playerCount + ").");
        }
        if (killers < 0 || detectives < 0 || doctors < 0 || scientists < 0 || vigilantes < 0) {
            return ValidationResult.error("Role counts cannot be negative.");
        }
        int specialTotal = killers + detectives + doctors + scientists + vigilantes;
        if (specialTotal > playerCount) {
            return ValidationResult.error("Special roles (" + specialTotal + ") exceed player count (" + playerCount + ").");
        }
        if (killers * 2 >= playerCount) {
            return ValidationResult.error("Killers (" + killers + ") must be strictly less than half the players (" + playerCount + ").");
        }
        return ValidationResult.ok();
    }

    public static Map<UUID, Role> assign(List<UUID> players, int killers, int detectives, int doctors, Random random) {
        return assign(players, killers, detectives, doctors, 0, 0, random);
    }

    public static Map<UUID, Role> assign(List<UUID> players, int killers, int detectives, int doctors,
                                         int scientists, int vigilantes, Random random) {
        ValidationResult check = validate(players.size(), killers, detectives, doctors, scientists, vigilantes, 0, Integer.MAX_VALUE);
        if (!check.valid()) {
            throw new IllegalArgumentException(check.errorMessage());
        }
        List<Role> pool = new ArrayList<>(players.size());
        for (int i = 0; i < killers; i++) pool.add(Role.KILLER);
        for (int i = 0; i < detectives; i++) pool.add(Role.DETECTIVE);
        for (int i = 0; i < doctors; i++) pool.add(Role.DOCTOR);
        for (int i = 0; i < scientists; i++) pool.add(Role.SCIENTIST);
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
