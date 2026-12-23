package dev.riberii.mafia.game;

import dev.riberii.mafia.config.PluginConfig;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/**
 * Blocks Nether and End portals by default. When enabled, links portals strictly
 * to the current game world's own Nether/End dimensions (creating them on demand
 * with the same seed if needed).
 */
public final class DimensionGuard implements Listener {

    private final PluginConfig config;
    private final GameManager gameManager;

    public DimensionGuard(PluginConfig config, GameManager gameManager) {
        this.config = config;
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        PlayerTeleportEvent.TeleportCause cause = event.getCause();
        boolean isNether = cause == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL;
        boolean isEnd = cause == PlayerTeleportEvent.TeleportCause.END_PORTAL;
        if (!isNether && !isEnd) return;

        if (isNether && !config.isNetherEnabled()) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("The Nether is disabled.", NamedTextColor.RED));
            return;
        }
        if (isEnd && !config.isEndEnabled()) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(Component.text("The End is disabled.", NamedTextColor.RED));
            return;
        }

        World fromWorld = event.getFrom().getWorld();
        World gameOverworld = resolveCurrentOverworld(fromWorld);
        if (gameOverworld == null) return;

        String baseName = gameOverworld.getName();
        if (isNether) {
            if (fromWorld.getEnvironment() == World.Environment.NORMAL) {
                World target = getOrCreateDimension(baseName + "_nether", World.Environment.NETHER, gameOverworld.getSeed());
                if (target != null) {
                    Location dest = new Location(target, event.getFrom().getX() / 8.0, event.getFrom().getY(), event.getFrom().getZ() / 8.0);
                    event.setTo(dest);
                    event.setCanCreatePortal(true);
                }
            } else if (fromWorld.getEnvironment() == World.Environment.NETHER) {
                Location dest = new Location(gameOverworld, event.getFrom().getX() * 8.0, event.getFrom().getY(), event.getFrom().getZ() * 8.0);
                event.setTo(dest);
                event.setCanCreatePortal(true);
            }
        } else {
            if (fromWorld.getEnvironment() == World.Environment.NORMAL) {
                World target = getOrCreateDimension(baseName + "_the_end", World.Environment.THE_END, gameOverworld.getSeed());
                if (target != null) {
                    event.setTo(target.getSpawnLocation());
                    event.setCanCreatePortal(true);
                }
            } else if (fromWorld.getEnvironment() == World.Environment.THE_END) {
                Location spawn = config.getSpawnLocation();
                event.setTo(spawn != null ? SafeLocationFinder.ensureSafeAt(
                        spawn.getWorld(), spawn.getX(), spawn.getY(), spawn.getZ(), spawn.getYaw(), spawn.getPitch())
                        : gameOverworld.getSpawnLocation());
            }
        }
    }

    private World resolveCurrentOverworld(World fromWorld) {
        World active = gameManager.getGameWorld();
        if (active != null && active.getEnvironment() == World.Environment.NORMAL) {
            return active;
        }
        String genName = config.getGeneratedWorldName();
        if (genName != null && !genName.isBlank()) {
            World gen = Bukkit.getWorld(genName);
            if (gen != null) return gen;
        }
        if (fromWorld.getEnvironment() == World.Environment.NORMAL) {
            return fromWorld;
        }
        String name = fromWorld.getName();
        if (name.endsWith("_nether")) {
            return Bukkit.getWorld(name.substring(0, name.length() - "_nether".length()));
        }
        if (name.endsWith("_the_end")) {
            return Bukkit.getWorld(name.substring(0, name.length() - "_the_end".length()));
        }
        return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst();
    }

    private World getOrCreateDimension(String name, World.Environment env, long seed) {
        World existing = Bukkit.getWorld(name);
        if (existing != null) return existing;
        // Track plugin-created dimension worlds so /mafia newgen can clean them up safely
        if (!name.equals("world_nether") && !name.equals("world_the_end")) {
            config.addOwnedGeneratedWorld(name);
        }
        return new WorldCreator(name)
                .environment(env)
                .seed(seed)
                .createWorld();
    }
}
