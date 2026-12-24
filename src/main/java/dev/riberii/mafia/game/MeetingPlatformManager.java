package dev.riberii.mafia.game;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.WindCharge;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Builds and protects a flat circular meeting platform at spawn large enough for 30 players.
 * Also confines living players to the platform during meetings when {@code meeting-freeze} is on
 * (allowing walking and looking around, blocking leaving via walking, jumping, building, elytra,
 * vehicles, ender pearls, chorus fruit, and wind charges). Plugin teleports still work.
 */
public final class MeetingPlatformManager implements Listener {

    public static final int DEFAULT_RADIUS = 11; // Diameter 23 blocks -> comfortable fit for 30 players
    private static final int CLEAR_HEIGHT = 6;

    private String protectedWorld;
    private int centerX;
    private int floorY;
    private int centerZ;
    private int radius = DEFAULT_RADIUS;
    private boolean built = false;

    private BooleanSupplier isConfinedActive = () -> false;
    private Predicate<Player> isConfinedPlayer = p -> false;

    public void setConfinementChecks(BooleanSupplier isConfinedActive, Predicate<Player> isConfinedPlayer) {
        this.isConfinedActive = isConfinedActive != null ? isConfinedActive : () -> false;
        this.isConfinedPlayer = isConfinedPlayer != null ? isConfinedPlayer : p -> false;
    }

    public Location buildPlatform(Location center, double circleRadius) {
        if (center == null || center.getWorld() == null) return center;
        World world = center.getWorld();
        int cx = center.getBlockX();
        int cz = center.getBlockZ();
        int r = Math.max(DEFAULT_RADIUS, (int) Math.ceil(circleRadius) + 4);
        int y = Math.max(world.getMinHeight() + 5, Math.min(world.getMaxHeight() - 10, center.getBlockY() - 1));

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double distSq = dx * dx + dz * dz;
                if (distSq > r * r + 0.5) continue;

                int bx = cx + dx;
                int bz = cz + dz;

                Material floorMat;
                if (dx == 0 && dz == 0) {
                    floorMat = Material.GOLD_BLOCK;
                } else if (distSq >= (r - 1) * (r - 1)) {
                    floorMat = Material.POLISHED_DEEPSLATE;
                } else if ((dx + dz) % 2 == 0) {
                    floorMat = Material.STONE_BRICKS;
                } else {
                    floorMat = Material.POLISHED_ANDESITE;
                }
                world.getBlockAt(bx, y, bz).setType(floorMat, false);

                if (distSq >= (r - 2) * (r - 2) && distSq < (r - 1) * (r - 1)
                        && (Math.abs(dx) == 0 || Math.abs(dz) == 0)) {
                    world.getBlockAt(bx, y, bz).setType(Material.SEA_LANTERN, false);
                }

                for (int dy = 1; dy <= CLEAR_HEIGHT; dy++) {
                    Block above = world.getBlockAt(bx, y + dy, bz);
                    if (!above.getType().isAir()) {
                        above.setType(Material.AIR, false);
                    }
                }
            }
        }

        this.protectedWorld = world.getName();
        this.centerX = cx;
        this.floorY = y;
        this.centerZ = cz;
        this.radius = r;
        this.built = true;

        return new Location(world, cx + 0.5, y + 1.0, cz + 0.5, center.getYaw(), 0f);
    }

    public boolean isProtectedBlock(Block block) {
        if (!built || block == null || block.getWorld() == null) return false;
        if (!block.getWorld().getName().equals(protectedWorld)) return false;
        int dx = block.getX() - centerX;
        int dz = block.getZ() - centerZ;
        int dy = block.getY() - floorY;
        if (dy < 0 || dy > CLEAR_HEIGHT) return false;
        return dx * dx + dz * dz <= radius * radius + 1;
    }

    public boolean isInsidePlatform(Location loc) {
        if (!built || loc == null || loc.getWorld() == null) return true;
        if (!loc.getWorld().getName().equals(protectedWorld)) return false;
        double dx = loc.getX() - (centerX + 0.5);
        double dz = loc.getZ() - (centerZ + 0.5);
        double maxR = radius - 0.3;
        if (dx * dx + dz * dz > maxR * maxR) return false;
        return loc.getY() >= floorY && loc.getY() <= floorY + CLEAR_HEIGHT + 1.5;
    }

    public int getRadius() {
        return radius;
    }

    public Location getCenterTop() {
        if (!built || protectedWorld == null) return null;
        World world = Bukkit.getWorld(protectedWorld);
        if (world == null) return null;
        return new Location(world, centerX + 0.5, floorY + 1.0, centerZ + 0.5);
    }

    private boolean shouldConfine(Player player) {
        return built && isConfinedActive.getAsBoolean() && isConfinedPlayer.test(player);
    }

    // --- Platform protection ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isProtectedBlock(event.getBlock()) || shouldConfine(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isProtectedBlock(event.getBlock()) || shouldConfine(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (isProtectedBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (isProtectedBlock(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        if (isProtectedBlock(event.getToBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isProtectedBlock);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isProtectedBlock);
    }

    // --- Meeting confinement ---

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        if (to == null) return;
        Location from = event.getFrom();
        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) return;
        Player player = event.getPlayer();
        if (!shouldConfine(player)) return;

        if (!isInsidePlatform(to)) {
            if (isInsidePlatform(from)) {
                Location keep = from.clone();
                keep.setYaw(to.getYaw());
                keep.setPitch(to.getPitch());
                event.setTo(keep);
            } else {
                Location center = getCenterTop();
                if (center != null) {
                    center.setYaw(to.getYaw());
                    center.setPitch(to.getPitch());
                    event.setTo(center);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (!shouldConfine(player)) return;
        PlayerTeleportEvent.TeleportCause cause = event.getCause();
        // Allow plugin/command teleports (execution, shield pop, return, etc.)
        if (cause == PlayerTeleportEvent.TeleportCause.PLUGIN
                || cause == PlayerTeleportEvent.TeleportCause.COMMAND) {
            return;
        }
        if (cause == PlayerTeleportEvent.TeleportCause.ENDER_PEARL
                || cause == PlayerTeleportEvent.TeleportCause.CONSUMABLE_EFFECT
                || !isInsidePlatform(event.getTo())) {
            event.setCancelled(true);
            player.sendMessage(Component.text("You cannot leave the meeting platform until the meeting ends.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (event.isGliding() && shouldConfine(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (!(event.getEntered() instanceof Player player)) return;
        if (shouldConfine(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player player)) return;
        if (!shouldConfine(player)) return;
        if (event.getEntity() instanceof WindCharge
                || event.getEntity() instanceof org.bukkit.entity.EnderPearl) {
            event.setCancelled(true);
            player.sendMessage(Component.text("You cannot use movement projectiles during a meeting.", NamedTextColor.RED));
        }
    }
}
