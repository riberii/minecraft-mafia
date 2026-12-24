package dev.riberii.mafia.core;

public enum GamePhase {
    IDLE,
    GRACE,
    SURVIVAL,
    DISCUSSION,
    VOTE,
    TALLY,
    FINAL_HUNT,
    FINAL_SHOWDOWN,
    ENDED;

    public boolean isActive() {
        return this != IDLE && this != ENDED;
    }

    public boolean isMeeting() {
        return this == DISCUSSION || this == VOTE || this == TALLY;
    }

    public boolean isCombatPhase() {
        return this == SURVIVAL || this == FINAL_HUNT || this == FINAL_SHOWDOWN;
    }

    public boolean isEndgame() {
        return this == FINAL_HUNT || this == FINAL_SHOWDOWN;
    }

    public boolean isPlatformConfined() {
        return isMeeting() || this == FINAL_SHOWDOWN;
    }
}
