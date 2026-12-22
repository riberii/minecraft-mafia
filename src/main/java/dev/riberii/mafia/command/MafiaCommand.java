package dev.riberii.mafia.command;

import dev.riberii.mafia.config.PluginConfig;
import dev.riberii.mafia.config.PluginConfig.GraceBlockMode;
import dev.riberii.mafia.game.GameManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.SoundCategory;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class MafiaCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of(
            "add", "addall", "remove", "clearplayers", "list",
            "role", "reveals", "shields",
            "cooldown", "countdown", "combattag", "grace",
            "meeting", "discussion", "votetime", "testtimer",
            "shieldpop", "announce", "chat",
            "border", "circleradius", "sound",
            "setspawn", "clearspawn",
            "reload", "start", "skip", "stop"
    );

    private static final List<String> ROLES = List.of("killer", "detective", "doctor");
    private static final List<String> TEST_TIMERS = List.of("grace", "cooldown", "countdown", "meeting", "discussion", "vote");
    private static final List<String> SOUND_TARGETS = List.of("death", "shieldpop");
    private static final List<String> SOUND_FIELDS = List.of("sound", "volume", "pitch", "test");
    private static final List<String> BORDER_FIELDS = List.of("start", "end", "minutes");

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
            case "addall" -> handleAddAll(sender);
            case "remove" -> handleRemove(sender, args);
            case "clearplayers" -> handleClearPlayers(sender);
            case "list" -> handleList(sender, args);
            case "role" -> handleRole(sender, args);
            case "reveals" -> handleReveals(sender, args);
            case "shields" -> handleShields(sender, args);
            case "cooldown" -> handleCooldown(sender, args);
            case "countdown" -> handleCountdown(sender, args);
            case "combattag" -> handleCombatTag(sender, args);
            case "grace" -> handleGrace(sender, args);
            case "meeting" -> handleMeeting(sender, args);
            case "discussion" -> handleDiscussion(sender, args);
            case "votetime" -> handleVoteTime(sender, args);
            case "testtimer" -> handleTestTimer(sender, args);
            case "shieldpop" -> handleShieldPop(sender, args);
            case "announce" -> handleAnnounce(sender, args);
            case "chat" -> handleChat(sender, args);
            case "border" -> handleBorder(sender, args);
            case "circleradius" -> handleCircleRadius(sender, args);
            case "sound" -> handleSound(sender, args);
            case "setspawn" -> handleSetSpawn(sender);
            case "clearspawn" -> handleClearSpawn(sender);
            case "reload" -> handleReload(sender);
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

    private void handleAddAll(CommandSender sender) {
        Map<UUID, String> online = new LinkedHashMap<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            online.put(p.getUniqueId(), p.getName());
        }
        int added = config.addPlayers(online);
        sender.sendMessage(Component.text("Added " + added + " new online player(s) (" + config.getPlayers().size() + " total on list).", NamedTextColor.GREEN));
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

    private void handleClearPlayers(CommandSender sender) {
        int removed = config.clearPlayers();
        sender.sendMessage(Component.text("Cleared " + removed + " player(s) from the player list.", NamedTextColor.GREEN));
    }

    private void handleList(CommandSender sender, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("test")) {
            sender.sendMessage(Component.text("=== Mafia Test Timers (seconds) ===", NamedTextColor.GOLD));
            sender.sendMessage(Component.text("grace=" + config.getTestGraceSeconds()
                    + "s | cooldown=" + config.getTestKillerCooldownSeconds()
                    + "s | countdown=" + config.getTestInnocentCountdownSeconds() + "s", NamedTextColor.GRAY));
            sender.sendMessage(Component.text("meeting=" + config.getTestMeetingIntervalSeconds()
                    + "s | discussion=" + config.getTestDiscussionSeconds()
                    + "s | vote=" + config.getTestVoteSeconds() + "s", NamedTextColor.GRAY));
            return;
        }

        Map<UUID, String> players = config.getPlayers();
        sender.sendMessage(Component.text("=== Mafia Settings & Players ===", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Players (" + players.size() + "): "
                + (players.isEmpty() ? "(none)" : String.join(", ", players.values())), NamedTextColor.WHITE));
        sender.sendMessage(Component.text("Roles: killer=" + config.getKillerCount()
                + ", detective=" + config.getDetectiveCount()
                + ", doctor=" + config.getDoctorCount()
                + " | Reveals=" + config.getDetectiveReveals()
                + " | Shields=" + config.getDoctorShields(), NamedTextColor.AQUA));
        sender.sendMessage(Component.text("Grace: " + config.getGraceMinutes() + " min (" + config.getGraceBlockMode().name().toLowerCase(Locale.ROOT) + ")"
                + " | Cooldown: " + config.getKillerCooldownMinutes() + " min"
                + " | Countdown: " + config.getInnocentCountdownMinutes() + " min"
                + " | Combat tag: " + config.getCombatTagSeconds() + " s", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Meeting: every " + config.getMeetingIntervalMinutes() + " min"
                + " | Discussion: " + config.getDiscussionSeconds() + " s"
                + " | Vote: " + config.getVoteSeconds() + " s"
                + " | Circle radius: " + config.getMeetingCircleRadius(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Shield pop (meeting): " + (config.isMeetingShieldPopTeleport() ? "teleport" : "stay")
                + " | Announcements: " + (config.isAnnounceDeaths() ? "on" : "off")
                + " | Discussion chat: " + (config.isDiscussionChatEnabled() ? "on" : "off"), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Border: " + config.getBorderStart() + " -> " + config.getBorderEnd()
                + " over " + config.getBorderShrinkMinutes() + " min"
                + " | Spawn: " + formatSpawnSummary(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Sounds: death=" + config.getDeathSound()
                + " (vol=" + config.getDeathSoundVolume() + ", pitch=" + config.getDeathSoundPitch() + ")"
                + " | shieldpop=" + config.getShieldPopSound()
                + " (vol=" + config.getShieldPopSoundVolume() + ", pitch=" + config.getShieldPopSoundPitch() + ")", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Tip: /mafia list test shows test-mode timers.", NamedTextColor.DARK_GRAY));
    }

    private String formatSpawnSummary() {
        if (!config.hasCustomSpawn()) return "world default";
        Location loc = config.getSpawnLocation();
        if (loc == null || loc.getWorld() == null) return "set";
        return String.format(Locale.ROOT, "%s (%.1f, %.1f, %.1f)",
                loc.getWorld().getName(), loc.getX(), loc.getY(), loc.getZ());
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

    private void handleReveals(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia reveals <count>", NamedTextColor.RED));
            return;
        }
        Integer count = parseNonNegativeInt(args[1]);
        if (count == null) {
            sender.sendMessage(Component.text("Count must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        config.setDetectiveReveals(count);
        sender.sendMessage(Component.text("Set detective reveals per game to " + count + ".", NamedTextColor.GREEN));
    }

    private void handleShields(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia shields <count>", NamedTextColor.RED));
            return;
        }
        Integer count = parseNonNegativeInt(args[1]);
        if (count == null) {
            sender.sendMessage(Component.text("Count must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        config.setDoctorShields(count);
        sender.sendMessage(Component.text("Set doctor shields per game to " + count + ".", NamedTextColor.GREEN));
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
            sender.sendMessage(Component.text("Usage: /mafia grace <pvp|all|time <minutes>>", NamedTextColor.RED));
            return;
        }
        if (args[1].equalsIgnoreCase("time")) {
            if (args.length < 3) {
                sender.sendMessage(Component.text("Usage: /mafia grace time <minutes>", NamedTextColor.RED));
                return;
            }
            Integer minutes = parseNonNegativeInt(args[2]);
            if (minutes == null) {
                sender.sendMessage(Component.text("Minutes must be a non-negative integer (0 disables grace).", NamedTextColor.RED));
                return;
            }
            config.setGraceMinutes(minutes);
            sender.sendMessage(Component.text("Set grace period duration to " + minutes + " minute(s).", NamedTextColor.GREEN));
            return;
        }
        GraceBlockMode mode = GraceBlockMode.parse(args[1]);
        if (mode == null) {
            sender.sendMessage(Component.text("Use 'pvp', 'all', or 'time <minutes>'.", NamedTextColor.RED));
            return;
        }
        config.setGraceBlockMode(mode);
        sender.sendMessage(Component.text("Grace period damage blocking set to: " + mode.name().toLowerCase(Locale.ROOT) + ".", NamedTextColor.GREEN));
    }

    private void handleDiscussion(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia discussion <seconds>", NamedTextColor.RED));
            return;
        }
        Integer seconds = parseNonNegativeInt(args[1]);
        if (seconds == null || seconds < 5) {
            sender.sendMessage(Component.text("Discussion duration must be an integer >= 5 seconds.", NamedTextColor.RED));
            return;
        }
        config.setDiscussionSeconds(seconds);
        sender.sendMessage(Component.text("Set discussion duration to " + seconds + " second(s).", NamedTextColor.GREEN));
    }

    private void handleVoteTime(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia votetime <seconds>", NamedTextColor.RED));
            return;
        }
        Integer seconds = parseNonNegativeInt(args[1]);
        if (seconds == null || seconds < 5) {
            sender.sendMessage(Component.text("Vote duration must be an integer >= 5 seconds.", NamedTextColor.RED));
            return;
        }
        config.setVoteSeconds(seconds);
        sender.sendMessage(Component.text("Set voting duration to " + seconds + " second(s).", NamedTextColor.GREEN));
    }

    private void handleTestTimer(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /mafia testtimer <grace|cooldown|countdown|meeting|discussion|vote> <seconds>", NamedTextColor.RED));
            return;
        }
        String key = args[1].toLowerCase(Locale.ROOT);
        Integer seconds = parseNonNegativeInt(args[2]);
        if (seconds == null) {
            sender.sendMessage(Component.text("Seconds must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        switch (key) {
            case "grace" -> config.setTestGraceSeconds(seconds);
            case "cooldown" -> config.setTestKillerCooldownSeconds(seconds);
            case "countdown" -> config.setTestInnocentCountdownSeconds(seconds);
            case "meeting" -> {
                if (seconds < 5) {
                    sender.sendMessage(Component.text("Test meeting interval must be >= 5 seconds.", NamedTextColor.RED));
                    return;
                }
                config.setTestMeetingIntervalSeconds(seconds);
            }
            case "discussion" -> {
                if (seconds < 5) {
                    sender.sendMessage(Component.text("Test discussion duration must be >= 5 seconds.", NamedTextColor.RED));
                    return;
                }
                config.setTestDiscussionSeconds(seconds);
            }
            case "vote" -> {
                if (seconds < 5) {
                    sender.sendMessage(Component.text("Test vote duration must be >= 5 seconds.", NamedTextColor.RED));
                    return;
                }
                config.setTestVoteSeconds(seconds);
            }
            default -> {
                sender.sendMessage(Component.text("Unknown test timer. Use grace, cooldown, countdown, meeting, discussion, or vote.", NamedTextColor.RED));
                return;
            }
        }
        sender.sendMessage(Component.text("Set test timer '" + key + "' to " + seconds + " second(s).", NamedTextColor.GREEN));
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
        // Support single-field edit: /mafia border <start|end|minutes> <value>
        if (args.length == 3) {
            String field = args[1].toLowerCase(Locale.ROOT);
            switch (field) {
                case "start" -> {
                    Double val = parsePositiveDouble(args[2]);
                    if (val == null || val < 10) {
                        sender.sendMessage(Component.text("Border start must be >= 10 blocks.", NamedTextColor.RED));
                        return;
                    }
                    config.setBorderStart(val);
                    sender.sendMessage(Component.text("Set border start width to " + val + ".", NamedTextColor.GREEN));
                    return;
                }
                case "end" -> {
                    Double val = parsePositiveDouble(args[2]);
                    if (val == null || val < 10) {
                        sender.sendMessage(Component.text("Border end must be >= 10 blocks.", NamedTextColor.RED));
                        return;
                    }
                    config.setBorderEnd(val);
                    sender.sendMessage(Component.text("Set border end width to " + val + ".", NamedTextColor.GREEN));
                    return;
                }
                case "minutes" -> {
                    Integer mins = parseNonNegativeInt(args[2]);
                    if (mins == null || mins < 1) {
                        sender.sendMessage(Component.text("Border shrink minutes must be >= 1.", NamedTextColor.RED));
                        return;
                    }
                    config.setBorderShrinkMinutes(mins);
                    sender.sendMessage(Component.text("Set border shrink time to " + mins + " minute(s).", NamedTextColor.GREEN));
                    return;
                }
                default -> {}
            }
        }
        if (args.length < 4) {
            sender.sendMessage(Component.text("Usage: /mafia border <start> <end> <minutes>  OR  /mafia border <start|end|minutes> <value>", NamedTextColor.RED));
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

    private void handleCircleRadius(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia circleradius <blocks>", NamedTextColor.RED));
            return;
        }
        Double radius = parsePositiveDouble(args[1]);
        if (radius == null || radius < 1.0) {
            sender.sendMessage(Component.text("Radius must be a number >= 1.0 blocks.", NamedTextColor.RED));
            return;
        }
        config.setMeetingCircleRadius(radius);
        sender.sendMessage(Component.text("Set meeting circle radius to " + radius + " block(s).", NamedTextColor.GREEN));
    }

    private void handleSound(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /mafia sound <death|shieldpop> <sound|volume|pitch|test> [value]", NamedTextColor.RED));
            return;
        }
        String target = args[1].toLowerCase(Locale.ROOT);
        String field = args[2].toLowerCase(Locale.ROOT);
        boolean isDeath;
        if (target.equals("death")) {
            isDeath = true;
        } else if (target.equals("shieldpop")) {
            isDeath = false;
        } else {
            sender.sendMessage(Component.text("Use 'death' or 'shieldpop'.", NamedTextColor.RED));
            return;
        }

        if (field.equals("test")) {
            String key = isDeath ? config.getDeathSound() : config.getShieldPopSound();
            float vol = isDeath ? config.getDeathSoundVolume() : config.getShieldPopSoundVolume();
            float pitch = isDeath ? config.getDeathSoundPitch() : config.getShieldPopSoundPitch();
            if (sender instanceof Player p) {
                p.playSound(p.getLocation(), key, SoundCategory.MASTER, vol, pitch);
            }
            sender.sendMessage(Component.text("Previewed " + target + " sound: " + key + " (vol=" + vol + ", pitch=" + pitch + ").", NamedTextColor.GREEN));
            return;
        }

        if (args.length < 4) {
            sender.sendMessage(Component.text("Usage: /mafia sound " + target + " " + field + " <value>", NamedTextColor.RED));
            return;
        }

        switch (field) {
            case "sound" -> {
                String soundKey = args[3].toLowerCase(Locale.ROOT);
                if (isDeath) config.setDeathSound(soundKey); else config.setShieldPopSound(soundKey);
                sender.sendMessage(Component.text("Set " + target + " sound to '" + soundKey + "'.", NamedTextColor.GREEN));
            }
            case "volume" -> {
                Double vol = parseNonNegativeDouble(args[3]);
                if (vol == null) {
                    sender.sendMessage(Component.text("Volume must be a non-negative number (e.g. 1.0).", NamedTextColor.RED));
                    return;
                }
                if (isDeath) config.setDeathSoundVolume(vol); else config.setShieldPopSoundVolume(vol);
                sender.sendMessage(Component.text("Set " + target + " sound volume to " + vol + ".", NamedTextColor.GREEN));
            }
            case "pitch" -> {
                Double pitch = parsePositiveDouble(args[3]);
                if (pitch == null || pitch < 0.1 || pitch > 2.0) {
                    sender.sendMessage(Component.text("Pitch must be between 0.1 and 2.0.", NamedTextColor.RED));
                    return;
                }
                if (isDeath) config.setDeathSoundPitch(pitch); else config.setShieldPopSoundPitch(pitch);
                sender.sendMessage(Component.text("Set " + target + " sound pitch to " + pitch + ".", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("Use 'sound', 'volume', 'pitch', or 'test'.", NamedTextColor.RED));
        }
    }

    private void handleSetSpawn(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Only an in-game player can run /mafia setspawn.", NamedTextColor.RED));
            return;
        }
        config.setSpawnLocation(player.getLocation());
        sender.sendMessage(Component.text("Saved spawn and meeting circle center to your location.", NamedTextColor.GREEN));
    }

    private void handleClearSpawn(CommandSender sender) {
        config.clearSpawnLocation();
        sender.sendMessage(Component.text("Cleared custom spawn. Game will use the world default spawn.", NamedTextColor.GREEN));
    }

    private void handleReload(CommandSender sender) {
        config.reload();
        sender.sendMessage(Component.text("Reloaded config.yml from disk.", NamedTextColor.GREEN));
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
        sender.sendMessage(Component.text("Usage: /mafia <" + String.join("|", SUBCOMMANDS) + ">", NamedTextColor.YELLOW));
    }

    private Integer parseNonNegativeInt(String raw) {
        try {
            int val = Integer.parseInt(raw);
            return val >= 0 ? val : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Double parseNonNegativeDouble(String raw) {
        try {
            double val = Double.parseDouble(raw);
            return Double.isFinite(val) && val >= 0 ? val : null;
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
                case "list", "start" -> filterPrefix(List.of("test"), args[1]);
                case "role" -> filterPrefix(ROLES, args[1]);
                case "grace" -> filterPrefix(List.of("pvp", "all", "time"), args[1]);
                case "shieldpop" -> filterPrefix(List.of("teleport", "stay"), args[1]);
                case "announce", "chat" -> filterPrefix(List.of("on", "off"), args[1]);
                case "meeting" -> filterPrefix(List.of("now", "30", "60"), args[1]);
                case "testtimer" -> filterPrefix(TEST_TIMERS, args[1]);
                case "sound" -> filterPrefix(SOUND_TARGETS, args[1]);
                case "border" -> filterPrefix(BORDER_FIELDS, args[1]);
                default -> List.of();
            };
        }
        if (args.length == 3) {
            return switch (sub) {
                case "sound" -> filterPrefix(SOUND_FIELDS, args[2]);
                case "grace" -> args[1].equalsIgnoreCase("time") ? List.of("0", "5", "10") : List.of();
                case "testtimer" -> List.of("15", "20", "30", "60");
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
