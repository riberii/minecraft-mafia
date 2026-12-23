package dev.riberii.mafia.core;

public enum Role {
    KILLER("Killer", "killer"),
    DETECTIVE("Detective", "innocent"),
    DOCTOR("Doctor", "innocent"),
    SCIENTIST("Scientist", "innocent"),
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
        return this == KILLER;
    }

    public boolean isInnocentTeam() {
        return this != KILLER;
    }
}
