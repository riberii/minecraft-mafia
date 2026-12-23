package dev.riberii.mafia.command;

import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.game.GameManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Allows dead players and spectators to teleport to a living player.
 * Living players cannot use it.
 */
public final class TpAliveCommand implements TabExecutor {

    private final GameManager gameManager;

    public TpAliveCommand(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only an in-game player can use /tpalive.", NamedTextColor.RED));
            return true;
        }
        if (!gameManager.getPhase().isActive()) {
            player.sendMessage(Component.text("No game is currently running.", NamedTextColor.RED));
            return true;
        }
        if (gameManager.isAliveParticipant(player.getUniqueId())) {
            player.sendMessage(Component.text("Living players cannot use /tpalive.", NamedTextColor.RED));
            return true;
        }
        if (args.length < 1) {
            player.sendMessage(Component.text("Usage: /tpalive <player>", NamedTextColor.RED));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || !target.isOnline() || !gameManager.isAliveParticipant(target.getUniqueId())) {
            player.sendMessage(Component.text("'" + args[0] + "' is not an online living player.", NamedTextColor.RED));
            return true;
        }
        player.teleport(target.getLocation());
        player.sendMessage(Component.text("Teleported to " + target.getName() + ".", NamedTextColor.GRAY));
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) {
            return List.of();
        }
        if (!gameManager.getPhase().isActive() || gameManager.isAliveParticipant(player.getUniqueId())) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return gameManager.getLivingRecords().stream()
                .map(PlayerRecord::getName)
                .filter(name -> Bukkit.getPlayerExact(name) != null)
                .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                .toList();
    }
}
