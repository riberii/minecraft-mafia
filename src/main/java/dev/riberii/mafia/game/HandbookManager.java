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
            "Impostor Team\n\nImpostors hit a bit harder and usually have no kill cooldown. They share a one-time Lights Out ability that briefly blinds innocents.\n\n- Killer: standard impostor.\n- Mafia Boss: has a compass showing distance and pointing to a living impostor (right-click to cycle targets).",
            "Impostor Team (cont.)\n\n- Sneaky Murderer: has a cloak that makes them completely invisible for a short while, then goes on cooldown. Fighting breaks invisibility instantly!\n\nPublic death messages never reveal which type died.",
            "Innocent Team\n\n- Innocent: no special item. Survive and find the impostors.\n- Detective: gets a notebook with a few reveals. Right-click a living player to see their exact role privately (outside meetings).",
            "Innocent Team (cont.)\n\n- Doctor: gets a Protector item (/shield) to secretly shield players. Protected players aren't told unless saved.\n- Scientist: gets a Vital Signs clock (/vitals) showing only who is alive or dead.\n- Tracker: pick a living player to see their live location briefly (warns them!).",
            "Combat & Death\n\n- There is a short grace period at the start with no damage.\n- If an innocent kills another innocent, they get a short countdown before dying.\n- Logging out mid-fight will kill you automatically.",
            "Meetings & Voting\n\nEveryone living gathers on the spawn platform and cannot leave until the meeting ends. Role items cannot be used during meetings.\n- Use /vote to choose a player or Skip.\n- Votes are usually public after closing.\n- The top choice is struck by lightning.",
            "Endgame & Winning\n\nWhen the border finishes shrinking, a short Final Hunt begins (no more meetings), followed by a Final Showdown on the platform. If time runs out, innocents win!\n\nSlot 7: Boss Compass / Cloak\nSlot 8: Role Handbook\nSlot 9: Role item / Lights Out"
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
