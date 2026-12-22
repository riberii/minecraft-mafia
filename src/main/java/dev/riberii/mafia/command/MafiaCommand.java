package dev.riberii.mafia.command;

import dev.riberii.mafia.config.PluginConfig;
import dev.riberii.mafia.config.PluginConfig.GraceBlockMode;
import dev.riberii.mafia.game.GameManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class MafiaCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of(
            "add", "remove", "list", "role", "cooldown", "countdown", "combattag",
            "grace", "shieldpop", "announce", "chat", "meeting", "border", "setspawn",
            "start", "skip", "stop"
    );

    private static final List<String> ROLES = List.of("killer", "detective", "doctor");

    private final PluginConfig config;
    private final GameManager gameManager;

    public MafiaCommand(PluginConfig config, GameManager gameManager) {
        this.config = config;
        this.gameManager = gameManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("mafia.admin")) {
            sender.sendMessage(Component.text("You do not have permission to use this command.", NamedTextColor.RED));
            return true;
        }
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "add" -> handleAdd(sender, args);
            case "remove" -> handleRemove(sender, args);
            case "list" -> handleList(sender);
            case "role" -> handleRole(sender, args);
            case "cooldown" -> handleCooldown(sender, args);
            case "countdown" -> handleCountdown(sender, args);
            case "combattag" -> handleCombatTag(sender, args);
            case "grace" -> handleGrace(sender, args);
            case "shieldpop" -> handleShieldPop(sender, args);
            case "announce" -> handleAnnounce(sender, args);
            case "chat" -> handleChat(sender, args);
            case "meeting" -> handleMeeting(sender, args);
            case "border" -> handleBorder(sender, args);
            case "setspawn" -> handleSetSpawn(sender);
            case "start" -> handleStart(sender, args);
            case "skip" -> {
                if (!gameManager.skipCurrentPhase()) {
                    sender.sendMessage(Component.text("Cannot skip in phase: " + gameManager.getPhase(), NamedTextColor.RED));
                } else {
                    sender.sendMessage(Component.text("Skipped to phase: " + gameManager.getPhase(), NamedTextColor.GREEN));
                }
            }
            case "stop" -> {
                if (!gameManager.getPhase().isActive()) {
                    sender.sendMessage(Component.text("No game is currently running.", NamedTextColor.RED));
                } else {
                    gameManager.stopGame("The game was stopped by a moderator.");
                }
            }
            default -> sendUsage(sender);
        }
        return true;
    }

    private void handleAdd(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia add <player>", NamedTextColor.RED));
            return;
        }
        String targetName = args[1];
        Player online = Bukkit.getPlayerExact(targetName);
        if (online != null) {
            boolean added = config.addPlayer(online.getUniqueId(), online.getName());
            sender.sendMessage(Component.text(
                    (added ? "Added " : "Updated ") + online.getName() + " in the player list (" + config.getPlayers().size() + " total).",
                    NamedTextColor.GREEN
            ));
            return;
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(targetName);
        if (offline != null && offline.getName() != null) {
            boolean added = config.addPlayer(offline.getUniqueId(), offline.getName());
            sender.sendMessage(Component.text(
                    (added ? "Added " : "Updated ") + offline.getName() + " in the player list (" + config.getPlayers().size() + " total).",
                    NamedTextColor.GREEN
            ));
            return;
        }
        sender.sendMessage(Component.text("Player '" + targetName + "' must be online or have joined before.", NamedTextColor.RED));
    }

    private void handleRemove(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia remove <player>", NamedTextColor.RED));
            return;
        }
        UUID uuid = config.findPlayerUuidByName(args[1]);
        if (uuid == null) {
            sender.sendMessage(Component.text("Player '" + args[1] + "' is not on the player list.", NamedTextColor.RED));
            return;
        }
        config.removePlayer(uuid);
        sender.sendMessage(Component.text("Removed " + args[1] + " from the player list (" + config.getPlayers().size() + " total).", NamedTextColor.GREEN));
    }

    private void handleList(CommandSender sender) {
        Map<UUID, String> players = config.getPlayers();
        sender.sendMessage(Component.text("=== Mafia Settings & Players ===", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Players (" + players.size() + "): "
                + (players.isEmpty() ? "(none)" : String.join(", ", players.values())), NamedTextColor.WHITE));
        sender.sendMessage(Component.text("Roles: killer=" + config.getKillerCount()
                + ", detective=" + config.getDetectiveCount()
                + ", doctor=" + config.getDoctorCount(), NamedTextColor.AQUA));
        sender.sendMessage(Component.text("Cooldown: " + config.getKillerCooldownMinutes() + " min"
                + " | Innocent countdown: " + config.getInnocentCountdownMinutes() + " min"
                + " | Combat tag: " + config.getCombatTagSeconds() + " s"
                + " | Grace: " + config.getGraceMinutes() + " min (" + config.getGraceBlockMode().name().toLowerCase(Locale.ROOT) + ")", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Meeting: every " + config.getMeetingIntervalMinutes() + " min"
                + " | Discussion: " + config.getDiscussionSeconds() + " s"
                + " | Vote: " + config.getVoteSeconds() + " s"
                + " | Meeting shield pop: " + (config.isMeetingShieldPopTeleport() ? "teleport" : "stay"), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Death announcements: " + (config.isAnnounceDeaths() ? "on" : "off")
                + " | Discussion text chat: " + (config.isDiscussionChatEnabled() ? "on" : "off"), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Border: " + config.getBorderStart() + " -> " + config.getBorderEnd()
                + " over " + config.getBorderShrinkMinutes() + " min"
                + " | Spawn: " + (config.hasCustomSpawn() ? "set" : "world default"), NamedTextColor.GRAY));
    }

    private void handleRole(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /mafia role <killer|detective|doctor> <count>", NamedTextColor.RED));
            return;
        }
        String role = args[1].toLowerCase(Locale.ROOT);
        Integer count = parseNonNegativeInt(args[2]);
        if (count == null) {
            sender.sendMessage(Component.text("Count must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        switch (role) {
            case "killer" -> config.setKillerCount(count);
            case "detective" -> config.setDetectiveCount(count);
            case "doctor" -> config.setDoctorCount(count);
            default -> {
                sender.sendMessage(Component.text("Unknown role. Use killer, detective, or doctor.", NamedTextColor.RED));
                return;
            }
        }
        sender.sendMessage(Component.text("Set " + role + " count to " + count + ".", NamedTextColor.GREEN));
    }

    private void handleCooldown(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia cooldown <minutes>", NamedTextColor.RED));
            return;
        }
        Integer minutes = parseNonNegativeInt(args[1]);
        if (minutes == null) {
            sender.sendMessage(Component.text("Minutes must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        config.setKillerCooldownMinutes(minutes);
        sender.sendMessage(Component.text("Set killer cooldown to " + minutes + " minute(s).", NamedTextColor.GREEN));
    }

    private void handleCountdown(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia countdown <minutes>", NamedTextColor.RED));
            return;
        }
        Integer minutes = parseNonNegativeInt(args[1]);
        if (minutes == null) {
            sender.sendMessage(Component.text("Minutes must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        config.setInnocentCountdownMinutes(minutes);
        sender.sendMessage(Component.text("Set innocent-vs-innocent countdown to " + minutes + " minute(s).", NamedTextColor.GREEN));
    }

    private void handleCombatTag(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia combattag <seconds>", NamedTextColor.RED));
            return;
        }
        Integer seconds = parseNonNegativeInt(args[1]);
        if (seconds == null) {
            sender.sendMessage(Component.text("Seconds must be a non-negative integer (0 disables).", NamedTextColor.RED));
            return;
        }
        config.setCombatTagSeconds(seconds);
        sender.sendMessage(Component.text("Set combat-log tag duration to " + seconds + " second(s).", NamedTextColor.GREEN));
    }

    private void handleGrace(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia grace <pvp|all>", NamedTextColor.RED));
            return;
        }
        GraceBlockMode mode = GraceBlockMode.parse(args[1]);
        if (mode == null) {
            sender.sendMessage(Component.text("Mode must be 'pvp' or 'all'.", NamedTextColor.RED));
            return;
        }
        config.setGraceBlockMode(mode);
        sender.sendMessage(Component.text("Grace period damage blocking set to: " + mode.name().toLowerCase(Locale.ROOT) + ".", NamedTextColor.GREEN));
    }

    private void handleShieldPop(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia shieldpop <teleport|stay>", NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "teleport" -> {
                config.setMeetingShieldPopTeleport(true);
                sender.sendMessage(Component.text("Countdown shield pops during meetings will teleport inside the border.", NamedTextColor.GREEN));
            }
            case "stay" -> {
                config.setMeetingShieldPopTeleport(false);
                sender.sendMessage(Component.text("Countdown shield pops during meetings will pop in place.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("Use 'teleport' or 'stay'.", NamedTextColor.RED));
        }
    }

    private void handleAnnounce(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia announce <on|off>", NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "on" -> {
                config.setAnnounceDeaths(true);
                sender.sendMessage(Component.text("Death announcements turned ON (shows killer/innocent).", NamedTextColor.GREEN));
            }
            case "off" -> {
                config.setAnnounceDeaths(false);
                sender.sendMessage(Component.text("Death announcements turned OFF.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("Use 'on' or 'off'.", NamedTextColor.RED));
        }
    }

    private void handleChat(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia chat <on|off>", NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "on" -> {
                config.setDiscussionChatEnabled(true);
                sender.sendMessage(Component.text("Living text chat turned ON for meeting discussion only.", NamedTextColor.GREEN));
            }
            case "off" -> {
                config.setDiscussionChatEnabled(false);
                sender.sendMessage(Component.text("Living text chat turned OFF at all times.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("Use 'on' or 'off'.", NamedTextColor.RED));
        }
    }

    private void handleMeeting(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia meeting <minutes|now>", NamedTextColor.RED));
            return;
        }
        if (args[1].equalsIgnoreCase("now")) {
            if (!gameManager.callMeetingNow()) {
                sender.sendMessage(Component.text("Can only call a meeting during grace or survival phase.", NamedTextColor.RED));
            }
            return;
        }
        Integer minutes = parseNonNegativeInt(args[1]);
        if (minutes == null || minutes < 1) {
            sender.sendMessage(Component.text("Meeting interval must be an integer >= 1 minute.", NamedTextColor.RED));
            return;
        }
        config.setMeetingIntervalMinutes(minutes);
        sender.sendMessage(Component.text("Set meeting interval to " + minutes + " minute(s).", NamedTextColor.GREEN));
    }

    private void handleBorder(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage(Component.text("Usage: /mafia border <start> <end> <minutes>", NamedTextColor.RED));
            return;
        }
        Double start = parsePositiveDouble(args[1]);
        Double end = parsePositiveDouble(args[2]);
        Integer minutes = parseNonNegativeInt(args[3]);
        if (start == null || end == null || minutes == null || start < 10 || end < 10 || minutes < 1) {
            sender.sendMessage(Component.text("Start/end must be >= 10 blocks and minutes >= 1.", NamedTextColor.RED));
            return;
        }
        config.setBorder(start, end, minutes);
        sender.sendMessage(Component.text("Border set: " + start + " -> " + end + " over " + minutes + " minute(s).", NamedTextColor.GREEN));
    }

    private void handleSetSpawn(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only an in-game player can run /mafia setspawn.", NamedTextColor.RED));
            return;
        }
        config.setSpawnLocation(player.getLocation());
        sender.sendMessage(Component.text("Saved spawn and meeting circle center to your location.", NamedTextColor.GREEN));
    }

    private void handleStart(CommandSender sender, String[] args) {
        boolean test = args.length >= 2 && args[1].equalsIgnoreCase("test");
        String error = gameManager.startGame(test);
        if (error != null) {
            sender.sendMessage(Component.text(error, NamedTextColor.RED));
        } else {
            sender.sendMessage(Component.text("Started Mafia game" + (test ? " (test mode)." : "."), NamedTextColor.GREEN));
        }
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage(Component.text("Usage: /mafia <add|remove|list|role|cooldown|countdown|combattag|grace|shieldpop|announce|chat|meeting|border|setspawn|start|skip|stop>", NamedTextColor.YELLOW));
    }

    private Integer parseNonNegativeInt(String raw) {
        try {
            int val = Integer.parseInt(raw);
            return val >= 0 ? val : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Double parsePositiveDouble(String raw) {
        try {
            double val = Double.parseDouble(raw);
            return Double.isFinite(val) && val > 0 ? val : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("mafia.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filterPrefix(SUBCOMMANDS, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            return switch (sub) {
                case "add" -> filterPrefix(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), args[1]);
                case "remove" -> filterPrefix(new ArrayList<>(config.getPlayers().values()), args[1]);
                case "role" -> filterPrefix(ROLES, args[1]);
                case "grace" -> filterPrefix(List.of("pvp", "all"), args[1]);
                case "shieldpop" -> filterPrefix(List.of("teleport", "stay"), args[1]);
                case "announce", "chat" -> filterPrefix(List.of("on", "off"), args[1]);
                case "meeting" -> filterPrefix(List.of("now", "30", "60"), args[1]);
                case "start" -> filterPrefix(List.of("test"), args[1]);
                default -> List.of();
            };
        }
        return List.of();
    }

    private List<String> filterPrefix(List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return options.stream()
                .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(lower))
                .toList();
    }
}
