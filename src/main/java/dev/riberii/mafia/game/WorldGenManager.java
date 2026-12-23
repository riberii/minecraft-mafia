package dev.riberii.mafia.game;

import dev.riberii.mafia.config.PluginConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Handles {@code /mafia newgen}: creates a fresh overworld with a random seed,
 * builds the protected meeting platform, moves everyone there with cleared inventories,
 * and unloads + deletes the previous generated world (never touching the default lobby world).
 */
public final class WorldGenManager implements Listener {

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final GameManager gameManager;
    private final MeetingPlatformManager platformManager;
    private final HandbookManager handbookManager;
    private final String lobbyWorldName;

    public WorldGenManager(JavaPlugin plugin, PluginConfig config, GameManager gameManager,
                           MeetingPlatformManager platformManager, HandbookManager handbookManager) {
        this.plugin = plugin;
        this.config = config;
        this.gameManager = gameManager;
        this.platformManager = platformManager;
        this.handbookManager = handbookManager;
        this.lobbyWorldName = Bukkit.getWorlds().isEmpty() ? "world" : Bukkit.getWorlds().getFirst().getName();
    }

    public void runNewGen(CommandSender sender) {
        if (gameManager.getPhase().isActive()) {
            sender.sendMessage(Component.text("Cannot run /mafia newgen while a game is running.", NamedTextColor.RED));
            return;
        }

        Bukkit.getServer().sendMessage(Component.text(
                "Generating a new game world... the server may lag briefly.", NamedTextColor.YELLOW));

        // Run on the next tick so players receive the warning before chunk generation begins
        Bukkit.getScheduler().runTask(plugin, () -> {
            String previousGen = config.getGeneratedWorldName();
            String newName = "mafia_game_" + System.currentTimeMillis();
            long seed = new Random().nextLong();

            World newWorld = new WorldCreator(newName)
                    .environment(World.Environment.NORMAL)
                    .seed(seed)
                    .createWorld();

            if (newWorld == null) {
                sender.sendMessage(Component.text("Failed to create new world '" + newName + "'.", NamedTextColor.RED));
                return;
            }

            config.addOwnedGeneratedWorld(newName);
            config.setGeneratedWorldName(newName);

            Location rawSpawn = newWorld.getSpawnLocation();
            Location platformCenter = platformManager.buildPlatform(rawSpawn, config.getMeetingCircleRadius());
            newWorld.setSpawnLocation(platformCenter);
            config.setSpawnLocation(platformCenter);

            List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
            List<Location> spots = SafeLocationFinder.findUniqueCircleSpots(platformCenter, Math.min(5.0, config.getMeetingCircleRadius()), Math.max(1, online.size()));

            for (int i = 0; i < online.size(); i++) {
                Player p = online.get(i);
                p.getInventory().clear();
                p.getInventory().setArmorContents(null);
                p.getInventory().setItemInOffHand(null);
                p.teleport(i < spots.size() ? spots.get(i) : platformCenter);
                handbookManager.giveIfMissing(p);
            }

            // Unload and delete previous generated worlds (NEVER delete the default lobby world!)
            int deleted = 0;
            List<String> candidates = new ArrayList<>(config.getOwnedGeneratedWorlds());
            for (String oldName : candidates) {
                if (oldName.equals(newName)) continue;
                if (oldName.equals(lobbyWorldName)) continue;
                if (oldName.equals(lobbyWorldName + "_nether") || oldName.equals(lobbyWorldName + "_the_end")) continue;
                if (previousGen != null && !previousGen.isBlank() && oldName.equals(previousGen)) {
                    if (unloadAndDelete(oldName)) deleted++;
                } else if (oldName.startsWith(previousGen + "_nether") || oldName.startsWith(previousGen + "_the_end")) {
                    if (unloadAndDelete(oldName)) deleted++;
                } else if (!oldName.equals(newName)) {
                    if (unloadAndDelete(oldName)) deleted++;
                }
            }

            Bukkit.getServer().sendMessage(Component.text(
                    "New world '" + newName + "' is ready! Seed: " + seed, NamedTextColor.GREEN));
            sender.sendMessage(Component.text(
                    "Moved " + online.size() + " player(s). Cleaned up " + deleted + " previous generated world(s).",
                    NamedTextColor.GRAY));
        });
    }

    private boolean unloadAndDelete(String worldName) {
        if (worldName == null || worldName.isBlank()) return false;
        if (worldName.equals(lobbyWorldName)) return false;

        World world = Bukkit.getWorld(worldName);
        File folder = null;
        if (world != null) {
            // Safety: evacuate anyone still inside to the new world first
            Location fallback = config.getSpawnLocation();
            for (Player p : new ArrayList<>(world.getPlayers())) {
                if (fallback != null && !fallback.getWorld().equals(world)) {
                    p.teleport(fallback);
                }
            }
            folder = world.getWorldFolder();
            boolean unloaded = Bukkit.unloadWorld(world, false);
            if (!unloaded) {
                plugin.getLogger().warning("Could not unload old generated world '" + worldName + "'; skipping delete.");
                return false;
            }
        } else {
            folder = new File(Bukkit.getWorldContainer(), worldName);
        }

        if (folder.exists() && deleteRecursive(folder)) {
            config.removeOwnedGeneratedWorld(worldName);
            plugin.getLogger().info("Deleted previous generated world folder: " + worldName);
            return true;
        }
        return false;
    }

    private boolean deleteRecursive(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (!deleteRecursive(child)) return false;
                }
            }
        }
        return file.delete();
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (gameManager.getPhase().isActive()) return;
        String genName = config.getGeneratedWorldName();
        if (genName == null || genName.isBlank()) return;
        World genWorld = Bukkit.getWorld(genName);
        if (genWorld == null) return;

        Player player = event.getPlayer();
        if (!player.getWorld().getName().equals(genName)) {
            Location spawn = config.getSpawnLocation();
            if (spawn != null && spawn.getWorld().getName().equals(genName)) {
                player.teleport(SafeLocationFinder.ensureSafeAt(genWorld, spawn.getX(), spawn.getY(), spawn.getZ(), spawn.getYaw(), spawn.getPitch()));
            } else {
                player.teleport(genWorld.getSpawnLocation());
            }
        }
    }
}
