package dev.riberii.mafia.core;

public enum WinResult {
    TOWN_WIN("Town wins! Every killer has been eliminated."),
    KILLERS_WIN("Killers win! They equal or outnumber the remaining innocents."),
    DRAW("Draw! Nobody survived.");

    private final String message;

    WinResult(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }
}
