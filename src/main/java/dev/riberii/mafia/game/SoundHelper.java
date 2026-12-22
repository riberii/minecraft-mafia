package dev.riberii.mafia.game;

import dev.riberii.mafia.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

/**
 * Plays global sounds to every online player at equal volume regardless of distance.
 */
public final class SoundHelper {

    private final PluginConfig config;

    public SoundHelper(PluginConfig config) {
        this.config = config;
    }

    public void playDeathSound() {
        playGlobal(config.getDeathSound(), config.getDeathSoundVolume(), config.getDeathSoundPitch());
    }

    public void playShieldPopSound() {
        playGlobal(config.getShieldPopSound(), config.getShieldPopSoundVolume(), config.getShieldPopSoundPitch());
    }

    public void playGlobal(String soundKey, float volume, float pitch) {
        if (soundKey == null || soundKey.isBlank()) return;
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playSound(player.getLocation(), soundKey, SoundCategory.MASTER, volume, pitch);
        }
    }
}
