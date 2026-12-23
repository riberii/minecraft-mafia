package dev.riberii.mafia.game;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public final class SafeLocationFinder {

    private SafeLocationFinder() {}

    /**
     * Checks if standing at (bx, standY, bz) is safe: solid non-hazard ground below,
     * two blocks of passable non-hazard headroom at standY and standY + 1.
     */
    public static boolean isSafeSpot(World world, int bx, int standY, int bz) {
        if (world == null) return false;
        if (standY <= world.getMinHeight() + 1 || standY >= world.getMaxHeight() - 2) {
            return false;
        }
        Block ground = world.getBlockAt(bx, standY - 1, bz);
        Block feet = world.getBlockAt(bx, standY, bz);
        Block head = world.getBlockAt(bx, standY + 1, bz);
        return isSafeGround(ground.getType()) && isPassable(feet.getType()) && isPassable(head.getType());
    }

    /**
     * Finds the nearest safe Y coordinate at (bx, bz) starting near preferredY, falling back to surface.
     */
    public static Location ensureSafeAt(World world, double x, double preferredY, double z, float yaw, float pitch) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int py = (int) Math.floor(preferredY);

        for (int dy = 0; dy <= 16; dy++) {
            if (isSafeSpot(world, bx, py + dy, bz)) {
                return new Location(world, bx + 0.5, py + dy, bz + 0.5, yaw, pitch);
            }
            if (dy > 0 && isSafeSpot(world, bx, py - dy, bz)) {
                return new Location(world, bx + 0.5, py - dy, bz + 0.5, yaw, pitch);
            }
        }

        int highestY = world.getHighestBlockYAt(bx, bz);
        if (isSafeSpot(world, bx, highestY + 1, bz)) {
            return new Location(world, bx + 0.5, highestY + 1.0, bz + 0.5, yaw, pitch);
        }

        // Spiral search nearby columns within 6 blocks
        for (int r = 1; r <= 6; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) != r && Math.abs(dz) != r) continue;
                    int hx = bx + dx;
                    int hz = bz + dz;
                    int hy = world.getHighestBlockYAt(hx, hz);
                    if (isSafeSpot(world, hx, hy + 1, hz)) {
                        return new Location(world, hx + 0.5, hy + 1.0, hz + 0.5, yaw, pitch);
                    }
                }
            }
        }

        return new Location(world, bx + 0.5, Math.max(world.getMinHeight() + 2, highestY + 1.0), bz + 0.5, yaw, pitch);
    }

    /**
     * Finds a safe standing location randomly placed inside the world border.
     * Falls back to spawn surface if no clean spot is found after bounded attempts.
     */
    public static Location findRandomSafeInsideBorder(World world, Location fallback) {
        WorldBorder border = world.getWorldBorder();
        Location center = border.getCenter();
        double half = Math.max(2.0, border.getSize() / 2.0 - 3.0);
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (int attempt = 0; attempt < 60; attempt++) {
            double x = center.getX() + rng.nextDouble(-half, half);
            double z = center.getZ() + rng.nextDouble(-half, half);
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            int highestY = world.getHighestBlockYAt(bx, bz);
            if (isSafeSpot(world, bx, highestY + 1, bz)) {
                return new Location(world, bx + 0.5, highestY + 1.0, bz + 0.5);
            }
        }
        return clampInsideBorder(world, fallback != null ? fallback : world.getSpawnLocation());
    }

    /**
     * Clamps an existing location inside the current world border and ensures a safe spot.
     */
    public static Location clampInsideBorder(World world, Location target) {
        WorldBorder border = world.getWorldBorder();
        Location center = border.getCenter();
        double half = Math.max(1.0, border.getSize() / 2.0 - 2.0);

        double x = Math.max(center.getX() - half, Math.min(center.getX() + half, target.getX()));
        double z = Math.max(center.getZ() - half, Math.min(center.getZ() + half, target.getZ()));
        double y = target.getY();

        if (!target.getWorld().equals(world) || Math.abs(x - target.getX()) > 0.01 || Math.abs(z - target.getZ()) > 0.01) {
            int highestY = world.getHighestBlockYAt((int) Math.floor(x), (int) Math.floor(z));
            y = highestY + 1.0;
        }
        return ensureSafeAt(world, x, y, z, target.getYaw(), target.getPitch());
    }

    /**
     * Computes {@code count} unique safe spots arranged in a circle around {@code center}
     * (expanding to a second ring if needed so no two players share the same block).
     */
    public static List<Location> findUniqueCircleSpots(Location center, double radius, int count) {
        List<Location> spots = new ArrayList<>(count);
        if (center == null || center.getWorld() == null || count <= 0) {
            return spots;
        }
        World world = center.getWorld();
        Set<Long> usedKeys = new HashSet<>();
        double r = Math.max(2.0, radius);

        for (int i = 0; i < count; i++) {
            double angle = (2.0 * Math.PI * i) / count;
            Location spot = null;

            for (double radAttempt : new double[]{r, r + 2.0, r + 4.0}) {
                double x = center.getX() + radAttempt * Math.cos(angle);
                double z = center.getZ() + radAttempt * Math.sin(angle);
                float yaw = facingCenterYaw(center, x, z);
                Location candidate = ensureSafeAt(world, x, center.getY(), z, yaw, 0f);
                long key = blockKey(candidate.getBlockX(), candidate.getBlockZ());
                if (usedKeys.add(key)) {
                    spot = candidate;
                    break;
                }
            }

            if (spot == null) {
                // Spiral fallback to guarantee a unique safe block per player
                int cx = center.getBlockX();
                int cz = center.getBlockZ();
                outer:
                for (int dist = 1; dist <= 12; dist++) {
                    for (int dx = -dist; dx <= dist; dx++) {
                        for (int dz = -dist; dz <= dist; dz++) {
                            if (Math.abs(dx) != dist && Math.abs(dz) != dist) continue;
                            int bx = cx + dx;
                            int bz = cz + dz;
                            long key = blockKey(bx, bz);
                            if (usedKeys.contains(key)) continue;
                            float yaw = facingCenterYaw(center, bx + 0.5, bz + 0.5);
                            Location candidate = ensureSafeAt(world, bx + 0.5, center.getY(), bz + 0.5, yaw, 0f);
                            usedKeys.add(blockKey(candidate.getBlockX(), candidate.getBlockZ()));
                            spot = candidate;
                            break outer;
                        }
                    }
                }
            }

            if (spot == null) {
                spot = ensureSafeAt(world, center.getX(), center.getY(), center.getZ(), 0f, 0f);
            }
            spots.add(spot);
        }
        return spots;
    }

    private static float facingCenterYaw(Location center, double x, double z) {
        double dx = center.getX() - x;
        double dz = center.getZ() - z;
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static long blockKey(int bx, int bz) {
        return ((long) bx << 32) ^ (bz & 0xffffffffL);
    }

    private static boolean isSafeGround(Material type) {
        return type.isSolid()
                && type != Material.LAVA
                && type != Material.FIRE
                && type != Material.SOUL_FIRE
                && type != Material.MAGMA_BLOCK
                && type != Material.CACTUS
                && type != Material.CAMPFIRE
                && type != Material.SOUL_CAMPFIRE
                && type != Material.SWEET_BERRY_BUSH
                && type != Material.POWDER_SNOW;
    }

    private static boolean isPassable(Material type) {
        return type.isAir() || (!type.isSolid()
                && type != Material.WATER
                && type != Material.LAVA
                && type != Material.FIRE
                && type != Material.SOUL_FIRE
                && type != Material.BUBBLE_COLUMN
                && type != Material.SWEET_BERRY_BUSH
                && type != Material.POWDER_SNOW
                && type != Material.WITHER_ROSE
                && type != Material.COBWEB);
    }
}
