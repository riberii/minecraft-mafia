package dev.riberii.mafia.ui;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.Role;
import dev.riberii.mafia.core.TrackerRules;
import dev.riberii.mafia.game.GameHooks;
import dev.riberii.mafia.game.GameManager;
import dev.riberii.mafia.game.ImpostorAbilityManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Tracker role GUI and live coordinate action-bar updater.
 * - Opens a head menu (up to 54 slots) of all other living players (never shows roles).
 * - Updates target's live coordinates (X, Y, Z, dimension), distance, and tracker's own coordinates
 *   every 10 ticks (0.5s) on the action bar for {@code trackerDurationSeconds}.
 * - Sends the last tracked position once in chat when tracking expires naturally.
 * - Warns the target ("Someone is tracking you!" + sound) without revealing the tracker.
 * - Handles invisible Sneaky Murderer targets ("Signal lost", no cooldown if invisible at click,
 *   no post-vanish chat message if they vanish mid-track).
 * - Blocked during grace period and meetings with a clear explanation (consumes nothing).
 */
public final class TrackerMenu implements Listener, GameHooks {

    private static final class TrackerHolder implements InventoryHolder {
        @Override
        public @NotNull Inventory getInventory() { return null; }
    }

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final NamespacedKey targetKey;
    private ImpostorAbilityManager impostorAbilities;

    private final Map<UUID, TrackerRules> states = new HashMap<>();
    private BukkitTask trackTask;

    public TrackerMenu(JavaPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.targetKey = new NamespacedKey(plugin, "tracker_target");
    }

    public void setImpostorAbilities(ImpostorAbilityManager impostorAbilities) {
        this.impostorAbilities = impostorAbilities;
    }

    public boolean isCurrentlyTracking(UUID trackerUuid) {
        TrackerRules rules = states.get(trackerUuid);
        return rules != null && rules.isTrackingActive();
    }

    public void openFor(Player tracker) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) return;
        PlayerRecord rec = gameManager.getRecord(tracker.getUniqueId());
        if (rec == null || !rec.isAlive() || rec.getRole() != Role.TRACKER) {
            return;
        }
        if (!TrackerRules.isPhaseAllowed(phase)) {
            tracker.sendMessage(Component.text(phase.isMeeting()
                    ? "Tracking is disabled during meetings. Try again afterward."
                    : "Tracking is available after the grace period.", NamedTextColor.RED));
            return;
        }
        long now = System.currentTimeMillis();
        TrackerRules rules = states.computeIfAbsent(tracker.getUniqueId(), k -> new TrackerRules());
        if (rules.isOnCooldown(now)) {
            long remSec = (rules.getRemainingCooldownMs(now) + 999L) / 1000L;
            tracker.sendMessage(Component.text("Tracker is on cooldown (" + GameManager.formatDuration(remSec) + " left).",
                    NamedTextColor.RED));
            return;
        }

        List<PlayerRecord> candidates = gameManager.getLivingRecords().stream()
                .filter(r -> !r.getUuid().equals(tracker.getUniqueId()))
                .sorted(Comparator.comparing(PlayerRecord::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        if (candidates.isEmpty()) {
            tracker.sendMessage(Component.text("No other living players to track.", NamedTextColor.YELLOW));
            return;
        }

        int size = Math.max(9, ((candidates.size() + 8) / 9) * 9);
        size = Math.min(54, size);

        Inventory inv = Bukkit.createInventory(new TrackerHolder(), size,
                Component.text("Track Player", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD));

        for (int i = 0; i < candidates.size() && i < size; i++) {
            PlayerRecord target = candidates.get(i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(target.getUuid()));
                meta.displayName(Component.text(target.getName(), NamedTextColor.WHITE)
                        .decoration(TextDecoration.ITALIC, false));
                meta.lore(List.of(
                        Component.text("Click to track live location", NamedTextColor.GRAY)
                                .decoration(TextDecoration.ITALIC, false)
                ));
                meta.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, target.getUuid().toString());
                head.setItemMeta(meta);
            }
            inv.setItem(i, head);
        }

        tracker.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player tracker)) return;
        if (!(event.getInventory().getHolder() instanceof TrackerHolder)) return;

        event.setCancelled(true);
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) {
            tracker.closeInventory();
            return;
        }
        PlayerRecord trackerRec = gameManager.getRecord(tracker.getUniqueId());
        if (trackerRec == null || !trackerRec.isAlive() || trackerRec.getRole() != Role.TRACKER) {
            tracker.closeInventory();
            return;
        }
        if (!TrackerRules.isPhaseAllowed(phase)) {
            tracker.closeInventory();
            tracker.sendMessage(Component.text(phase.isMeeting()
                    ? "Tracking is disabled during meetings. Try again afterward."
                    : "Tracking is available after the grace period.", NamedTextColor.RED));
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() != Material.PLAYER_HEAD || !clicked.hasItemMeta()) return;
        String uuidStr = clicked.getItemMeta().getPersistentDataContainer().get(targetKey, PersistentDataType.STRING);
        if (uuidStr == null) return;

        UUID targetUuid;
        try {
            targetUuid = UUID.fromString(uuidStr);
        } catch (IllegalArgumentException e) {
            return;
        }

        GameSettings settings = gameManager.getSettings();
        if (settings == null) {
            tracker.closeInventory();
            return;
        }

        PlayerRecord targetRec = gameManager.getRecord(targetUuid);
        Player target = Bukkit.getPlayer(targetUuid);
        boolean alive = targetRec != null && targetRec.isAlive();
        boolean online = target != null && target.isOnline();
        boolean invisible = impostorAbilities != null && impostorAbilities.isCurrentlyInvisible(targetUuid);

        long now = System.currentTimeMillis();
        TrackerRules rules = states.computeIfAbsent(tracker.getUniqueId(), k -> new TrackerRules());
        TrackerRules.StartResult result = rules.tryStart(
                phase,
                targetUuid,
                alive,
                online,
                invisible,
                now,
                settings.trackerDurationSeconds() * 1000L,
                settings.trackerCooldownSeconds() * 1000L
        );

        tracker.closeInventory();
        switch (result) {
            case BLOCKED_PHASE -> tracker.sendMessage(Component.text(phase.isMeeting()
                    ? "Tracking is disabled during meetings. Try again afterward."
                    : "Tracking is available after the grace period.", NamedTextColor.RED));
            case ON_COOLDOWN -> {
                long remSec = (rules.getRemainingCooldownMs(now) + 999L) / 1000L;
                tracker.sendMessage(Component.text("Tracker is on cooldown (" + GameManager.formatDuration(remSec) + " left).",
                        NamedTextColor.RED));
            }
            case SIGNAL_LOST -> tracker.sendMessage(Component.text("Signal lost", NamedTextColor.DARK_PURPLE));
            case INVALID_TARGET -> tracker.sendMessage(Component.text("That player can no longer be tracked.", NamedTextColor.RED));
            case STARTED -> {
                tracker.sendMessage(Component.text("Tracking " + targetRec.getName() + " for "
                        + settings.trackerDurationSeconds() + "s!", NamedTextColor.LIGHT_PURPLE));
                // Warn the target without revealing who is tracking them
                target.sendMessage(Component.text("Someone is tracking you!", NamedTextColor.RED, TextDecoration.BOLD));
                target.playSound(target.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 0.7f);
                // Show immediate first update
                tickTracker(tracker, rules, now);
            }
        }
    }

    private void startTask() {
        stopTask();
        trackTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            GamePhase phase = gameManager.getPhase();
            if (!phase.isActive() || phase.isMeeting()) return;
            long now = System.currentTimeMillis();
            for (Map.Entry<UUID, TrackerRules> entry : new HashMap<>(states).entrySet()) {
                TrackerRules rules = entry.getValue();
                if (!rules.isTrackingActive()) continue;
                Player tracker = Bukkit.getPlayer(entry.getKey());
                PlayerRecord trackerRec = gameManager.getRecord(entry.getKey());
                if (tracker == null || !tracker.isOnline() || trackerRec == null || !trackerRec.isAlive()) {
                    rules.stop();
                    continue;
                }
                tickTracker(tracker, rules, now);
            }
        }, 10L, 10L); // every half second
    }

    private void stopTask() {
        if (trackTask != null) {
            trackTask.cancel();
            trackTask = null;
        }
    }

    private void tickTracker(Player tracker, TrackerRules rules, long now) {
        UUID targetUuid = rules.getActiveTargetUuid();
        if (targetUuid == null) return;

        PlayerRecord targetRec = gameManager.getRecord(targetUuid);
        Player target = Bukkit.getPlayer(targetUuid);
        boolean alive = targetRec != null && targetRec.isAlive();
        boolean online = target != null && target.isOnline();
        boolean invisible = impostorAbilities != null && impostorAbilities.isCurrentlyInvisible(targetUuid);

        TrackerRules.TickResult res = rules.evaluateTick(alive, online, invisible, now);
        switch (res) {
            case INACTIVE -> {}
            case ACTIVE -> {
                Location tLoc = target.getLocation();
                Location sLoc = tracker.getLocation();
                String tWorld = worldLabel(tLoc.getWorld());
                int tx = tLoc.getBlockX();
                int ty = tLoc.getBlockY();
                int tz = tLoc.getBlockZ();
                int sx = sLoc.getBlockX();
                int sy = sLoc.getBlockY();
                int sz = sLoc.getBlockZ();
                rules.updateLastPosition(new TrackerRules.PositionSnapshot(tWorld, tx, ty, tz, now));

                String distStr = (tLoc.getWorld() != null && tLoc.getWorld().equals(sLoc.getWorld()))
                        ? Math.round(tLoc.distance(sLoc)) + "m"
                        : "other dim";
                long remSec = (rules.getRemainingTrackingMs(now) + 999L) / 1000L;
                tracker.sendActionBar(Component.text(
                        targetRec.getName() + ": " + tx + ", " + ty + ", " + tz + " (" + tWorld + ") | "
                                + distStr + " | You: " + sx + ", " + sy + ", " + sz + " [" + remSec + "s]",
                        NamedTextColor.LIGHT_PURPLE
                ));
            }
            case EXPIRED_WITH_LAST_POS -> {
                Optional<TrackerRules.PositionSnapshot> lastOpt = rules.getLastPosition();
                // Snapshot current position if we never caught a tick yet (and target is not invisible)
                TrackerRules.PositionSnapshot pos = lastOpt.orElseGet(() -> {
                    Location tLoc = target.getLocation();
                    return new TrackerRules.PositionSnapshot(
                            worldLabel(tLoc.getWorld()),
                            tLoc.getBlockX(), tLoc.getBlockY(), tLoc.getBlockZ(), now
                    );
                });
                rules.stop();
                tracker.sendActionBar(Component.empty());
                tracker.sendMessage(Component.text(
                        "Last tracked position of " + targetRec.getName() + ": "
                                + pos.x() + ", " + pos.y() + ", " + pos.z() + " (" + pos.worldLabel() + ").",
                        NamedTextColor.LIGHT_PURPLE
                ));
            }
            case TARGET_VANISHED -> {
                tracker.sendActionBar(Component.empty());
                tracker.sendMessage(Component.text("Signal lost", NamedTextColor.DARK_PURPLE));
            }
            case TARGET_LOST -> {
                tracker.sendActionBar(Component.empty());
                tracker.sendMessage(Component.text("Signal lost: target is no longer available.", NamedTextColor.YELLOW));
            }
        }
    }

    private String worldLabel(World world) {
        if (world == null) return "Unknown";
        return switch (world.getEnvironment()) {
            case NORMAL -> "Overworld";
            case NETHER -> "Nether";
            case THE_END -> "End";
            default -> world.getName();
        };
    }

    public void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof TrackerHolder) {
                p.closeInventory();
            }
        }
    }

    public void stopAllTracking() {
        for (Map.Entry<UUID, TrackerRules> entry : states.entrySet()) {
            if (entry.getValue().isTrackingActive()) {
                entry.getValue().stop();
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p != null && p.isOnline()) {
                    p.sendActionBar(Component.empty());
                }
            }
        }
    }

    public void onPlayerQuit(UUID uuid) {
        TrackerRules own = states.get(uuid);
        if (own != null) {
            own.stop();
        }
        for (Map.Entry<UUID, TrackerRules> entry : states.entrySet()) {
            TrackerRules rules = entry.getValue();
            if (rules.isTrackingActive() && uuid.equals(rules.getActiveTargetUuid())) {
                rules.stop();
                Player tracker = Bukkit.getPlayer(entry.getKey());
                if (tracker != null && tracker.isOnline()) {
                    tracker.sendActionBar(Component.empty());
                    tracker.sendMessage(Component.text("Signal lost: target disconnected.", NamedTextColor.YELLOW));
                }
            }
        }
    }

    @Override
    public void onGameStarted() {
        states.clear();
        startTask();
    }

    @Override
    public void onMeetingStarted() {
        stopAllTracking();
        closeAll();
    }

    @Override
    public void onPlayerEliminated(PlayerRecord record) {
        if (record == null) return;
        UUID uuid = record.getUuid();
        TrackerRules own = states.get(uuid);
        if (own != null) {
            own.stop();
        }
        for (Map.Entry<UUID, TrackerRules> entry : states.entrySet()) {
            TrackerRules rules = entry.getValue();
            if (rules.isTrackingActive() && uuid.equals(rules.getActiveTargetUuid())) {
                rules.stop();
                Player tracker = Bukkit.getPlayer(entry.getKey());
                if (tracker != null && tracker.isOnline()) {
                    tracker.sendActionBar(Component.empty());
                    tracker.sendMessage(Component.text("Signal lost: target is no longer available.", NamedTextColor.YELLOW));
                }
            }
        }
    }

    @Override
    public void onGameStopped() {
        stopTask();
        closeAll();
        stopAllTracking();
        states.clear();
    }

    public void shutdown() {
        onGameStopped();
    }
}
