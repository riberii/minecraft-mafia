package dev.riberii.mafia.game;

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
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Handles detective notebook reveals: private TextDisplay above the target's head
 * visible only to the revealing detective while the target remains alive.
 */
public final class RevealManager implements Listener, GameHooks {

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final NamespacedKey bookKey;

    // detectiveUuid -> (targetUuid -> TextDisplay)
    private final Map<UUID, Map<UUID, TextDisplay>> reveals = new HashMap<>();

    public RevealManager(JavaPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.bookKey = new NamespacedKey(plugin, "detective_book");
    }

    public NamespacedKey getBookKey() {
        return bookKey;
    }

    public boolean isDetectiveBook(ItemStack item) {
        if (item == null || item.getType() != Material.WRITABLE_BOOK) return false;
        if (!item.hasItemMeta()) return false;
        // Tagging is applied when GameManager gives the book; check PDC if present
        return item.getItemMeta().getPersistentDataContainer().has(bookKey, PersistentDataType.BYTE);
    }

    public void tagDetectiveBook(ItemStack book) {
        if (book == null || book.getType() != Material.WRITABLE_BOOK) return;
        if (book.getItemMeta() instanceof BookMeta meta) {
            meta.getPersistentDataContainer().set(bookKey, PersistentDataType.BYTE, (byte) 1);
            book.setItemMeta(meta);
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

        if (!detRecord.consumeDetectiveReveal()) {
            detective.sendMessage(Component.text("You have no reveals left.", NamedTextColor.RED));
            return;
        }

        // Create private display above target's head
        TextDisplay display = spawnPrivateRoleDisplay(detective, target, targetRecord.getRole());
        detMap.put(target.getUniqueId(), display);

        // Update remaining reveals lore on the book
        updateBookLore(held, detRecord.getDetectiveRevealsLeft());

        detective.sendMessage(Component.text("Revealed ", NamedTextColor.AQUA)
                .append(Component.text(targetRecord.getName(), NamedTextColor.WHITE, TextDecoration.BOLD))
                .append(Component.text(" as ", NamedTextColor.AQUA))
                .append(roleComponent(targetRecord.getRole()))
                .append(Component.text(". (" + detRecord.getDetectiveRevealsLeft() + " reveal(s) left)", NamedTextColor.GRAY)));
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        if (!gameManager.getPhase().isActive()) return;
        UUID playerUuid = event.getPlayer().getUniqueId();
        // Detach passengers cleanly before teleport, then re-attach 2 ticks later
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
            for (Map.Entry<UUID, TextDisplay> entry : affected) {
                TextDisplay d = entry.getValue();
                if (!d.isValid()) continue;
                d.teleport(target.getLocation().add(0, 2.0, 0));
                target.addPassenger(d);
                Player detective = Bukkit.getPlayer(entry.getKey());
                if (detective != null && detective.isOnline()) {
                    detective.showEntity(plugin, d);
                }
            }
        }, 2L);
    }

    @Override
    public void onPlayerEliminated(PlayerRecord record) {
        UUID targetUuid = record.getUuid();
        // Remove displays targeting the eliminated player (per v2: shown while alive)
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
        // If this player is a detective, re-show their revealed displays
        Map<UUID, TextDisplay> own = reveals.get(uuid);
        if (own != null) {
            for (Map.Entry<UUID, TextDisplay> e : own.entrySet()) {
                TextDisplay d = e.getValue();
                if (d != null && d.isValid()) {
                    player.showEntity(plugin, d);
                }
            }
        }
        // If this player is a revealed living target, re-mount displays after login settles
        if (gameManager.isAliveParticipant(uuid)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Player online = Bukkit.getPlayer(uuid);
                if (online == null || !online.isOnline() || !gameManager.isAliveParticipant(uuid)) return;
                for (Map.Entry<UUID, Map<UUID, TextDisplay>> detEntry : reveals.entrySet()) {
                    TextDisplay d = detEntry.getValue().get(uuid);
                    if (d != null && d.isValid()) {
                        online.addPassenger(d);
                        Player det = Bukkit.getPlayer(detEntry.getKey());
                        if (det != null && det.isOnline()) {
                            det.showEntity(plugin, d);
                        }
                    }
                }
            }, 5L);
        }
    }

    @Override
    public void onGameStopped() {
        for (Map<UUID, TextDisplay> detMap : reveals.values()) {
            for (TextDisplay d : detMap.values()) {
                if (d != null && d.isValid()) {
                    d.remove();
                }
            }
        }
        reveals.clear();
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
        detective.showEntity(plugin, display);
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
            case DETECTIVE -> Component.text("DETECTIVE", NamedTextColor.AQUA, TextDecoration.BOLD);
            case DOCTOR -> Component.text("DOCTOR", NamedTextColor.GREEN, TextDecoration.BOLD);
            case SCIENTIST -> Component.text("SCIENTIST", NamedTextColor.DARK_AQUA, TextDecoration.BOLD);
            case VIGILANTE -> Component.text("VIGILANTE", NamedTextColor.GOLD, TextDecoration.BOLD);
            case INNOCENT -> Component.text("INNOCENT", NamedTextColor.WHITE, TextDecoration.BOLD);
        };
    }
}
