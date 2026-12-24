package dev.riberii.mafia.game;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Gives every player joining while no game is running a written handbook book explaining
 * the game using rough amounts (never exact values, and never mentioning the experimental role).
 * Provides /handbook so players can request it again.
 */
public final class HandbookManager implements CommandExecutor, Listener {

    private final GameManager gameManager;
    private final NamespacedKey handbookKey;

    private static final List<String> PAGES = List.of(
            "Minecraft Mafia\n\nWelcome to hardcore survival Mafia! Everyone plays normal survival: gather, craft, build, and fight inside a shrinking border.\n\nA few secret impostors hide among the group. Uncover them before they take over!",
            "Impostor Team\n\nImpostors hit a bit harder and usually have no kill cooldown. Each gets a Scatter Charge that launches nearby innocents outward (no damage).\n\n- Killer: standard impostor.\n- Mafia Boss: compass showing distance and pointing to an impostor (right-click to cycle).",
            "Impostor Team (cont.)\n\n- Saboteur: owns the one-time Lights Out ability that briefly blinds innocents.\n- Sneaky Murderer: cloak makes them fully invisible briefly, then goes on cooldown. Combat breaks invisibility!\n\nPublic death messages never reveal which type died.",
            "Innocent Team\n\n- Innocent: no special item. Survive and find the impostors.\n- Detective: notebook earns reveals over time. Stay close with line of sight for a few seconds to reveal a player's exact role.",
            "Innocent Team (cont.)\n\n- Doctor: gets a Protector stick (/shield) to secretly shield players. Protected players aren't told unless saved.\n- Scientist: Vital Signs clock (/vitals) showing only alive/dead.\n- Tracker: briefly tracks a living player's live location (warns them!).",
            "Combat & Drops\n\n- Short grace period at start with no damage.\n- Supply drops land periodically inside the border! Claim alone or with one ally for food and gear.\n- Innocent killing innocent triggers a countdown.\n- Logging out mid-fight kills you.",
            "Meetings & Voting\n\nEveryone living gathers on the spawn platform and cannot leave until the meeting ends. Role items cannot be used during meetings.\n- Use /vote to choose a player or Skip.\n- Votes are usually public after closing.\n- The top choice is struck by lightning.",
            "Endgame & Winning\n\nAfter the border finishes shrinking, a Final Hunt begins (no more meetings), then a Final Showdown on the platform. If time runs out, innocents win!\n\nSlot 6: Scatter Charge\nSlot 7: Compass/Cloak\nSlot 8: Role Handbook\nSlot 9: Role item/Lights Out"
    );

    public HandbookManager(JavaPlugin plugin, GameManager gameManager) {
        this.gameManager = gameManager;
        this.handbookKey = new NamespacedKey(plugin, "handbook_book");
    }

    public ItemStack createHandbook() {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        if (book.getItemMeta() instanceof BookMeta meta) {
            meta.setTitle("Mafia Handbook");
            meta.setAuthor("Server");
            meta.setPages(PAGES);
            meta.getPersistentDataContainer().set(handbookKey, PersistentDataType.BYTE, (byte) 1);
            book.setItemMeta(meta);
        }
        return book;
    }

    public boolean hasHandbook(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == Material.WRITTEN_BOOK && item.hasItemMeta()
                    && item.getItemMeta().getPersistentDataContainer().has(handbookKey, PersistentDataType.BYTE)) {
                return true;
            }
        }
        return false;
    }

    public void giveIfMissing(Player player) {
        if (player == null || !player.isOnline()) return;
        if (!hasHandbook(player)) {
            player.getInventory().addItem(createHandbook());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (gameManager.getPhase().isActive()) return;
        giveIfMissing(event.getPlayer());
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only an in-game player can use /handbook.", NamedTextColor.RED));
            return true;
        }
        if (gameManager.getPhase().isActive()) {
            player.sendMessage(Component.text("Cannot use /handbook while a game is running.", NamedTextColor.RED));
            return true;
        }
        player.getInventory().addItem(createHandbook());
        player.sendMessage(Component.text("You received the Mafia Handbook.", NamedTextColor.GREEN));
        return true;
    }
}
