package dev.riberii.mafia.ui;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.VoteTally;
import dev.riberii.mafia.game.GameHooks;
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
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Anonymous, changeable voting GUI. Auto-opens on VOTE phase and can be reopened with /vote.
 * Only final tallies are broadcast after voting closes.
 */
public final class VoteMenu implements CommandExecutor, Listener, GameHooks {

    private static final class VoteHolder implements InventoryHolder {
        @Override
        public @NotNull Inventory getInventory() { return null; }
    }

    private final GameManager gameManager;
    private final NamespacedKey voteTargetKey;

    public VoteMenu(JavaPlugin plugin, GameManager gameManager) {
        this.gameManager = gameManager;
        this.voteTargetKey = new NamespacedKey(plugin, "vote_target");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only an in-game player can use /vote.", NamedTextColor.RED));
            return true;
        }
        if (gameManager.getPhase() != GamePhase.VOTE) {
            player.sendMessage(Component.text("No meeting vote is currently active.", NamedTextColor.RED));
            return true;
        }
        if (!gameManager.isAliveParticipant(player.getUniqueId())) {
            player.sendMessage(Component.text("Only living players can vote.", NamedTextColor.RED));
            return true;
        }
        open(player);
        return true;
    }

    public void open(Player voter) {
        List<PlayerRecord> living = gameManager.getLivingRecords();
        // Ensure at least 1 extra slot at the end for Skip
        int needed = living.size() + 1;
        int size = Math.max(9, ((needed + 8) / 9) * 9);
        size = Math.min(54, size);

        boolean isPublic = gameManager.isPublicVoteMode();
        Inventory inv = Bukkit.createInventory(new VoteHolder(), size,
                Component.text(isPublic ? "Vote (Public)" : "Vote (Anonymous)", NamedTextColor.GOLD, TextDecoration.BOLD));

        Optional<UUID> currentChoice = gameManager.getVoteTally().getVote(voter.getUniqueId());

        int maxPlayers = size - 1;
        for (int i = 0; i < living.size() && i < maxPlayers; i++) {
            PlayerRecord r = living.get(i);
            boolean selected = currentChoice.isPresent() && currentChoice.get().equals(r.getUuid());
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(r.getUuid()));
                meta.displayName(Component.text(r.getName(), selected ? NamedTextColor.GREEN : NamedTextColor.WHITE)
                        .decoration(TextDecoration.ITALIC, false));
                meta.lore(List.of(Component.text(
                        selected ? "Your current vote" : "Click to vote",
                        selected ? NamedTextColor.GREEN : NamedTextColor.GRAY
                ).decoration(TextDecoration.ITALIC, false)));
                meta.setEnchantmentGlintOverride(selected);
                meta.getPersistentDataContainer().set(voteTargetKey, PersistentDataType.STRING, r.getUuid().toString());
                head.setItemMeta(meta);
            }
            inv.setItem(i, head);
        }

        boolean skipSelected = currentChoice.isPresent() && VoteTally.SKIP.equals(currentChoice.get());
        ItemStack skip = new ItemStack(Material.PAPER);
        ItemMeta skipMeta = skip.getItemMeta();
        skipMeta.displayName(Component.text("Skip Vote", skipSelected ? NamedTextColor.GREEN : NamedTextColor.YELLOW, TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        skipMeta.lore(List.of(Component.text(
                skipSelected ? "Your current vote" : "Click to skip this vote",
                skipSelected ? NamedTextColor.GREEN : NamedTextColor.GRAY
        ).decoration(TextDecoration.ITALIC, false)));
        skipMeta.setEnchantmentGlintOverride(skipSelected);
        skipMeta.getPersistentDataContainer().set(voteTargetKey, PersistentDataType.STRING, VoteTally.SKIP.toString());
        skip.setItemMeta(skipMeta);
        inv.setItem(size - 1, skip);

        voter.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof VoteHolder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player voter)) return;
        if (gameManager.getPhase() != GamePhase.VOTE || !gameManager.isAliveParticipant(voter.getUniqueId())) {
            voter.closeInventory();
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String uuidStr = clicked.getItemMeta().getPersistentDataContainer().get(voteTargetKey, PersistentDataType.STRING);
        if (uuidStr == null) return;

        UUID targetUuid;
        try {
            targetUuid = UUID.fromString(uuidStr);
        } catch (IllegalArgumentException e) {
            return;
        }

        if (VoteTally.SKIP.equals(targetUuid)) {
            gameManager.getVoteTally().castVote(voter.getUniqueId(), VoteTally.SKIP);
            voter.sendMessage(Component.text("You voted to skip. You can change your vote with /vote until time ends.", NamedTextColor.YELLOW));
        } else {
            PlayerRecord targetRec = gameManager.getRecord(targetUuid);
            if (targetRec == null || !targetRec.isAlive()) {
                voter.sendMessage(Component.text("That player is no longer alive.", NamedTextColor.RED));
                open(voter);
                return;
            }
            gameManager.getVoteTally().castVote(voter.getUniqueId(), targetUuid);
            voter.sendMessage(Component.text("You voted for " + targetRec.getName()
                    + ". You can change your vote with /vote until time ends.", NamedTextColor.GREEN));
        }
        // Re-render menu to update their private highlight
        open(voter);
    }

    @Override
    public void onPhaseChanged(GamePhase oldPhase, GamePhase newPhase) {
        if (newPhase == GamePhase.VOTE) {
            for (PlayerRecord rec : gameManager.getLivingRecords()) {
                Player p = Bukkit.getPlayer(rec.getUuid());
                if (p != null && p.isOnline()) {
                    open(p);
                }
            }
        }
    }

    @Override
    public void onVotePhaseEnded() {
        closeAllVoteMenus();
    }

    @Override
    public void onGameStopped() {
        closeAllVoteMenus();
    }

    private void closeAllVoteMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof VoteHolder) {
                player.closeInventory();
            }
        }
    }
}
