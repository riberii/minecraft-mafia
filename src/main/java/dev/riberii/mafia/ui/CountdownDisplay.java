package dev.riberii.mafia.ui;

import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.game.GameHooks;
import dev.riberii.mafia.game.GameManager;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Displays innocent-vs-innocent countdowns as an on-screen BossBar and killer cooldowns on the action bar.
 */
public final class CountdownDisplay implements GameHooks {

    private final GameManager gameManager;
    private final Map<UUID, BossBar> activeBars = new HashMap<>();

    public CountdownDisplay(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @Override
    public void onTick(long nowMs) {
        long totalCountdownMs = Math.max(1L, gameManager.getSettings().innocentCountdownSeconds() * 1000L);

        // Clean up bars whose players died, saved by shield, or left
        Iterator<Map.Entry<UUID, BossBar>> it = activeBars.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, BossBar> entry = it.next();
            PlayerRecord rec = gameManager.getRecord(entry.getKey());
            if (rec == null || !rec.isAlive() || !rec.hasActiveCountdown()) {
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p != null) p.hideBossBar(entry.getValue());
                it.remove();
            }
        }

        for (PlayerRecord rec : gameManager.getLivingRecords()) {
            Player player = Bukkit.getPlayer(rec.getUuid());
            if (player == null || !player.isOnline()) continue;

            if (rec.hasActiveCountdown() && !rec.isDisconnected() && !rec.isCountdownPaused()) {
                long remMs = rec.getRemainingCountdownMs(nowMs);
                long remSec = (remMs + 999L) / 1000L;
                float progress = Math.max(0f, Math.min(1f, (float) remMs / (float) totalCountdownMs));
                BossBar bar = activeBars.computeIfAbsent(rec.getUuid(), id -> {
                    BossBar b = BossBar.bossBar(
                            Component.text("Death Countdown: " + GameManager.formatDuration(remSec), NamedTextColor.RED),
                            progress,
                            BossBar.Color.RED,
                            BossBar.Overlay.PROGRESS
                    );
                    player.showBossBar(b);
                    return b;
                });
                bar.name(Component.text("Death Countdown: " + GameManager.formatDuration(remSec), NamedTextColor.RED));
                bar.progress(progress);
            }

            if (rec.isOnKillerCooldown(nowMs)) {
                long remSec = (rec.getRemainingKillerCooldownMs(nowMs) + 999L) / 1000L;
                player.sendActionBar(Component.text("Kill cooldown: " + GameManager.formatDuration(remSec), NamedTextColor.DARK_RED));
            }
        }
    }

    @Override
    public void onPlayerJoined(Player player, boolean isSpectator) {
        BossBar bar = activeBars.get(player.getUniqueId());
        if (bar != null) {
            player.showBossBar(bar);
        }
    }

    @Override
    public void onGameStopped() {
        for (Map.Entry<UUID, BossBar> entry : activeBars.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null) {
                p.hideBossBar(entry.getValue());
            }
        }
        activeBars.clear();
    }
}
