package dev.riberii.mafia.game;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.InvestigationRules;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.Role;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Handles detective notebook reveals: private TextDisplay above the target's head
 * visible only to the revealing detective while the target remains alive.
 * - Shows exact role (including Saboteur and Tracker).
 * - Always blocked during meetings with a clear explanation.
 * - Hidden while the target is invisible (Sneaky Murderer Shadow Cloak) and restored afterward.
 * - When Investigation feature is ON: detectives start with 1 reveal, earn +1 every 6 minutes
 *   up to the configured max, and must stay within 10 blocks with LOS for 10 seconds to reveal.
 */
public final class RevealManager implements Listener, GameHooks {

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final NamespacedKey bookKey;

    // detectiveUuid -> (targetUuid -> TextDisplay)
    private final Map<UUID, Map<UUID, TextDisplay>> reveals = new HashMap<>();
    private final Set<UUID> hiddenTargets = new HashSet<>();
    private final Map<UUID, InvestigationRules> investigations = new HashMap<>();
    private final Map<UUID, Long> nextRevealEarnMs = new HashMap<>();
    private BukkitTask investigationTask;

    public RevealManager(JavaPlugin plugin, GameManager gameManager, NamespacedKey bookKey) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.bookKey = bookKey;
    }

    public NamespacedKey getBookKey() {
        return bookKey;
    }

    public boolean isDetectiveBook(ItemStack item) {
        if (item == null || item.getType() != Material.WRITABLE_BOOK) return false;
        if (!item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(bookKey, PersistentDataType.BYTE);
    }

    public void hideLabelsForTarget(UUID targetUuid) {
        hiddenTargets.add(targetUuid);
        for (Map.Entry<UUID, Map<UUID, TextDisplay>> detEntry : reveals.entrySet()) {
            TextDisplay d = detEntry.getValue().get(targetUuid);
            if (d == null || !d.isValid()) continue;
            Player detective = Bukkit.getPlayer(detEntry.getKey());
            if (detective != null && detective.isOnline()) {
                detective.hideEntity(plugin, d);
            }
        }
    }

    public void showLabelsForTarget(UUID targetUuid) {
        hiddenTargets.remove(targetUuid);
        for (Map.Entry<UUID, Map<UUID, TextDisplay>> detEntry : reveals.entrySet()) {
            TextDisplay d = detEntry.getValue().get(targetUuid);
            if (d == null || !d.isValid()) continue;
            Player detective = Bukkit.getPlayer(detEntry.getKey());
            if (detective != null && detective.isOnline()) {
                detective.showEntity(plugin, d);
            }
        }
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!gameManager.getPhase().isActive()) return;
        if (!(event.getRightClicked() instanceof Player target)) return;

        Player detective = event.getPlayer();
        PlayerRecord detRecord = gameManager.getRecord(detective.getUniqueId());
        if (detRecord == null || !detRecord.isAlive() || detRecord.getRole() != Role.DETECTIVE) return;

        ItemStack held = detective.getInventory().getItemInMainHand();
        if (!isDetectiveBook(held)) return;

        if (detective.getUniqueId().equals(target.getUniqueId())) return;

        // Always block reveals during meetings (do not consume reveal)
        if (gameManager.getPhase().isMeeting()) {
            detective.sendMessage(Component.text("Reveals are disabled during meetings. Try again afterward.", NamedTextColor.RED));
            return;
        }

        PlayerRecord targetRecord = gameManager.getRecord(target.getUniqueId());
        if (targetRecord == null || !targetRecord.isAlive()) {
            detective.sendMessage(Component.text("You can only reveal living players.", NamedTextColor.RED));
            return;
        }

        Map<UUID, TextDisplay> detMap = reveals.computeIfAbsent(detective.getUniqueId(), k -> new HashMap<>());
        if (detMap.containsKey(target.getUniqueId())) {
            detective.sendMessage(Component.text("You have already revealed " + targetRecord.getName()
                    + " (" + targetRecord.getRole().getDisplayName() + ").", NamedTextColor.YELLOW));
            return;
        }

        if (detRecord.getDetectiveRevealsLeft() <= 0) {
            detective.sendMessage(Component.text("You have no reveals available right now.", NamedTextColor.RED));
            return;
        }

        GameSettings settings = gameManager.getSettings();
        if (settings != null && settings.investigationEnabled()) {
            if (gameManager.getPhase() == GamePhase.GRACE) {
                detective.sendMessage(Component.text("Investigation is available after the grace period.", NamedTextColor.RED));
                return;
            }
            double dist = detective.getWorld().equals(target.getWorld())
                    ? detective.getLocation().distance(target.getLocation())
                    : Double.MAX_VALUE;
            if (dist > InvestigationRules.MAX_DISTANCE_BLOCKS) {
                detective.sendMessage(Component.text("Move within 10 blocks to investigate " + targetRecord.getName() + ".", NamedTextColor.RED));
                return;
            }
            if (!detective.hasLineOfSight(target)) {
                detective.sendMessage(Component.text("You need line of sight to investigate " + targetRecord.getName() + ".", NamedTextColor.RED));
                return;
            }
            InvestigationRules inv = investigations.computeIfAbsent(detective.getUniqueId(), k -> new InvestigationRules());
            inv.start(target.getUniqueId(), System.currentTimeMillis());
            detective.sendMessage(Component.text("Investigating " + targetRecord.getName()
                    + "... stay within 10 blocks with line of sight for 10s.", NamedTextColor.AQUA));
            return;
        }

        completeReveal(detective, detRecord, target, targetRecord, held);
    }

    private void completeReveal(Player detective, PlayerRecord detRecord,
                                Player target, PlayerRecord targetRecord, ItemStack book) {
        Map<UUID, TextDisplay> detMap = reveals.computeIfAbsent(detective.getUniqueId(), k -> new HashMap<>());
        if (detMap.containsKey(target.getUniqueId())) return;
        if (!detRecord.consumeDetectiveReveal()) {
            detective.sendMessage(Component.text("You have no reveals left.", NamedTextColor.RED));
            return;
        }
        TextDisplay display = spawnPrivateRoleDisplay(detective, target, targetRecord.getRole());
        detMap.put(target.getUniqueId(), display);
        if (book != null) {
            updateBookLore(book, detRecord.getDetectiveRevealsLeft());
        }
        detective.sendMessage(Component.text("Revealed ", NamedTextColor.AQUA)
                .append(Component.text(targetRecord.getName(), NamedTextColor.WHITE, TextDecoration.BOLD))
                .append(Component.text(" as ", NamedTextColor.AQUA))
                .append(roleComponent(targetRecord.getRole()))
                .append(Component.text(". (" + detRecord.getDetectiveRevealsLeft() + " reveal(s) left)", NamedTextColor.GRAY)));
    }

    private void startInvestigationTask() {
        stopInvestigationTask();
        investigationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            GamePhase phase = gameManager.getPhase();
            if (!phase.isActive()) return;
            long now = System.currentTimeMillis();

            for (Map.Entry<UUID, InvestigationRules> entry : new HashMap<>(investigations).entrySet()) {
                InvestigationRules inv = entry.getValue();
                if (!inv.isInvestigating()) continue;

                Player det = Bukkit.getPlayer(entry.getKey());
                PlayerRecord detRec = gameManager.getRecord(entry.getKey());
                if (det == null || !det.isOnline() || detRec == null || !detRec.isAlive()) {
                    inv.reset();
                    continue;
                }

                UUID targetUuid = inv.getTargetUuid();
                Player target = Bukkit.getPlayer(targetUuid);
                PlayerRecord targetRec = gameManager.getRecord(targetUuid);
                boolean targetValid = target != null && target.isOnline()
                        && targetRec != null && targetRec.isAlive()
                        && !hiddenTargets.contains(targetUuid)
                        && det.getWorld().equals(target.getWorld());
                double dist = targetValid ? det.getLocation().distance(target.getLocation()) : Double.MAX_VALUE;
                boolean los = targetValid && det.hasLineOfSight(target);

                InvestigationRules.TickStatus status = inv.evaluate(phase, targetValid, dist, los, now);
                switch (status) {
                    case IN_PROGRESS -> {
                        double remSec = Math.max(0.1, inv.getRemainingMs(now) / 1000.0);
                        det.sendActionBar(Component.text(
                                String.format(java.util.Locale.ROOT, "Investigating %s... %.1fs", targetRec.getName(), remSec),
                                NamedTextColor.AQUA
                        ));
                    }
                    case COMPLETE -> {
                        det.sendActionBar(Component.empty());
                        ItemStack book = findDetectiveBook(det);
                        completeReveal(det, detRec, target, targetRec, book);
                    }
                    case CANCELLED_RANGE -> {
                        det.sendActionBar(Component.empty());
                        det.sendMessage(Component.text("Investigation cancelled: target moved more than 10 blocks away. Reveal not used.", NamedTextColor.YELLOW));
                    }
                    case CANCELLED_LOS -> {
                        det.sendActionBar(Component.empty());
                        det.sendMessage(Component.text("Investigation cancelled: lost line of sight. Reveal not used.", NamedTextColor.YELLOW));
                    }
                    case CANCELLED_MEETING -> {
                        det.sendActionBar(Component.empty());
                        det.sendMessage(Component.text("Investigation cancelled: meeting started. Reveal not used.", NamedTextColor.YELLOW));
                    }
                    case CANCELLED_TARGET_INVALID -> {
                        det.sendActionBar(Component.empty());
                        det.sendMessage(Component.text("Investigation cancelled: target unavailable. Reveal not used.", NamedTextColor.YELLOW));
                    }
                    case NONE -> {}
                }
            }
        }, 5L, 5L);
    }

    private void stopInvestigationTask() {
        if (investigationTask != null) {
            investigationTask.cancel();
            investigationTask = null;
        }
    }

    private ItemStack findDetectiveBook(Player detective) {
        for (int i = 0; i < detective.getInventory().getSize(); i++) {
            ItemStack item = detective.getInventory().getItem(i);
            if (isDetectiveBook(item)) return item;
        }
        return null;
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        if (!gameManager.getPhase().isActive()) return;
        UUID playerUuid = event.getPlayer().getUniqueId();
        List<Map.Entry<UUID, TextDisplay>> affected = new ArrayList<>();
        for (Map.Entry<UUID, Map<UUID, TextDisplay>> detEntry : reveals.entrySet()) {
            TextDisplay d = detEntry.getValue().get(playerUuid);
            if (d != null && d.isValid()) {
                event.getPlayer().removePassenger(d);
                affected.add(Map.entry(detEntry.getKey(), d));
            }
        }
        if (affected.isEmpty()) return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player target = Bukkit.getPlayer(playerUuid);
            if (target == null || !target.isOnline() || !gameManager.isAliveParticipant(playerUuid)) return;
            boolean isHidden = hiddenTargets.contains(playerUuid);
            for (Map.Entry<UUID, TextDisplay> entry : affected) {
                TextDisplay d = entry.getValue();
                if (!d.isValid()) continue;
                d.teleport(target.getLocation().add(0, 2.0, 0));
                target.addPassenger(d);
                Player detective = Bukkit.getPlayer(entry.getKey());
                if (detective != null && detective.isOnline()) {
                    if (isHidden) {
                        detective.hideEntity(plugin, d);
                    } else {
                        detective.showEntity(plugin, d);
                    }
                }
            }
        }, 2L);
    }

    @Override
    public void onPlayerEliminated(PlayerRecord record) {
        UUID targetUuid = record.getUuid();
        hiddenTargets.remove(targetUuid);
        for (Map<UUID, TextDisplay> detMap : reveals.values()) {
            TextDisplay d = detMap.remove(targetUuid);
            if (d != null && d.isValid()) {
                d.remove();
            }
        }
    }

    @Override
    public void onPlayerJoined(Player player, boolean isSpectator) {
        UUID uuid = player.getUniqueId();
        Map<UUID, TextDisplay> own = reveals.get(uuid);
        if (own != null) {
            for (Map.Entry<UUID, TextDisplay> e : own.entrySet()) {
                TextDisplay d = e.getValue();
                if (d != null && d.isValid() && !hiddenTargets.contains(e.getKey())) {
                    player.showEntity(plugin, d);
                }
            }
        }
        if (gameManager.isAliveParticipant(uuid)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Player online = Bukkit.getPlayer(uuid);
                if (online == null || !online.isOnline() || !gameManager.isAliveParticipant(uuid)) return;
                boolean isHidden = hiddenTargets.contains(uuid);
                for (Map.Entry<UUID, Map<UUID, TextDisplay>> detEntry : reveals.entrySet()) {
                    TextDisplay d = detEntry.getValue().get(uuid);
                    if (d != null && d.isValid()) {
                        online.addPassenger(d);
                        Player det = Bukkit.getPlayer(detEntry.getKey());
                        if (det != null && det.isOnline()) {
                            if (isHidden) det.hideEntity(plugin, d);
                            else det.showEntity(plugin, d);
                        }
                    }
                }
            }, 5L);
        }
    }

    @Override
    public void onGameStarted() {
        investigations.clear();
        nextRevealEarnMs.clear();
        GameSettings settings = gameManager.getSettings();
        if (settings != null && settings.investigationEnabled()) {
            long firstEarn = System.currentTimeMillis() + InvestigationRules.EARN_INTERVAL_MS;
            for (PlayerRecord rec : gameManager.getLivingRecords()) {
                if (rec.getRole() == Role.DETECTIVE) {
                    nextRevealEarnMs.put(rec.getUuid(), firstEarn);
                }
            }
        }
        startInvestigationTask();
    }

    @Override
    public void onTick(long nowMs) {
        GameSettings settings = gameManager.getSettings();
        if (settings == null || !settings.investigationEnabled() || !gameManager.getPhase().isActive()) return;
        int maxReveals = settings.detectiveReveals();
        for (PlayerRecord rec : gameManager.getLivingRecords()) {
            if (rec.getRole() != Role.DETECTIVE) continue;
            long nextAt = nextRevealEarnMs.getOrDefault(rec.getUuid(), nowMs + InvestigationRules.EARN_INTERVAL_MS);
            if (nowMs >= nextAt) {
                nextRevealEarnMs.put(rec.getUuid(), nowMs + InvestigationRules.EARN_INTERVAL_MS);
                if (rec.grantDetectiveReveal(maxReveals)) {
                    Player det = Bukkit.getPlayer(rec.getUuid());
                    if (det != null && det.isOnline()) {
                        ItemStack book = findDetectiveBook(det);
                        if (book != null) updateBookLore(book, rec.getDetectiveRevealsLeft());
                        det.sendMessage(Component.text("You earned +1 Detective reveal! (" + rec.getDetectiveRevealsLeft()
                                + "/" + maxReveals + " available)", NamedTextColor.AQUA));
                    }
                }
            }
        }
    }

    @Override
    public void onMeetingStarted() {
        for (InvestigationRules inv : investigations.values()) {
            inv.reset();
        }
    }

    @Override
    public void onGameStopped() {
        stopInvestigationTask();
        investigations.clear();
        nextRevealEarnMs.clear();
        for (Map<UUID, TextDisplay> detMap : reveals.values()) {
            for (TextDisplay d : detMap.values()) {
                if (d != null && d.isValid()) {
                    d.remove();
                }
            }
        }
        reveals.clear();
        hiddenTargets.clear();
    }

    public void shutdown() {
        stopInvestigationTask();
    }

    private TextDisplay spawnPrivateRoleDisplay(Player detective, Player target, Role role) {
        TextDisplay display = target.getWorld().spawn(target.getLocation().add(0, 2.0, 0), TextDisplay.class, d -> {
            d.text(roleComponent(role));
            d.setVisibleByDefault(false);
            d.setSeeThrough(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setPersistent(false);
            d.setBackgroundColor(Color.fromARGB(160, 0, 0, 0));
            d.setTransformation(new Transformation(
                    new Vector3f(0f, 0.55f, 0f),
                    new AxisAngle4f(),
                    new Vector3f(1f, 1f, 1f),
                    new AxisAngle4f()
            ));
        });
        target.addPassenger(display);
        if (!hiddenTargets.contains(target.getUniqueId())) {
            detective.showEntity(plugin, display);
        }
        return display;
    }

    private void updateBookLore(ItemStack book, int remaining) {
        if (book.getItemMeta() instanceof BookMeta meta) {
            meta.lore(List.of(
                    Component.text("Right-click a living player to reveal their role.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Reveals remaining: " + remaining, NamedTextColor.YELLOW)
                            .decoration(TextDecoration.ITALIC, false)
            ));
            book.setItemMeta(meta);
        }
    }

    private Component roleComponent(Role role) {
        return switch (role) {
            case KILLER -> Component.text("KILLER", NamedTextColor.RED, TextDecoration.BOLD);
            case MAFIA_BOSS -> Component.text("MAFIA BOSS", NamedTextColor.DARK_RED, TextDecoration.BOLD);
            case SABOTEUR -> Component.text("Saboteur", NamedTextColor.GOLD, TextDecoration.BOLD);
            case SNEAKY_MURDERER -> Component.text("SNEAKY MURDERER", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD);
            case DETECTIVE -> Component.text("DETECTIVE", NamedTextColor.AQUA, TextDecoration.BOLD);
            case DOCTOR -> Component.text("DOCTOR", NamedTextColor.GREEN, TextDecoration.BOLD);
            case SCIENTIST -> Component.text("SCIENTIST", NamedTextColor.DARK_AQUA, TextDecoration.BOLD);
            case TRACKER -> Component.text("Tracker", NamedTextColor.LIGHT_PURPLE, TextDecoration.BOLD);
            case VIGILANTE -> Component.text("VIGILANTE", NamedTextColor.GOLD, TextDecoration.BOLD);
            case INNOCENT -> Component.text("INNOCENT", NamedTextColor.WHITE, TextDecoration.BOLD);
        };
    }
}
