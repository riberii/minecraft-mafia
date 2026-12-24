package dev.riberii.mafia.core;

/**
 * Pure rules for vanilla hunger restoration during a Mafia game (no Bukkit imports).
 */
public final class HungerRules {

    /** Standard vanilla starting saturation (not the 20.0 max buffer that stalls hunger drain). */
    public static final float START_SATURATION = 5.0f;
    public static final int START_FOOD_LEVEL = 20;

    private HungerRules() {}

    /**
     * Hunger should drain normally like vanilla survival in every active phase EXCEPT meetings.
     */
    public static boolean isHungerFrozen(GamePhase phase, boolean aliveParticipant) {
        return aliveParticipant && phase != null && phase.isMeeting();
    }

    /**
     * Returns true if the world difficulty should be temporarily upgraded to Normal for the game.
     */
    public static boolean shouldOverridePeaceful(String difficultyName) {
        return difficultyName != null && difficultyName.equalsIgnoreCase("PEACEFUL");
    }
}
