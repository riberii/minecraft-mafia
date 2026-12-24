package dev.riberii.mafia.ui;

import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.Role;
import dev.riberii.mafia.game.GameHooks;
import dev.riberii.mafia.game.GameManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.util.Comparator;
import java.util.List;

/**
 * Among Us-style vital signs screen for the living SCIENTIST only.
 * Shows only alive/dead status — never roles, locations, or causes. Fits 30+ players.
 */
public final class VitalSignsMenu implements CommandExecutor, Listener, GameHooks {

    private static final class VitalsHolder implements InventoryHolder {
        @Override
        public @NotNull Inventory getInventory() { return null; }
    }

    private final GameManager gameManager;

    public VitalSignsMenu(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only an in-game player can use /vitals.", NamedTextColor.RED));
            return true;
        }
        openFor(player);
        return true;
    }

    public void openFor(Player player) {
        if (!gameManager.getPhase().isActive()) {
            player.sendMessage(Component.text("No game is currently running.", NamedTextColor.RED));
            return;
        }
        PlayerRecord rec = gameManager.getRecord(player.getUniqueId());
        if (rec == null || !rec.isAlive() || rec.getRole() != Role.SCIENTIST) {
            player.sendMessage(Component.text("Only a living scientist can use /vitals.", NamedTextColor.RED));
            return;
        }
        if (gameManager.getPhase().isMeeting()) {
            player.sendMessage(Component.text("Vital signs are disabled during meetings. Try again afterward.", NamedTextColor.RED));
            return;
        }
        open(player);
    }

    public void closeAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof VitalsHolder) {
                p.closeInventory();
            }
        }
    }

    @Override
    public void onMeetingStarted() {
        closeAll();
    }

    @Override
    public void onGameStopped() {
        closeAll();
    }

    private void open(Player scientist) {
        List<PlayerRecord> all = gameManager.getAllRecords().stream()
                .sorted(Comparator.comparing(PlayerRecord::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();

        int size = Math.max(9, ((all.size() + 8) / 9) * 9);
        size = Math.min(54, size);

        Inventory inv = Bukkit.createInventory(new VitalsHolder(), size,
                Component.text("Vital Signs", NamedTextColor.DARK_AQUA, TextDecoration.BOLD));

        for (int i = 0; i < all.size() && i < size; i++) {
            PlayerRecord r = all.get(i);
            ItemStack item;
            if (r.isAlive()) {
                item = new ItemStack(Material.PLAYER_HEAD);
                if (item.getItemMeta() instanceof SkullMeta meta) {
                    meta.setOwningPlayer(Bukkit.getOfflinePlayer(r.getUuid()));
                    meta.displayName(Component.text(r.getName(), NamedTextColor.GREEN)
                            .decoration(TextDecoration.ITALIC, false));
                    meta.lore(List.of(Component.text("ALIVE", NamedTextColor.GREEN, TextDecoration.BOLD)
                            .decoration(TextDecoration.ITALIC, false)));
                    item.setItemMeta(meta);
                }
            } else {
                item = new ItemStack(Material.SKELETON_SKULL);
                ItemMeta meta = item.getItemMeta();
                meta.displayName(Component.text(r.getName(), NamedTextColor.RED)
                        .decoration(TextDecoration.ITALIC, false));
                meta.lore(List.of(Component.text("DEAD", NamedTextColor.RED, TextDecoration.BOLD)
                        .decoration(TextDecoration.ITALIC, false)));
                item.setItemMeta(meta);
            }
            inv.setItem(i, item);
        }

        scientist.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof VitalsHolder) {
            event.setCancelled(true);
            if (gameManager.getPhase().isMeeting() && event.getWhoClicked() instanceof Player p) {
                p.closeInventory();
                p.sendMessage(Component.text("Vital signs are disabled during meetings. Try again afterward.", NamedTextColor.RED));
            }
        }
    }
}
