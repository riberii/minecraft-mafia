package dev.riberii.mafia.core;

import java.util.Collection;
import java.util.Optional;

public final class WinChecker {

    private WinChecker() {}

    public static Optional<WinResult> check(Collection<PlayerRecord> players) {
        int aliveKillers = 0;
        int aliveInnocents = 0;

        for (PlayerRecord record : players) {
            if (!record.isAlive()) continue;
            if (record.getRole().isKiller()) {
                aliveKillers++;
            } else {
                aliveInnocents++;
            }
        }

        if (aliveKillers == 0 && aliveInnocents == 0) {
            return Optional.of(WinResult.DRAW);
        }
        if (aliveKillers == 0) {
            return Optional.of(WinResult.TOWN_WIN);
        }
        if (aliveKillers >= aliveInnocents) {
            return Optional.of(WinResult.KILLERS_WIN);
        }
        return Optional.empty();
    }
}
