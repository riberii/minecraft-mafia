package dev.riberii.mafia.game;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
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

/**
 * Builds and protects a flat circular meeting platform at spawn large enough for 30 players.
 */
public final class MeetingPlatformManager implements Listener {

    public static final int DEFAULT_RADIUS = 10; // Diameter 21 blocks -> fits 30 players with generous spacing
    private static final int CLEAR_HEIGHT = 5;

    private String protectedWorld;
    private int centerX;
    private int floorY;
    private int centerZ;
    private int radius = DEFAULT_RADIUS;
    private boolean built = false;

    /**
     * Builds a flat circular platform centered at {@code center} with enough room for 30 players,
     * clears headroom above it, and returns the exact standing center location on top of the floor.
     */
    public Location buildPlatform(Location center, double circleRadius) {
        if (center == null || center.getWorld() == null) return center;
        World world = center.getWorld();
        int cx = center.getBlockX();
        int cz = center.getBlockZ();
        int r = Math.max(DEFAULT_RADIUS, (int) Math.ceil(circleRadius) + 3);
        int y = Math.max(world.getMinHeight() + 5, Math.min(world.getMaxHeight() - 10, center.getBlockY() - 1));

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double distSq = dx * dx + dz * dz;
                if (distSq > r * r + 0.5) continue;

                int bx = cx + dx;
                int bz = cz + dz;

                // Solid floor layer
                Material floorMat;
                if (dx == 0 && dz == 0) {
                    floorMat = Material.GOLD_BLOCK; // Center execution mark
                } else if (distSq >= (r - 1) * (r - 1)) {
                    floorMat = Material.POLISHED_DEEPSLATE; // Outer rim
                } else if ((dx + dz) % 2 == 0) {
                    floorMat = Material.STONE_BRICKS;
                } else {
                    floorMat = Material.POLISHED_ANDESITE;
                }
                world.getBlockAt(bx, y, bz).setType(floorMat, false);

                // Subtle rim lighting every few blocks
                if (distSq >= (r - 2) * (r - 2) && distSq < (r - 1) * (r - 1)
                        && (Math.abs(dx) == 0 || Math.abs(dz) == 0)) {
                    world.getBlockAt(bx, y, bz).setType(Material.SEA_LANTERN, false);
                }

                // Clear 5 blocks of headroom above platform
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

    public Location getCenterTop() {
        if (!built || protectedWorld == null) return null;
        World world = org.bukkit.Bukkit.getWorld(protectedWorld);
        if (world == null) return null;
        return new Location(world, centerX + 0.5, floorY + 1.0, centerZ + 0.5);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isProtectedBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isProtectedBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (isProtectedBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (isProtectedBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        if (isProtectedBlock(event.getToBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::isProtectedBlock);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::isProtectedBlock);
    }
}
