package dev.riberii.mafia.core;

public enum Role {
    KILLER("Killer", "killer"),
    MAFIA_BOSS("Mafia Boss", "killer"),
    SABOTEUR("Saboteur", "killer"),
    SNEAKY_MURDERER("Sneaky Murderer", "killer"),
    DETECTIVE("Detective", "innocent"),
    DOCTOR("Doctor", "innocent"),
    SCIENTIST("Scientist", "innocent"),
    TRACKER("Tracker", "innocent"),
    VIGILANTE("Vigilante", "innocent"),
    INNOCENT("Innocent", "innocent");

    private final String displayName;
    private final String teamLabel;

    Role(String displayName, String teamLabel) {
        this.displayName = displayName;
        this.teamLabel = teamLabel;
    }

    public String getDisplayName() {
        return displayName;
    }

    /** Public death announcement label: only "killer" or "innocent". */
    public String getTeamLabel() {
        return teamLabel;
    }

    public boolean isKiller() {
        return this == KILLER || this == MAFIA_BOSS || this == SABOTEUR || this == SNEAKY_MURDERER;
    }

    public boolean isInnocentTeam() {
        return !isKiller();
    }

    public boolean isBoss() {
        return this == MAFIA_BOSS;
    }

    public boolean isSaboteur() {
        return this == SABOTEUR;
    }

    public boolean isSneaky() {
        return this == SNEAKY_MURDERER;
    }

    public boolean isTracker() {
        return this == TRACKER;
    }
}
