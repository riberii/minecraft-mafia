package dev.riberii.mafia.game;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.PlayerRecord;
import org.bukkit.entity.Player;

/**
 * Extension callbacks notified by GameManager as phases and player states change.
 */
public interface GameHooks {
    default void onGameStarted() {}
    default void onPhaseChanged(GamePhase oldPhase, GamePhase newPhase) {}
    default void onPlayerEliminated(PlayerRecord record) {}
    default void onMeetingStarted() {}
    default void onMeetingEnded() {}
    default void onGameStopped() {}
    default void onPlayerJoined(Player player, boolean isSpectator) {}
    default void onVotePhaseEnded() {}
    default void onTick(long nowMs) {}
}
