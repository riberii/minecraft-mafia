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
            "Minecraft Mafia\n\nWelcome to hardcore survival Mafia! Everyone plays normal survival: gather, craft, build, and fight inside a shrinking border.\n\nA few secret killers hide among the group. Uncover them before they take over!",
            "Roles\n\n- Innocent: No special item. Survive and figure out who the killers are.\n\n- Killer: Works alone and doesn't know other killers. Can eliminate players with a cooldown of around 10 minutes between attacks.",
            "Special Roles\n\n- Detective: Gets a notebook with a couple of reveals. Right-click a living player with it to see their role privately.\n\n- Doctor: Gets a shield item (/shield) to secretly protect players. Protected players aren't told unless saved.",
            "Special Roles (cont.)\n\n- Scientist: Gets a vital signs clock (/vitals) showing only who is alive or dead — no roles, causes, or locations.\n\nKeep your role item safe in your last hotbar slot!",
            "Combat & Death\n\n- There is a short grace period at the start with no damage.\n\n- If an innocent kills another innocent, they get a countdown of a few minutes before dying.\n\n- Logging out mid-fight will kill you automatically.",
            "Meetings & Voting\n\nEvery so often, everyone living gathers at the spawn circle to discuss and vote.\n\n- Use /vote during voting to choose a player or Skip.\n- The top choice is eliminated by lightning.\n- Ties or Skip winning mean nobody dies.",
            "Chat, Voice & Spectating\n\n- Nametags and the tab list stay hidden.\n- Proximity voice works outside meetings; everyone can talk during meetings.\n- Spectators can talk together and watch living players using /tpalive <name>.",
            "Winning\n\n- Town wins when every killer is eliminated.\n\n- Killers win when they equal or outnumber everyone else.\n\nGood luck, and trust carefully!"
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
