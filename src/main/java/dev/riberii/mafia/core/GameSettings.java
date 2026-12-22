package dev.riberii.mafia.core;

public record GameSettings(
        boolean testMode,
        long graceSeconds,
        long killerCooldownSeconds,
        long innocentCountdownSeconds,
        long combatTagSeconds,
        long meetingIntervalSeconds,
        long discussionSeconds,
        long voteSeconds,
        double borderStart,
        double borderEnd,
        long borderShrinkSeconds,
        double meetingCircleRadius,
        int killerCount,
        int detectiveCount,
        int doctorCount,
        int detectiveReveals,
        int doctorShields,
        boolean graceBlockAllDamage,
        boolean meetingShieldPopTeleport,
        boolean announceDeaths,
        boolean discussionChat
) {
    public int minPlayers() {
        return testMode ? 3 : 25;
    }

    public int maxPlayers() {
        return testMode ? Integer.MAX_VALUE : 30;
    }
}
