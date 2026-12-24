package dev.riberii.mafia.game;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.SupplyDropRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Manages periodic Supply Drops to break up clustered player groups.
 * - Spawns every 4 minutes after grace (1 per 6 living players, min 2).
 * - Expires after 2 minutes.
 * - Claiming takes 5 seconds standing on the drop with at most 1 other living player within 10 blocks.
 * - Reward: 8 cooked beef + 1 random useful item (golden apple, shield, or bow + 16 arrows).
 */
public final class SupplyDropManager implements GameHooks {

    private static final class ActiveDrop {
        final Location center; // standable top surface
        final Block markerBlock;
        final BlockData previousBlockData;
        final TextDisplay label;
        final long expiresAtMs;
        UUID claimantUuid;
        long claimStartMs = 0L;

        ActiveDrop(Location center, Block markerBlock, BlockData previousBlockData, TextDisplay label, long expiresAtMs) {
            this.center = center;
            this.markerBlock = markerBlock;
            this.previousBlockData = previousBlockData;
            this.label = label;
            this.expiresAtMs = expiresAtMs;
        }
    }

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final List<ActiveDrop> activeDrops = new ArrayList<>();
    private BukkitTask progressTask;
    private long nextSpawnMs = 0L;

    public SupplyDropManager(JavaPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
    }

    private boolean isFeatureEnabled() {
        GameSettings s = gameManager.getSettings();
        return s != null && s.supplyDropsEnabled();
    }

    @Override
    public void onGameStarted() {
        clearAllDrops();
        nextSpawnMs = 0L;
        startTask();
    }

    @Override
    public void onPhaseChanged(GamePhase oldPhase, GamePhase newPhase) {
        if (oldPhase == GamePhase.GRACE && newPhase == GamePhase.SURVIVAL && isFeatureEnabled()) {
            nextSpawnMs = System.currentTimeMillis() + SupplyDropRules.SPAWN_INTERVAL_MS;
        }
        if (newPhase == GamePhase.FINAL_SHOWDOWN) {
            clearAllDrops();
        }
    }

    @Override
    public void onGameStopped() {
        stopTask();
        clearAllDrops();
        nextSpawnMs = 0L;
    }

    public void shutdown() {
        onGameStopped();
    }

    private void startTask() {
        stopTask();
        progressTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            GamePhase phase = gameManager.getPhase();
            if (!phase.isActive() || !isFeatureEnabled()) return;
            long now = System.currentTimeMillis();

            // Spawn wave check (only during SURVIVAL / FINAL_HUNT)
            if (SupplyDropRules.isPhaseAllowedForSpawning(phase)) {
                if (nextSpawnMs == 0L) {
                    nextSpawnMs = now + SupplyDropRules.SPAWN_INTERVAL_MS;
                } else if (now >= nextSpawnMs) {
                    spawnWave(now);
                    nextSpawnMs = now + SupplyDropRules.SPAWN_INTERVAL_MS;
                }
            }

            if (activeDrops.isEmpty()) return;

            Iterator<ActiveDrop> it = activeDrops.iterator();
            while (it.hasNext()) {
                ActiveDrop drop = it.next();
                if (now >= drop.expiresAtMs) {
                    removeDropVisuals(drop);
                    it.remove();
                    gameManager.broadcast(Component.text("A supply drop at "
                            + drop.center.getBlockX() + ", " + drop.center.getBlockY() + ", " + drop.center.getBlockZ()
                            + " expired.", NamedTextColor.GRAY));
                    continue;
                }
                if (phase.isMeeting()) {
                    drop.claimantUuid = null;
                    drop.claimStartMs = 0L;
                    updateDropLabel(drop, now, "Waiting...");
                    continue;
                }

                // Evaluate claiming
                List<Player> onPoint = new ArrayList<>();
                for (PlayerRecord rec : gameManager.getLivingRecords()) {
                    Player p = Bukkit.getPlayer(rec.getUuid());
                    if (p == null || !p.isOnline() || !p.getWorld().equals(drop.center.getWorld())) continue;
                    if (p.getLocation().distance(drop.center) <= SupplyDropRules.CLAIM_RADIUS_BLOCKS) {
                        onPoint.add(p);
                    }
                }

                if (onPoint.isEmpty()) {
                    drop.claimantUuid = null;
                    drop.claimStartMs = 0L;
                    updateDropLabel(drop, now, "Unclaimed");
                    continue;
                }

                Player claimant = onPoint.getFirst();
                if (drop.claimantUuid != null) {
                    for (Player p : onPoint) {
                        if (p.getUniqueId().equals(drop.claimantUuid)) {
                            claimant = p;
                            break;
                        }
                    }
                }

                int othersWithin10 = countOtherLivingWithin(claimant, drop.center, SupplyDropRules.CROWD_RADIUS_BLOCKS);
                if (!claimant.getUniqueId().equals(drop.claimantUuid)) {
                    drop.claimantUuid = claimant.getUniqueId();
                    drop.claimStartMs = now;
                }

                long elapsed = now - drop.claimStartMs;
                SupplyDropRules.ClaimState state = SupplyDropRules.evaluateClaim(true, true, othersWithin10, elapsed);
                switch (state) {
                    case TOO_CROWDED -> {
                        // Pause/reset claim timer when crowded
                        drop.claimStartMs = now;
                        claimant.sendActionBar(Component.text(
                                "Too crowded! At most 1 other player allowed within 10 blocks.", NamedTextColor.RED));
                        updateDropLabel(drop, now, "Too crowded!");
                    }
                    case PROGRESSING -> {
                        double secsLeft = Math.max(0.1, (SupplyDropRules.CLAIM_DURATION_MS - elapsed) / 1000.0);
                        claimant.sendActionBar(Component.text(
                                String.format(java.util.Locale.ROOT, "Claiming supply drop... %.1fs", secsLeft),
                                NamedTextColor.GOLD));
                        updateDropLabel(drop, now, "Claiming...");
                    }
                    case CLAIMED -> {
                        grantReward(claimant);
                        removeDropVisuals(drop);
                        it.remove();
                        claimant.sendActionBar(Component.text("Supply drop claimed!", NamedTextColor.GREEN));
                        claimant.playSound(claimant.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
                        gameManager.broadcast(Component.text("A supply drop at "
                                + drop.center.getBlockX() + ", " + drop.center.getBlockY() + ", " + drop.center.getBlockZ()
                                + " has been claimed!", NamedTextColor.GOLD));
                    }
                    default -> {}
                }
            }
        }, 10L, 10L);
    }

    private void stopTask() {
        if (progressTask != null) {
            progressTask.cancel();
            progressTask = null;
        }
    }

    private int countOtherLivingWithin(Player claimant, Location center, double radius) {
        int count = 0;
        for (PlayerRecord rec : gameManager.getLivingRecords()) {
            if (rec.getUuid().equals(claimant.getUniqueId())) continue;
            Player other = Bukkit.getPlayer(rec.getUuid());
            if (other == null || !other.isOnline() || !other.getWorld().equals(center.getWorld())) continue;
            if (other.getLocation().distance(center) <= radius) {
                count++;
            }
        }
        return count;
    }

    private void spawnWave(long now) {
        World world = gameManager.getGameWorld();
        if (world == null) return;
        int living = gameManager.getLivingRecords().size();
        if (living <= 0) return;

        int count = SupplyDropRules.computeDropCount(living);
        List<Location> chosen = new ArrayList<>();
        Location fallback = gameManager.getSpawnCenter();

        for (int i = 0; i < count; i++) {
            Location candidate = null;
            for (int attempt = 0; attempt < 25; attempt++) {
                Location loc = SafeLocationFinder.findRandomSafeInsideBorder(world, fallback);
                if (isFarEnough(loc, chosen) && isFarEnoughFromDrops(loc)) {
                    candidate = loc;
                    break;
                }
            }
            if (candidate == null) {
                candidate = SafeLocationFinder.findRandomSafeInsideBorder(world, fallback);
            }
            chosen.add(candidate);
        }

        long expiresAt = now + SupplyDropRules.EXPIRY_MS;
        gameManager.broadcast(Component.text("=== SUPPLY DROPS ===", NamedTextColor.GOLD, TextDecoration.BOLD));
        gameManager.broadcast(Component.text(chosen.size() + " supply drops landed! Stand on one for 5s "
                + "(max 1 other player within 10 blocks). Expires in 2m:", NamedTextColor.YELLOW));

        for (Location loc : chosen) {
            Block ground = world.getBlockAt(loc.getBlockX(), loc.getBlockY() - 1, loc.getBlockZ());
            BlockData prev = ground.getBlockData().clone();
            ground.setType(Material.GOLD_BLOCK, false);

            Location standCenter = new Location(world, loc.getBlockX() + 0.5, loc.getBlockY(), loc.getBlockZ() + 0.5);
            TextDisplay label = world.spawn(standCenter.clone().add(0, 1.8, 0), TextDisplay.class, d -> {
                d.text(Component.text("SUPPLY DROP (2m)", NamedTextColor.GOLD, TextDecoration.BOLD));
                d.setBillboard(Display.Billboard.CENTER);
                d.setSeeThrough(true);
                d.setPersistent(false);
                d.setBackgroundColor(Color.fromARGB(160, 0, 0, 0));
            });

            activeDrops.add(new ActiveDrop(standCenter, ground, prev, label, expiresAt));
            gameManager.broadcast(Component.text(" - " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ(),
                    NamedTextColor.AQUA));
        }
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.9f, 1.0f);
        }
    }

    private boolean isFarEnough(Location loc, List<Location> others) {
        for (Location o : others) {
            if (o.getWorld().equals(loc.getWorld()) && o.distance(loc) < SupplyDropRules.MIN_SEPARATION_BLOCKS) {
                return false;
            }
        }
        return true;
    }

    private boolean isFarEnoughFromDrops(Location loc) {
        for (ActiveDrop d : activeDrops) {
            if (d.center.getWorld().equals(loc.getWorld()) && d.center.distance(loc) < SupplyDropRules.MIN_SEPARATION_BLOCKS) {
                return false;
            }
        }
        return true;
    }

    private void updateDropLabel(ActiveDrop drop, long now, String status) {
        if (drop.label == null || !drop.label.isValid()) return;
        long remSec = Math.max(0L, (drop.expiresAtMs - now + 999L) / 1000L);
        drop.label.text(Component.text("SUPPLY DROP (" + GameManager.formatDuration(remSec) + ") - " + status,
                NamedTextColor.GOLD, TextDecoration.BOLD));
    }

    private void grantReward(Player player) {
        giveOrDrop(player, new ItemStack(Material.COOKED_BEEF, 8));
        int pick = ThreadLocalRandom.current().nextInt(3);
        switch (pick) {
            case 0 -> {
                giveOrDrop(player, new ItemStack(Material.GOLDEN_APPLE, 1));
                player.sendMessage(Component.text("Reward: 8 Cooked Beef + 1 Golden Apple!", NamedTextColor.GREEN));
            }
            case 1 -> {
                giveOrDrop(player, new ItemStack(Material.SHIELD, 1));
                player.sendMessage(Component.text("Reward: 8 Cooked Beef + 1 Shield!", NamedTextColor.GREEN));
            }
            default -> {
                giveOrDrop(player, new ItemStack(Material.BOW, 1));
                giveOrDrop(player, new ItemStack(Material.ARROW, 16));
                player.sendMessage(Component.text("Reward: 8 Cooked Beef + 1 Bow & 16 Arrows!", NamedTextColor.GREEN));
            }
        }
    }

    private void giveOrDrop(Player player, ItemStack item) {
        HashMap<Integer, ItemStack> overflow = player.getInventory().addItem(item);
        for (ItemStack left : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), left);
        }
    }

    private void removeDropVisuals(ActiveDrop drop) {
        if (drop.label != null && drop.label.isValid()) {
            drop.label.remove();
        }
        if (drop.markerBlock != null && drop.markerBlock.getType() == Material.GOLD_BLOCK) {
            drop.markerBlock.setBlockData(drop.previousBlockData, false);
        }
    }

    public void clearAllDrops() {
        for (ActiveDrop drop : activeDrops) {
            removeDropVisuals(drop);
        }
        activeDrops.clear();
    }
}
