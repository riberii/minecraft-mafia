package dev.riberii.mafia.ui;

import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.VoteTally;
import dev.riberii.mafia.game.GameManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.jetbrains.annotations.NotNull;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Public vote results menu showing player heads listing who voted for whom.
 * Fits 30+ players (up to 54 slots).
 */
public final class VoteResultsMenu implements Listener {

    private static final class ResultsHolder implements InventoryHolder {
        @Override
        public @NotNull Inventory getInventory() { return null; }
    }

    private final GameManager gameManager;

    public VoteResultsMenu(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    public void openForAll(VoteTally.TallyResult result) {
        Map<UUID, UUID> votesByVoter = result.votesByVoter();
        List<Map.Entry<UUID, UUID>> entries = votesByVoter.entrySet().stream()
                .sorted(Comparator.comparing(e -> {
                    PlayerRecord rec = gameManager.getRecord(e.getKey());
                    return rec != null ? rec.getName() : "";
                }, String.CASE_INSENSITIVE_ORDER))
                .toList();

        int size = Math.max(9, ((entries.size() + 8) / 9) * 9);
        size = Math.min(54, size);

        Inventory inv = Bukkit.createInventory(new ResultsHolder(), size,
                Component.text("Vote Results (Public)", NamedTextColor.GOLD, TextDecoration.BOLD));

        for (int i = 0; i < entries.size() && i < size; i++) {
            UUID voterUuid = entries.get(i).getKey();
            UUID targetUuid = entries.get(i).getValue();
            PlayerRecord voter = gameManager.getRecord(voterUuid);
            String voterName = voter != null ? voter.getName() : "Unknown";

            String targetLabel;
            NamedTextColor targetColor;
            if (VoteTally.SKIP.equals(targetUuid)) {
                targetLabel = "→ Skip";
                targetColor = NamedTextColor.YELLOW;
            } else {
                PlayerRecord target = gameManager.getRecord(targetUuid);
                targetLabel = "→ " + (target != null ? target.getName() : "Unknown");
                targetColor = NamedTextColor.RED;
            }

            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            if (head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(voterUuid));
                meta.displayName(Component.text(voterName, NamedTextColor.WHITE)
                        .decoration(TextDecoration.ITALIC, false));
                meta.lore(List.of(Component.text(targetLabel, targetColor)
                        .decoration(TextDecoration.ITALIC, false)));
                head.setItemMeta(meta);
            }
            inv.setItem(i, head);
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            player.openInventory(inv);
        }
    }

    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof ResultsHolder) {
                player.closeInventory();
            }
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof ResultsHolder) {
            event.setCancelled(true);
        }
    }
}
