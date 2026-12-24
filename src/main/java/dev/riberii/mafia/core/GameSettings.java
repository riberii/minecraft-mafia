package dev.riberii.mafia.core;

public record GameSettings(
        boolean testMode,
        boolean autoMode,
        long graceSeconds,
        long killerCooldownSeconds,
        long innocentCountdownSeconds,
        long combatTagSeconds,
        long meetingIntervalSeconds,
        long discussionSeconds,
        long voteSeconds,
        long finalHuntSeconds,
        long showdownSeconds,
        double borderStart,
        double borderEnd,
        long borderShrinkSeconds,
        double meetingCircleRadius,
        int killerCount,
        int bossCount,
        int saboteurCount,
        int sneakyCount,
        int detectiveCount,
        int doctorCount,
        int scientistCount,
        int trackerCount,
        int vigilanteCount,
        int detectiveReveals,
        int doctorShields,
        int vigilanteFreeKills,
        long sneakyDurationSeconds,
        long sneakyCooldownSeconds,
        long trackerDurationSeconds,
        long trackerCooldownSeconds,
        long scatterCooldownSeconds,
        long lightsOutSeconds,
        double killerDamageMultiplier,
        boolean graceBlockAllDamage,
        boolean meetingShieldPopTeleport,
        boolean announceDeaths,
        boolean discussionChat,
        boolean voteVoice,
        boolean publicVoteMode,
        boolean meetingDisconnectKills,
        boolean combatLogKills,
        boolean meetingFreezeEnabled,
        boolean netherEnabled,
        boolean endEnabled,
        boolean supplyDropsEnabled,
        boolean investigationEnabled,
        boolean scatterChargeEnabled
) {
    public int minPlayers() {
        return autoMode ? AutoConfigTable.MIN_AUTO_PLAYERS : 1;
    }

    public int maxPlayers() {
        return autoMode ? AutoConfigTable.MAX_AUTO_PLAYERS : Integer.MAX_VALUE;
    }
}
