package dev.riberii.mafia.game;

import dev.riberii.mafia.core.PlayerRecord;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Strips op from living game participants and blocks them from running /mafia even with permissions.
 * Persists suspended op UUIDs to {@code suspended-ops.yml} so a crash cannot lose anyone's op.
 * Spectators keep op. Console can always moderate.
 */
public final class SuspendedOpsManager implements Listener, GameHooks {

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final File file;
    private final Set<UUID> suspended = new LinkedHashSet<>();

    public SuspendedOpsManager(JavaPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.file = new File(plugin.getDataFolder(), "suspended-ops.yml");
        restoreCrashLeftovers();
    }

    private void restoreCrashLeftovers() {
        if (!file.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        List<String> raw = yaml.getStringList("uuids");
        int count = 0;
        for (String s : raw) {
            try {
                UUID uuid = UUID.fromString(s);
                OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
                offline.setOp(true);
                count++;
            } catch (IllegalArgumentException ignored) {}
        }
        if (count > 0) {
            plugin.getLogger().info("Restored op to " + count + " player(s) from previous crash/shutdown.");
        }
        suspended.clear();
        save();
    }

    private void save() {
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            YamlConfiguration yaml = new YamlConfiguration();
            List<String> list = new ArrayList<>();
            for (UUID uuid : suspended) {
                list.add(uuid.toString());
            }
            yaml.set("uuids", list);
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save suspended-ops.yml: " + e.getMessage());
        }
    }

    public void suspendIfOp(Player player) {
        if (player == null) return;
        if (player.isOp()) {
            suspended.add(player.getUniqueId());
            save();
            player.setOp(false);
            player.sendMessage(Component.text("Your op has been temporarily suspended while alive in the game.", NamedTextColor.GRAY));
        }
    }

    public void restoreIfSuspended(UUID uuid) {
        if (uuid == null || !suspended.remove(uuid)) return;
        save();
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            online.setOp(true);
            online.sendMessage(Component.text("Your op has been restored.", NamedTextColor.GRAY));
        } else {
            Bukkit.getOfflinePlayer(uuid).setOp(true);
        }
    }

    public void restoreAll() {
        if (suspended.isEmpty()) return;
        for (UUID uuid : new ArrayList<>(suspended)) {
            restoreIfSuspended(uuid);
        }
        suspended.clear();
        save();
    }

    @Override
    public void onGameStarted() {
        for (PlayerRecord rec : gameManager.getLivingRecords()) {
            Player player = Bukkit.getPlayer(rec.getUuid());
            if (player != null && player.isOnline()) {
                suspendIfOp(player);
            }
        }
    }

    @Override
    public void onPlayerEliminated(PlayerRecord record) {
        restoreIfSuspended(record.getUuid());
    }

    @Override
    public void onPlayerJoined(Player player, boolean isSpectator) {
        UUID uuid = player.getUniqueId();
        if (gameManager.getPhase().isActive() && !isSpectator && gameManager.isAliveParticipant(uuid)) {
            suspendIfOp(player);
        } else if (suspended.contains(uuid)) {
            restoreIfSuspended(uuid);
        }
    }

    @Override
    public void onGameStopped() {
        restoreAll();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!gameManager.getPhase().isActive()) return;
        Player player = event.getPlayer();
        if (!gameManager.isAliveParticipant(player.getUniqueId())) return;

        String raw = event.getMessage();
        if (!raw.startsWith("/")) return;
        String firstToken = raw.substring(1).split("\\s+")[0].toLowerCase(Locale.ROOT);
        int colon = firstToken.indexOf(':');
        String baseCmd = colon >= 0 ? firstToken.substring(colon + 1) : firstToken;

        if (baseCmd.equals("mafia")) {
            event.setCancelled(true);
            player.sendMessage(Component.text("You cannot use /mafia while alive in a game.", NamedTextColor.RED));
        }
    }
}
