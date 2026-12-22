package dev.riberii.mafia.ui;

import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.Role;
import dev.riberii.mafia.core.ShieldRules;
import dev.riberii.mafia.game.GameManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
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
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class DoctorShieldMenu implements CommandExecutor, Listener {

    private static final class SelectTargetHolder implements InventoryHolder {
        @Override
        public @NotNull Inventory getInventory() { return null; }
    }

    private static final class MoveShieldHolder implements InventoryHolder {
        final UUID newTargetUuid;
        MoveShieldHolder(UUID newTargetUuid) { this.newTargetUuid = newTargetUuid; }
        @Override
        public @NotNull Inventory getInventory() { return null; }
    }

    private final GameManager gameManager;
    private final NamespacedKey targetKey;

    public DoctorShieldMenu(JavaPlugin plugin, GameManager gameManager) {
        this.gameManager = gameManager;
        this.targetKey = new NamespacedKey(plugin, "shield_target");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only an in-game player can use /shield.", NamedTextColor.RED));
            return true;
        }
        if (!isLivingDoctor(player)) {
            player.sendMessage(Component.text("Only a living doctor can use /shield.", NamedTextColor.RED));
            return true;
        }
        openSelectMenu(player);
        return true;
    }

    private void openSelectMenu(Player doctor) {
        ShieldRules shields = gameManager.getShields();
        int remaining = shields.getRemainingCharges(doctor.getUniqueId());
        if (remaining <= 0) {
            doctor.sendMessage(Component.text("You have no shields remaining.", NamedTextColor.RED));
            return;
        }

        List<PlayerRecord> candidates = gameManager.getLivingRecords().stream()
                .filter(r -> !r.getUuid().equals(doctor.getUniqueId()))
                .toList();

        int size = Math.max(9, ((candidates.size() + 8) / 9) * 9);
        size = Math.min(54, size);

        Inventory inv = Bukkit.createInventory(new SelectTargetHolder(), size,
                Component.text("Shield Player (" + remaining + " left)", NamedTextColor.DARK_GREEN, TextDecoration.BOLD));

        Set<UUID> ownActive = shields.getActiveTargets(doctor.getUniqueId());
        for (int i = 0; i < candidates.size() && i < size; i++) {
            PlayerRecord r = candidates.get(i);
            boolean mine = ownActive.contains(r.getUuid());
            ItemStack skull = makeHead(r, mine
                    ? List.of(Component.text("Currently shielded by you", NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false))
                    : List.of(Component.text("Click to place shield", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
            inv.setItem(i, skull);
        }

        doctor.openInventory(inv);
    }

    private void openMoveMenu(Player doctor, UUID newTargetUuid) {
        PlayerRecord newTarget = gameManager.getRecord(newTargetUuid);
        String newName = newTarget != null ? newTarget.getName() : "player";
        Set<UUID> ownActive = gameManager.getShields().getActiveTargets(doctor.getUniqueId());

        int size = Math.max(9, ((ownActive.size() + 8) / 9) * 9);
        Inventory inv = Bukkit.createInventory(new MoveShieldHolder(newTargetUuid), size,
                Component.text("Move shield to " + newName, NamedTextColor.DARK_AQUA, TextDecoration.BOLD));

        int slot = 0;
        for (UUID activeUuid : ownActive) {
            PlayerRecord r = gameManager.getRecord(activeUuid);
            if (r == null) continue;
            inv.setItem(slot++, makeHead(r, List.of(
                    Component.text("Click to move this shield (Esc cancels)", NamedTextColor.YELLOW)
                            .decoration(TextDecoration.ITALIC, false)
            )));
        }

        doctor.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player doctor)) return;
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof SelectTargetHolder) && !(holder instanceof MoveShieldHolder)) return;

        event.setCancelled(true);
        if (!isLivingDoctor(doctor)) {
            doctor.closeInventory();
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() != Material.PLAYER_HEAD || !clicked.hasItemMeta()) return;
        String uuidStr = clicked.getItemMeta().getPersistentDataContainer().get(targetKey, PersistentDataType.STRING);
        if (uuidStr == null) return;

        UUID clickedUuid;
        try {
            clickedUuid = UUID.fromString(uuidStr);
        } catch (IllegalArgumentException e) {
            return;
        }

        ShieldRules shields = gameManager.getShields();
        if (holder instanceof SelectTargetHolder) {
            PlayerRecord targetRec = gameManager.getRecord(clickedUuid);
            boolean targetAlive = targetRec != null && targetRec.isAlive();
            ShieldRules.PlaceResult res = shields.placeShield(doctor.getUniqueId(), clickedUuid, true, targetAlive);
            switch (res) {
                case PLACED -> {
                    doctor.closeInventory();
                    doctor.sendMessage(Component.text("You placed a shield on " + targetRec.getName() + ".", NamedTextColor.GREEN));
                    Player target = Bukkit.getPlayer(clickedUuid);
                    if (target != null && target.isOnline()) {
                        target.sendMessage(Component.text("A doctor has placed a protective shield on you.", NamedTextColor.AQUA));
                    }
                }
                case NEED_MOVE_CHOICE -> openMoveMenu(doctor, clickedUuid);
                case ALREADY_SHIELDED -> doctor.sendMessage(Component.text("That player cannot be shielded right now.", NamedTextColor.YELLOW));
                case SELF_NOT_ALLOWED -> doctor.sendMessage(Component.text("You cannot shield yourself.", NamedTextColor.RED));
                case NO_SHIELDS_LEFT -> {
                    doctor.closeInventory();
                    doctor.sendMessage(Component.text("You have no shields remaining.", NamedTextColor.RED));
                }
                default -> doctor.sendMessage(Component.text("Unable to place shield on that player.", NamedTextColor.RED));
            }
        } else if (holder instanceof MoveShieldHolder moveHolder) {
            PlayerRecord fromRec = gameManager.getRecord(clickedUuid);
            PlayerRecord toRec = gameManager.getRecord(moveHolder.newTargetUuid);
            boolean toAlive = toRec != null && toRec.isAlive();
            ShieldRules.PlaceResult res = shields.moveShield(doctor.getUniqueId(), clickedUuid, moveHolder.newTargetUuid, true, toAlive);
            doctor.closeInventory();
            if (res == ShieldRules.PlaceResult.PLACED && toRec != null) {
                doctor.sendMessage(Component.text("Moved shield from " + (fromRec != null ? fromRec.getName() : "player")
                        + " to " + toRec.getName() + ".", NamedTextColor.GREEN));
                Player oldTarget = Bukkit.getPlayer(clickedUuid);
                if (oldTarget != null && oldTarget.isOnline()) {
                    oldTarget.sendMessage(Component.text("Your protective shield has been moved away.", NamedTextColor.YELLOW));
                }
                Player newTarget = Bukkit.getPlayer(moveHolder.newTargetUuid);
                if (newTarget != null && newTarget.isOnline()) {
                    newTarget.sendMessage(Component.text("A doctor has placed a protective shield on you.", NamedTextColor.AQUA));
                }
            } else {
                doctor.sendMessage(Component.text("Could not move shield.", NamedTextColor.RED));
            }
        }
    }

    private ItemStack makeHead(PlayerRecord record, List<Component> lore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta meta) {
            meta.setOwningPlayer(Bukkit.getOfflinePlayer(record.getUuid()));
            meta.displayName(Component.text(record.getName(), NamedTextColor.WHITE)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, record.getUuid().toString());
            head.setItemMeta(meta);
        }
        return head;
    }

    private boolean isLivingDoctor(Player player) {
        if (!gameManager.getPhase().isActive()) return false;
        PlayerRecord rec = gameManager.getRecord(player.getUniqueId());
        return rec != null && rec.isAlive() && rec.getRole() == Role.DOCTOR;
    }
}
