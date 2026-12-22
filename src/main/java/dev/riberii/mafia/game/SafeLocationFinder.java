package dev.riberii.mafia.game;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;

import java.util.concurrent.ThreadLocalRandom;

public final class SafeLocationFinder {

    private SafeLocationFinder() {}

    /**
     * Finds a safe standing location randomly placed inside the world border.
     * Falls back to spawn surface if no clean spot is found after bounded attempts.
     */
    public static Location findRandomSafeInsideBorder(World world, Location fallback) {
        WorldBorder border = world.getWorldBorder();
        Location center = border.getCenter();
        double half = Math.max(2.0, border.getSize() / 2.0 - 3.0);
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        for (int attempt = 0; attempt < 40; attempt++) {
            double x = center.getX() + rng.nextDouble(-half, half);
            double z = center.getZ() + rng.nextDouble(-half, half);
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            int highestY = world.getHighestBlockYAt(bx, bz);
            if (highestY <= world.getMinHeight() + 1 || highestY >= world.getMaxHeight() - 2) {
                continue;
            }
            Block ground = world.getBlockAt(bx, highestY, bz);
            Block feet = world.getBlockAt(bx, highestY + 1, bz);
            Block head = world.getBlockAt(bx, highestY + 2, bz);
            if (isSafeGround(ground.getType()) && isPassable(feet.getType()) && isPassable(head.getType())) {
                return new Location(world, bx + 0.5, highestY + 1.0, bz + 0.5);
            }
        }
        return clampInsideBorder(world, fallback != null ? fallback : world.getSpawnLocation());
    }

    /**
     * Clamps an existing location inside the current world border and lifts it onto solid ground if needed.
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
        return new Location(world, x, y, z, target.getYaw(), target.getPitch());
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
        return type.isAir() || (!type.isSolid() && type != Material.LAVA && type != Material.FIRE && type != Material.SOUL_FIRE);
    }
}
