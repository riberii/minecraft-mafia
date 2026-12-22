package dev.riberii.mafia.ui;

import dev.riberii.mafia.game.GameHooks;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hides nametags, empties the tab list, and disables locator bar, death messages, and advancement messages.
 * Fully restores all players and world gamerules when a game stops or the server shuts down.
 */
public final class ScoreboardAndTabManager implements GameHooks {

    private record SavedGameRules(Boolean locatorBar, Boolean deathMessages, Boolean advancementMessages) {}

    private final JavaPlugin plugin;
    private Scoreboard hiddenScoreboard;
    private Team hiddenTeam;
    private final Map<UUID, SavedGameRules> savedRulesByWorld = new HashMap<>();
    private boolean active = false;

    public ScoreboardAndTabManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void onGameStarted() {
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        this.hiddenScoreboard = manager.getNewScoreboard();
        this.hiddenTeam = hiddenScoreboard.registerNewTeam("mafia_hidden");
        this.hiddenTeam.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        this.active = true;

        savedRulesByWorld.clear();
        for (World world : Bukkit.getWorlds()) {
            savedRulesByWorld.put(world.getUID(), new SavedGameRules(
                    world.getGameRuleValue(GameRules.LOCATOR_BAR),
                    world.getGameRuleValue(GameRules.SHOW_DEATH_MESSAGES),
                    world.getGameRuleValue(GameRules.SHOW_ADVANCEMENT_MESSAGES)
            ));
            world.setGameRule(GameRules.LOCATOR_BAR, false);
            world.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
            world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            applyToPlayer(player);
        }
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            for (Player target : Bukkit.getOnlinePlayers()) {
                if (!viewer.getUniqueId().equals(target.getUniqueId())) {
                    viewer.unlistPlayer(target);
                }
            }
        }
    }

    @Override
    public void onPlayerJoined(Player player, boolean isSpectator) {
        if (!active) return;
        applyToPlayer(player);
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (!other.getUniqueId().equals(player.getUniqueId())) {
                player.unlistPlayer(other);
                other.unlistPlayer(player);
            }
        }
        // Re-apply 5 ticks later in case client processes initial player-info packet after join event
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!active || !player.isOnline()) return;
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!other.getUniqueId().equals(player.getUniqueId())) {
                    player.unlistPlayer(other);
                    other.unlistPlayer(player);
                }
            }
        }, 5L);
    }

    @Override
    public void onGameStopped() {
        if (!active) return;
        active = false;

        Scoreboard mainScoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.setScoreboard(mainScoreboard);
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (!player.getUniqueId().equals(other.getUniqueId())) {
                    player.listPlayer(other);
                }
            }
        }

        for (Map.Entry<UUID, SavedGameRules> entry : savedRulesByWorld.entrySet()) {
            World world = Bukkit.getWorld(entry.getKey());
            if (world == null) continue;
            SavedGameRules saved = entry.getValue();
            if (saved.locatorBar() != null) {
                world.setGameRule(GameRules.LOCATOR_BAR, saved.locatorBar());
            }
            if (saved.deathMessages() != null) {
                world.setGameRule(GameRules.SHOW_DEATH_MESSAGES, saved.deathMessages());
            }
            if (saved.advancementMessages() != null) {
                world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, saved.advancementMessages());
            }
        }
        savedRulesByWorld.clear();
        hiddenTeam = null;
        hiddenScoreboard = null;
    }

    private void applyToPlayer(Player player) {
        if (hiddenScoreboard == null || hiddenTeam == null) return;
        player.setScoreboard(hiddenScoreboard);
        hiddenTeam.addEntry(player.getName());
    }
}
