package dev.riberii.mafia.ui;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.GameSettings;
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
    private BossBar phaseBar;
    private long phaseTotalMs = 0L;

    public CountdownDisplay(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @Override
    public void onPhaseChanged(GamePhase oldPhase, GamePhase newPhase) {
        long now = System.currentTimeMillis();
        GameSettings settings = gameManager.getSettings();
        if (!newPhase.isActive() || settings == null) {
            hidePhaseBar();
            return;
        }

        phaseTotalMs = switch (newPhase) {
            case GRACE -> settings.graceSeconds() * 1000L;
            case SURVIVAL -> settings.meetingIntervalSeconds() * 1000L;
            case DISCUSSION -> settings.discussionSeconds() * 1000L;
            case VOTE -> settings.voteSeconds() * 1000L;
            case FINAL_HUNT -> settings.finalHuntSeconds() * 1000L;
            case FINAL_SHOWDOWN -> settings.showdownSeconds() * 1000L;
            default -> 0L;
        };

        if (phaseTotalMs <= 0L) {
            hidePhaseBar();
            return;
        }

        updatePhaseBar(now);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (phaseBar != null) {
                player.showBossBar(phaseBar);
            }
        }
    }

    @Override
    public void onTick(long nowMs) {
        updatePhaseBar(nowMs);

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

            if (rec.isSneakyInvisible(nowMs)) {
                // ImpostorAbilityManager displays remaining invisibility time on action bar
            } else if (rec.isOnKillerCooldown(nowMs)) {
                long remSec = (rec.getRemainingKillerCooldownMs(nowMs) + 999L) / 1000L;
                player.sendActionBar(Component.text("Kill cooldown: " + GameManager.formatDuration(remSec), NamedTextColor.DARK_RED));
            } else if (gameManager.getPhase().isCombatPhase() && rec.isInCombat(nowMs)) {
                long remSec = (rec.getRemainingCombatTagMs(nowMs) + 999L) / 1000L;
                player.sendActionBar(Component.text("In combat: " + GameManager.formatDuration(remSec) + " (logging out kills you)", NamedTextColor.GOLD));
            }
        }
    }

    @Override
    public void onPlayerJoined(Player player, boolean isSpectator) {
        if (phaseBar != null) {
            player.showBossBar(phaseBar);
        }
        BossBar bar = activeBars.get(player.getUniqueId());
        if (bar != null) {
            player.showBossBar(bar);
        }
    }

    @Override
    public void onGameStopped() {
        hidePhaseBar();
        for (Map.Entry<UUID, BossBar> entry : activeBars.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p != null) {
                p.hideBossBar(entry.getValue());
            }
        }
        activeBars.clear();
    }

    private void updatePhaseBar(long nowMs) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive() || phaseTotalMs <= 0L) {
            hidePhaseBar();
            return;
        }

        long remSec;
        String label;
        BossBar.Color color;
        switch (phase) {
            case GRACE -> {
                remSec = gameManager.getPhaseRemainingSeconds(nowMs);
                label = "Grace period ends in " + GameManager.formatDuration(remSec);
                color = BossBar.Color.YELLOW;
            }
            case SURVIVAL -> {
                remSec = gameManager.getNextMeetingRemainingSeconds(nowMs);
                label = "Next meeting in " + GameManager.formatDuration(remSec);
                color = BossBar.Color.BLUE;
            }
            case DISCUSSION -> {
                remSec = gameManager.getPhaseRemainingSeconds(nowMs);
                label = "Discussion ends in " + GameManager.formatDuration(remSec);
                color = BossBar.Color.GREEN;
            }
            case VOTE -> {
                remSec = gameManager.getPhaseRemainingSeconds(nowMs);
                label = "Voting ends in " + GameManager.formatDuration(remSec);
                color = BossBar.Color.PURPLE;
            }
            case FINAL_HUNT -> {
                remSec = gameManager.getPhaseRemainingSeconds(nowMs);
                label = "Final Hunt ends in " + GameManager.formatDuration(remSec);
                color = BossBar.Color.RED;
            }
            case FINAL_SHOWDOWN -> {
                if (gameManager.isShowdownGraceActive()) {
                    remSec = gameManager.getShowdownGraceRemainingSeconds(nowMs);
                    label = "Showdown starts in " + GameManager.formatDuration(remSec);
                    color = BossBar.Color.YELLOW;
                } else {
                    remSec = gameManager.getPhaseRemainingSeconds(nowMs);
                    label = "Showdown ends in " + GameManager.formatDuration(remSec);
                    color = BossBar.Color.RED;
                }
            }
            default -> {
                hidePhaseBar();
                return;
            }
        }

        float totalSec = Math.max(1f, phaseTotalMs / 1000f);
        float progress = Math.max(0f, Math.min(1f, remSec / totalSec));
        Component title = Component.text(label, NamedTextColor.WHITE);

        if (phaseBar == null) {
            phaseBar = BossBar.bossBar(title, progress, color, BossBar.Overlay.PROGRESS);
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.showBossBar(phaseBar);
            }
        } else {
            phaseBar.name(title);
            phaseBar.progress(progress);
            phaseBar.color(color);
        }
    }

    private void hidePhaseBar() {
        if (phaseBar != null) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.hideBossBar(phaseBar);
            }
            phaseBar = null;
        }
        phaseTotalMs = 0L;
    }
}
