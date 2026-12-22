package dev.riberii.mafia.ui;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.game.GameManager;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;
import java.util.Set;

/**
 * Enforces per-phase text chat rules, one-way spectator isolation, and private-message command blocking.
 */
public final class ChatGuard implements Listener {

    private static final Set<String> BLOCKED_COMMANDS = Set.of(
            "msg", "w", "tell", "whisper", "r", "reply",
            "me", "say", "tm", "teammsg"
    );

    private final GameManager gameManager;

    public ChatGuard(GameManager gameManager) {
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAsyncChat(AsyncChatEvent event) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) return;

        Player sender = event.getPlayer();
        boolean isSpectator = gameManager.isSpectator(sender.getUniqueId());

        if (isSpectator) {
            // Spectators can talk among themselves; living players NEVER read spectators
            event.viewers().removeIf(audience ->
                    audience instanceof Player p && gameManager.isAliveParticipant(p.getUniqueId()));
            event.renderer((source, sourceDisplayName, message, viewer) ->
                    Component.text("[Spectator] ", NamedTextColor.GRAY)
                            .append(sourceDisplayName.color(NamedTextColor.GRAY))
                            .append(Component.text(": ", NamedTextColor.DARK_GRAY))
                            .append(message.color(NamedTextColor.GRAY)));
            return;
        }

        // Living participant: text chat off at all times unless /mafia chat on (discussion only)
        boolean allowed = phase == GamePhase.DISCUSSION && gameManager.isDiscussionChatEnabled();
        if (!allowed) {
            event.setCancelled(true);
            sender.sendMessage(Component.text("Text chat is disabled.", NamedTextColor.RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        if (!gameManager.getPhase().isActive()) return;
        Player player = event.getPlayer();
        if (player.hasPermission("mafia.admin")) return;

        String raw = event.getMessage();
        if (!raw.startsWith("/")) return;
        String firstToken = raw.substring(1).split("\\s+")[0].toLowerCase(Locale.ROOT);
        int colon = firstToken.indexOf(':');
        String baseCmd = colon >= 0 ? firstToken.substring(colon + 1) : firstToken;

        if (BLOCKED_COMMANDS.contains(baseCmd)) {
            event.setCancelled(true);
            player.sendMessage(Component.text("Private messaging commands are disabled during a Mafia game.", NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onAdvancement(PlayerAdvancementDoneEvent event) {
        if (gameManager.getPhase().isActive()) {
            event.message(null);
        }
    }
}
