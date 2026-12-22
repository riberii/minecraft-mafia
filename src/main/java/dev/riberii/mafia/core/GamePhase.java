package dev.riberii.mafia.core;

public enum GamePhase {
    IDLE,
    GRACE,
    SURVIVAL,
    DISCUSSION,
    VOTE,
    TALLY,
    ENDED;

    public boolean isActive() {
        return this != IDLE && this != ENDED;
    }

    public boolean isMeeting() {
        return this == DISCUSSION || this == VOTE || this == TALLY;
    }
}
