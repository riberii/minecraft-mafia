package dev.riberii.mafia.voice;

import dev.riberii.mafia.game.GameHooks;

/**
 * Abstraction over optional voice chat integration.
 * When Simple Voice Chat is absent, a no-op implementation is used.
 */
public interface VoiceBridge extends GameHooks {
    default void shutdown() {}

    static VoiceBridge noop() {
        return new VoiceBridge() {};
    }
}
