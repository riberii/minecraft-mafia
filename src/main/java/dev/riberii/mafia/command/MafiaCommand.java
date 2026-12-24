package dev.riberii.mafia.command;

import dev.riberii.mafia.config.PluginConfig;
import dev.riberii.mafia.config.PluginConfig.GraceBlockMode;
import dev.riberii.mafia.config.PluginConfig.VoteMode;
import dev.riberii.mafia.core.AutoConfigTable;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.game.GameManager;
import dev.riberii.mafia.game.WorldGenManager;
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
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

public final class MafiaCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of(
            "add", "addall", "remove", "clearplayers", "list",
            "role", "feature", "reveals", "shields", "vigilantekills",
            "sneaky", "tracker", "scatter", "lightsout", "killerdamage",
            "cooldown", "countdown", "combattag", "combatlog",
            "meetingdc", "meetingfreeze", "grace",
            "meeting", "discussion", "votetime", "votemode", "votevoice",
            "finalhunt", "showdown", "testtimer",
            "shieldpop", "announce", "chat", "dimension",
            "border", "circleradius", "sound", "settings",
            "setspawn", "clearspawn", "eliminate", "revealroles", "newgen",
            "reload", "start", "skip", "stop"
    );

    private static final List<String> ROLES = List.of("killer", "boss", "saboteur", "sneaky", "detective", "doctor", "scientist", "tracker", "vigilante");
    private static final List<String> FEATURES = List.of("drops", "investigate", "scatter");
    private static final List<String> TEST_TIMERS = List.of("grace", "cooldown", "countdown", "meeting", "discussion", "vote", "finalhunt", "showdown");
    private static final List<String> SOUND_TARGETS = List.of("death", "shieldpop");
    private static final List<String> SOUND_FIELDS = List.of("sound", "volume", "pitch", "test");
    private static final List<String> BORDER_FIELDS = List.of("start", "end", "minutes");
    private static final List<String> DIMENSIONS = List.of("nether", "end");
    private static final List<String> AUTO_COUNTS = IntStream.rangeClosed(AutoConfigTable.MIN_AUTO_PLAYERS, AutoConfigTable.MAX_AUTO_PLAYERS)
            .mapToObj(Integer::toString).toList();

    private final PluginConfig config;
    private final GameManager gameManager;
    private final WorldGenManager worldGenManager;

    public MafiaCommand(PluginConfig config, GameManager gameManager, WorldGenManager worldGenManager) {
        this.config = config;
        this.gameManager = gameManager;
        this.worldGenManager = worldGenManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (sender instanceof Player player && gameManager.getPhase().isActive()
                && gameManager.isAliveParticipant(player.getUniqueId())) {
            sender.sendMessage(Component.text("You cannot use /mafia while alive in a game.", NamedTextColor.RED));
            return true;
        }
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
            case "feature" -> handleFeature(sender, args);
            case "reveals" -> handleReveals(sender, args);
            case "shields" -> handleShields(sender, args);
            case "vigilantekills" -> handleVigilanteKills(sender, args);
            case "sneaky" -> handleSneaky(sender, args);
            case "tracker" -> handleTracker(sender, args);
            case "scatter" -> handleScatter(sender, args);
            case "lightsout" -> handleLightsOut(sender, args);
            case "killerdamage" -> handleKillerDamage(sender, args);
            case "cooldown" -> handleCooldown(sender, args);
            case "countdown" -> handleCountdown(sender, args);
            case "combattag" -> handleCombatTag(sender, args);
            case "combatlog" -> handleToggle(sender, args, "combatlog", config::setCombatLogKills,
                    "Combat logging kills enabled.", "Combat logging kills disabled.");
            case "meetingdc" -> handleToggle(sender, args, "meetingdc", config::setMeetingDisconnectKills,
                    "Disconnecting during a meeting now kills the player.", "Disconnecting during a meeting no longer kills the player.");
            case "meetingfreeze" -> handleToggle(sender, args, "meetingfreeze", config::setMeetingFreezeEnabled,
                    "Living players are now CONFINED to the meeting platform.", "Meeting platform confinement disabled.");
            case "grace" -> handleGrace(sender, args);
            case "meeting" -> handleMeeting(sender, args);
            case "discussion" -> handleDiscussion(sender, args);
            case "votetime" -> handleVoteTime(sender, args);
            case "votemode" -> handleVoteMode(sender, args);
            case "votevoice" -> handleToggle(sender, args, "votevoice", config::setVoteVoiceEnabled,
                    "Living voice chat is ON during voting.", "Living voice chat is MUTED during voting.");
            case "finalhunt" -> handleFinalHunt(sender, args);
            case "showdown" -> handleShowdown(sender, args);
            case "testtimer" -> handleTestTimer(sender, args);
            case "shieldpop" -> handleShieldPop(sender, args);
            case "announce" -> handleToggle(sender, args, "announce", config::setAnnounceDeaths,
                    "Death announcements turned ON (shows killer/innocent).", "Death announcements turned OFF.");
            case "chat" -> handleToggle(sender, args, "chat", config::setDiscussionChatEnabled,
                    "Living text chat turned ON for meeting discussion only.", "Living text chat turned OFF at all times.");
            case "dimension" -> handleDimension(sender, args);
            case "border" -> handleBorder(sender, args);
            case "circleradius" -> handleCircleRadius(sender, args);
            case "sound" -> handleSound(sender, args);
            case "settings" -> handleSettings(sender, args);
            case "setspawn" -> handleSetSpawn(sender);
            case "clearspawn" -> handleClearSpawn(sender);
            case "eliminate" -> handleEliminate(sender, args);
            case "revealroles" -> handleRevealRoles(sender);
            case "newgen" -> worldGenManager.runNewGen(sender);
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

    private void handleRevealRoles(CommandSender sender) {
        if (sender instanceof Player player && !player.isOp()) {
            sender.sendMessage(Component.text("Only server operators can reveal all player roles.", NamedTextColor.RED));
            return;
        }
        gameManager.revealAllRoles(sender);
    }

    private void handleSettings(CommandSender sender, String[] args) {
        if (args.length < 3 || !args[1].equalsIgnoreCase("auto")) {
            sender.sendMessage(Component.text("Usage: /mafia settings auto <6-30>", NamedTextColor.RED));
            return;
        }
        if (gameManager.getPhase().isActive()) {
            sender.sendMessage(Component.text("Cannot load settings while a game is running.", NamedTextColor.RED));
            return;
        }
        Integer count = parseNonNegativeInt(args[2]);
        if (count == null || count < AutoConfigTable.MIN_AUTO_PLAYERS || count > AutoConfigTable.MAX_AUTO_PLAYERS) {
            sender.sendMessage(Component.text("Count must be an integer between " + AutoConfigTable.MIN_AUTO_PLAYERS
                    + " and " + AutoConfigTable.MAX_AUTO_PLAYERS + ".", NamedTextColor.RED));
            return;
        }
        Optional<AutoConfigTable.Row> loadedOpt = config.loadAutoRowIntoManual(count);
        if (loadedOpt.isEmpty()) {
            sender.sendMessage(Component.text("No auto-table entry found for " + count + " players.", NamedTextColor.RED));
            return;
        }
        AutoConfigTable.Row r = loadedOpt.get();
        sender.sendMessage(Component.text("=== Loaded Auto Row (" + count + ") into Manual Settings ===", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Impostors: " + r.impostors()
                + " (Normal=" + r.normalKillers() + ", Boss=" + r.boss() + ", Sab=" + r.saboteur() + ", Sneaky=" + r.sneaky() + ")"
                + " | Det=" + r.detectives() + ", Doc=" + r.doctors() + ", Sci=" + r.scientists()
                + ", Trk=" + r.trackers() + ", Vig=" + r.vigilantes(), NamedTextColor.AQUA));
        sender.sendMessage(Component.text("Abilities: reveals=" + r.reveals()
                + ", shields=" + r.shields()
                + ", lightsout=" + AutoConfigTable.SHARED_LIGHTS_OUT_SECONDS + "s (Saboteur)"
                + ", sneaky=" + AutoConfigTable.SHARED_SNEAKY_DURATION_SECONDS + "s/" + AutoConfigTable.SHARED_SNEAKY_COOLDOWN_SECONDS + "s"
                + ", tracker=" + AutoConfigTable.SHARED_TRACKER_DURATION_SECONDS + "s/" + AutoConfigTable.SHARED_TRACKER_COOLDOWN_SECONDS + "s"
                + ", scatter=" + AutoConfigTable.SHARED_SCATTER_COOLDOWN_SECONDS + "s/30s"
                + ", dmg=" + AutoConfigTable.SHARED_KILLER_DAMAGE_MULTIPLIER + "x", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Border: " + (int) r.borderStart() + " -> " + (int) r.borderEnd()
                + " over " + r.borderShrinkMinutes() + "m"
                + " | Grace=" + r.graceMinutes() + "m"
                + " | Cooldown=No cooldown"
                + " | Countdown=" + AutoConfigTable.SHARED_INNOCENT_COUNTDOWN_MINUTES + "m", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Meeting: every " + r.meetingIntervalMinutes() + "m"
                + ", discuss=" + r.discussionSeconds() + "s, vote=" + r.voteSeconds() + "s"
                + " | FinalHunt=" + AutoConfigTable.SHARED_FINAL_HUNT_MINUTES + "m"
                + ", Showdown=" + AutoConfigTable.SHARED_SHOWDOWN_SECONDS + "s", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Saved to config.yml. Use /mafia start to play with these settings (or tweak any value first).", NamedTextColor.GREEN));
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
        config.clearPlayers();
        Map<UUID, String> online = new LinkedHashMap<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            online.put(p.getUniqueId(), p.getName());
        }
        config.addPlayers(online);
        sender.sendMessage(Component.text("Cleared list and added " + online.size() + " online player(s).", NamedTextColor.GREEN));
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
                    + "s | cooldown=" + (config.getTestKillerCooldownSeconds() <= 0 ? "No cooldown" : config.getTestKillerCooldownSeconds() + "s")
                    + " | countdown=" + config.getTestInnocentCountdownSeconds() + "s", NamedTextColor.GRAY));
            sender.sendMessage(Component.text("meeting=" + config.getTestMeetingIntervalSeconds()
                    + "s | discussion=" + config.getTestDiscussionSeconds()
                    + "s | vote=" + config.getTestVoteSeconds()
                    + "s | finalhunt=" + config.getTestFinalHuntSeconds()
                    + "s | showdown=" + config.getTestShowdownSeconds() + "s", NamedTextColor.GRAY));
            return;
        }

        Map<UUID, String> players = config.getPlayers();
        int totalKillers = config.getKillerCount();
        int boss = config.getBossCount();
        int saboteur = config.getSaboteurCount();
        int sneaky = config.getSneakyCount();
        int normal = Math.max(0, totalKillers - boss - saboteur - sneaky);
        sender.sendMessage(Component.text("=== Mafia Settings & Players ===", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Players (" + players.size() + "): "
                + (players.isEmpty() ? "(none)" : String.join(", ", players.values())), NamedTextColor.WHITE));
        sender.sendMessage(Component.text("Impostors: " + totalKillers
                + " (Normal=" + normal + ", Boss=" + boss + ", Sab=" + saboteur + ", Sneaky=" + sneaky + ")"
                + " | Det=" + config.getDetectiveCount()
                + ", Doc=" + config.getDoctorCount()
                + ", Sci=" + config.getScientistCount()
                + ", Trk=" + config.getTrackerCount()
                + ", Vig=" + config.getVigilanteCount(), NamedTextColor.AQUA));
        sender.sendMessage(Component.text("Abilities: reveals=" + config.getDetectiveReveals()
                + ", shields=" + config.getDoctorShields()
                + ", vigilantekills=" + config.getVigilanteKills()
                + ", sneaky=" + config.getSneakyDurationSeconds() + "s/" + config.getSneakyCooldownSeconds() + "s"
                + ", tracker=" + config.getTrackerDurationSeconds() + "s/" + config.getTrackerCooldownSeconds() + "s"
                + ", scatter=" + config.getScatterCooldownSeconds() + "s/30s"
                + ", lightsout=" + config.getLightsOutSeconds() + "s (Saboteur)"
                + ", killerdmg=" + String.format(Locale.ROOT, "%.2fx", config.getKillerDamageMultiplier()), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Features: drops=" + onOff(config.isDropsEnabled())
                + " | investigate=" + onOff(config.isInvestigateEnabled())
                + " | scatter=" + onOff(config.isScatterEnabled()), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Grace: " + config.getGraceMinutes() + "m (" + config.getGraceBlockMode().name().toLowerCase(Locale.ROOT) + ")"
                + " | Cooldown: " + (config.getKillerCooldownMinutes() <= 0 ? "No cooldown" : config.getKillerCooldownMinutes() + "m")
                + " | Countdown: " + config.getInnocentCountdownMinutes() + "m"
                + " | Combat tag: " + config.getCombatTagSeconds() + "s (kill=" + onOff(config.isCombatLogKills()) + ")", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Meeting: every " + config.getMeetingIntervalMinutes() + "m"
                + " | Discussion: " + config.getDiscussionSeconds() + "s"
                + " | Vote: " + config.getVoteSeconds() + "s (" + config.getVoteMode().name().toLowerCase(Locale.ROOT) + ")"
                + " | Vote voice: " + onOff(config.isVoteVoiceEnabled()), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Endgame: Final Hunt=" + config.getFinalHuntMinutes() + "m"
                + " | Showdown=" + config.getShowdownSeconds() + "s"
                + " | Meet freeze: " + onOff(config.isMeetingFreezeEnabled())
                + " | Meet DC kills: " + onOff(config.isMeetingDisconnectKills())
                + " | Shield pop: " + (config.isMeetingShieldPopTeleport() ? "teleport" : "stay"), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Announce: " + onOff(config.isAnnounceDeaths())
                + " | Chat: " + onOff(config.isDiscussionChatEnabled())
                + " | Dimensions: nether=" + onOff(config.isNetherEnabled())
                + ", end=" + onOff(config.isEndEnabled())
                + " | Border: " + (int) config.getBorderStart() + " -> " + (int) config.getBorderEnd() + " (" + config.getBorderShrinkMinutes() + "m)"
                + " | Radius: " + config.getMeetingCircleRadius(), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Spawn: " + formatSpawnSummary()
                + " | Sounds: death=" + config.getDeathSound() + " (" + config.getDeathSoundVolume() + "/" + config.getDeathSoundPitch() + ")"
                + ", shieldpop=" + config.getShieldPopSound() + " (" + config.getShieldPopSoundVolume() + "/" + config.getShieldPopSoundPitch() + ")", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Note: Role items are always blocked during meetings. Tip: /mafia list test | /mafia settings auto <6-30>", NamedTextColor.DARK_GRAY));
    }

    private String onOff(boolean b) {
        return b ? "on" : "off";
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
            sender.sendMessage(Component.text("Usage: /mafia role <killer|boss|saboteur|sneaky|detective|doctor|scientist|tracker|vigilante> <count>", NamedTextColor.RED));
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
            case "boss" -> {
                if (count > 1) {
                    sender.sendMessage(Component.text("Mafia Boss count must be 0 or 1.", NamedTextColor.RED));
                    return;
                }
                config.setBossCount(count);
            }
            case "saboteur" -> {
                if (count > 1) {
                    sender.sendMessage(Component.text("Saboteur count must be 0 or 1.", NamedTextColor.RED));
                    return;
                }
                config.setSaboteurCount(count);
            }
            case "sneaky" -> config.setSneakyCount(count);
            case "detective" -> config.setDetectiveCount(count);
            case "doctor" -> config.setDoctorCount(count);
            case "scientist" -> config.setScientistCount(count);
            case "tracker" -> config.setTrackerCount(count);
            case "vigilante" -> config.setVigilanteCount(count);
            default -> {
                sender.sendMessage(Component.text("Unknown role. Use killer, boss, saboteur, sneaky, detective, doctor, scientist, tracker, or vigilante.", NamedTextColor.RED));
                return;
            }
        }
        sender.sendMessage(Component.text("Set " + role + " count to " + count + ".", NamedTextColor.GREEN));
    }

    private void handleFeature(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /mafia feature <drops|investigate|scatter> <on|off>", NamedTextColor.RED));
            return;
        }
        String feat = args[1].toLowerCase(Locale.ROOT);
        boolean enabled;
        if (args[2].equalsIgnoreCase("on")) enabled = true;
        else if (args[2].equalsIgnoreCase("off")) enabled = false;
        else {
            sender.sendMessage(Component.text("Use 'on' or 'off'.", NamedTextColor.RED));
            return;
        }
        switch (feat) {
            case "drops" -> config.setDropsEnabled(enabled);
            case "investigate" -> config.setInvestigateEnabled(enabled);
            case "scatter" -> config.setScatterEnabled(enabled);
            default -> {
                sender.sendMessage(Component.text("Unknown feature. Use drops, investigate, or scatter.", NamedTextColor.RED));
                return;
            }
        }
        sender.sendMessage(Component.text("Feature '" + feat + "' turned " + (enabled ? "ON" : "OFF") + ".", NamedTextColor.GREEN));
    }

    private void handleScatter(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia scatter <cooldown seconds>", NamedTextColor.RED));
            return;
        }
        Integer seconds = parseNonNegativeInt(args[1]);
        if (seconds == null) {
            sender.sendMessage(Component.text("Seconds must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        config.setScatterCooldownSeconds(seconds);
        sender.sendMessage(Component.text("Set Scatter Charge personal cooldown to " + seconds + "s (team cooldown remains 30s).", NamedTextColor.GREEN));
    }

    private void handleSneaky(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /mafia sneaky <duration|cooldown> <seconds>", NamedTextColor.RED));
            return;
        }
        Integer seconds = parseNonNegativeInt(args[2]);
        if (seconds == null) {
            sender.sendMessage(Component.text("Seconds must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "duration" -> {
                if (seconds < 1) {
                    sender.sendMessage(Component.text("Duration must be >= 1 second.", NamedTextColor.RED));
                    return;
                }
                config.setSneakyDurationSeconds(seconds);
                sender.sendMessage(Component.text("Set Sneaky invisibility duration to " + seconds + "s.", NamedTextColor.GREEN));
            }
            case "cooldown" -> {
                config.setSneakyCooldownSeconds(seconds);
                sender.sendMessage(Component.text("Set Sneaky invisibility cooldown to " + seconds + "s.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("Use 'duration' or 'cooldown'.", NamedTextColor.RED));
        }
    }

    private void handleTracker(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /mafia tracker <duration|cooldown> <seconds>", NamedTextColor.RED));
            return;
        }
        Integer seconds = parseNonNegativeInt(args[2]);
        if (seconds == null) {
            sender.sendMessage(Component.text("Seconds must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "duration" -> {
                if (seconds < 1) {
                    sender.sendMessage(Component.text("Duration must be >= 1 second.", NamedTextColor.RED));
                    return;
                }
                config.setTrackerDurationSeconds(seconds);
                sender.sendMessage(Component.text("Set Tracker duration to " + seconds + "s.", NamedTextColor.GREEN));
            }
            case "cooldown" -> {
                config.setTrackerCooldownSeconds(seconds);
                sender.sendMessage(Component.text("Set Tracker cooldown to " + seconds + "s.", NamedTextColor.GREEN));
            }
            default -> sender.sendMessage(Component.text("Use 'duration' or 'cooldown'.", NamedTextColor.RED));
        }
    }

    private void handleLightsOut(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia lightsout <seconds>", NamedTextColor.RED));
            return;
        }
        Integer seconds = parseNonNegativeInt(args[1]);
        if (seconds == null) {
            sender.sendMessage(Component.text("Seconds must be a non-negative integer (0 disables).", NamedTextColor.RED));
            return;
        }
        config.setLightsOutSeconds(seconds);
        sender.sendMessage(Component.text(seconds == 0
                ? "Lights Out disabled."
                : "Set Lights Out blindness duration to " + seconds + "s.", NamedTextColor.GREEN));
    }

    private void handleKillerDamage(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia killerdamage <1.0-2.0>", NamedTextColor.RED));
            return;
        }
        Double mult = parsePositiveDouble(args[1]);
        if (mult == null || mult < 1.0 || mult > 2.0) {
            sender.sendMessage(Component.text("Multiplier must be a number between 1.0 and 2.0.", NamedTextColor.RED));
            return;
        }
        config.setKillerDamageMultiplier(mult);
        sender.sendMessage(Component.text(String.format(Locale.ROOT, "Set impostor damage multiplier to %.2fx.", mult), NamedTextColor.GREEN));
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

    private void handleVigilanteKills(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia vigilantekills <count>", NamedTextColor.RED));
            return;
        }
        Integer count = parseNonNegativeInt(args[1]);
        if (count == null) {
            sender.sendMessage(Component.text("Count must be a non-negative integer.", NamedTextColor.RED));
            return;
        }
        config.setVigilanteKills(count);
        sender.sendMessage(Component.text("Set vigilante free innocent kills to " + count + ".", NamedTextColor.GREEN));
    }

    private void handleCooldown(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia cooldown <minutes>", NamedTextColor.RED));
            return;
        }
        Integer minutes = parseNonNegativeInt(args[1]);
        if (minutes == null) {
            sender.sendMessage(Component.text("Minutes must be a non-negative integer (0 = no cooldown).", NamedTextColor.RED));
            return;
        }
        config.setKillerCooldownMinutes(minutes);
        sender.sendMessage(Component.text(minutes == 0
                ? "Killer cooldown disabled (No cooldown)."
                : "Set killer cooldown to " + minutes + " minute(s).", NamedTextColor.GREEN));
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

    private void handleFinalHunt(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia finalhunt <minutes>", NamedTextColor.RED));
            return;
        }
        Integer minutes = parseNonNegativeInt(args[1]);
        if (minutes == null || minutes < 1) {
            sender.sendMessage(Component.text("Final Hunt duration must be an integer >= 1 minute.", NamedTextColor.RED));
            return;
        }
        config.setFinalHuntMinutes(minutes);
        sender.sendMessage(Component.text("Set Final Hunt duration to " + minutes + " minute(s).", NamedTextColor.GREEN));
    }

    private void handleShowdown(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia showdown <seconds>", NamedTextColor.RED));
            return;
        }
        Integer seconds = parseNonNegativeInt(args[1]);
        if (seconds == null || seconds < 10) {
            sender.sendMessage(Component.text("Showdown duration must be an integer >= 10 seconds.", NamedTextColor.RED));
            return;
        }
        config.setShowdownSeconds(seconds);
        sender.sendMessage(Component.text("Set Final Showdown duration to " + seconds + " second(s).", NamedTextColor.GREEN));
    }

    private void handleToggle(CommandSender sender, String[] args, String name,
                              java.util.function.Consumer<Boolean> setter, String onMsg, String offMsg) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia " + name + " <on|off>", NamedTextColor.RED));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "on" -> { setter.accept(true); sender.sendMessage(Component.text(onMsg, NamedTextColor.GREEN)); }
            case "off" -> { setter.accept(false); sender.sendMessage(Component.text(offMsg, NamedTextColor.GREEN)); }
            default -> sender.sendMessage(Component.text("Use 'on' or 'off'.", NamedTextColor.RED));
        }
    }

    private void handleVoteMode(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia votemode <public|anonymous>", NamedTextColor.RED));
            return;
        }
        VoteMode mode = VoteMode.parse(args[1]);
        if (mode == null) {
            sender.sendMessage(Component.text("Use 'public' or 'anonymous'.", NamedTextColor.RED));
            return;
        }
        config.setVoteMode(mode);
        sender.sendMessage(Component.text("Vote mode set to: " + mode.name().toLowerCase(Locale.ROOT) + ".", NamedTextColor.GREEN));
    }

    private void handleDimension(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Component.text("Usage: /mafia dimension <nether|end> <on|off>", NamedTextColor.RED));
            return;
        }
        String dim = args[1].toLowerCase(Locale.ROOT);
        boolean enabled;
        if (args[2].equalsIgnoreCase("on")) enabled = true;
        else if (args[2].equalsIgnoreCase("off")) enabled = false;
        else {
            sender.sendMessage(Component.text("Use 'on' or 'off'.", NamedTextColor.RED));
            return;
        }
        switch (dim) {
            case "nether" -> config.setNetherEnabled(enabled);
            case "end" -> config.setEndEnabled(enabled);
            default -> {
                sender.sendMessage(Component.text("Use 'nether' or 'end'.", NamedTextColor.RED));
                return;
            }
        }
        sender.sendMessage(Component.text("Dimension '" + dim + "' turned " + (enabled ? "ON" : "OFF") + ".", NamedTextColor.GREEN));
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
            sender.sendMessage(Component.text("Usage: /mafia testtimer <grace|cooldown|countdown|meeting|discussion|vote|finalhunt|showdown> <seconds>", NamedTextColor.RED));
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
                if (seconds < 5) { sender.sendMessage(Component.text("Must be >= 5 seconds.", NamedTextColor.RED)); return; }
                config.setTestMeetingIntervalSeconds(seconds);
            }
            case "discussion" -> {
                if (seconds < 5) { sender.sendMessage(Component.text("Must be >= 5 seconds.", NamedTextColor.RED)); return; }
                config.setTestDiscussionSeconds(seconds);
            }
            case "vote" -> {
                if (seconds < 5) { sender.sendMessage(Component.text("Must be >= 5 seconds.", NamedTextColor.RED)); return; }
                config.setTestVoteSeconds(seconds);
            }
            case "finalhunt" -> {
                if (seconds < 5) { sender.sendMessage(Component.text("Must be >= 5 seconds.", NamedTextColor.RED)); return; }
                config.setTestFinalHuntSeconds(seconds);
            }
            case "showdown" -> {
                if (seconds < 5) { sender.sendMessage(Component.text("Must be >= 5 seconds.", NamedTextColor.RED)); return; }
                config.setTestShowdownSeconds(seconds);
            }
            default -> {
                sender.sendMessage(Component.text("Unknown test timer. Use grace, cooldown, countdown, meeting, discussion, vote, finalhunt, or showdown.", NamedTextColor.RED));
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

    private void handleMeeting(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia meeting <minutes|now>", NamedTextColor.RED));
            return;
        }
        if (args[1].equalsIgnoreCase("now")) {
            if (!gameManager.callMeetingNow()) {
                sender.sendMessage(Component.text("Can only call a meeting during grace or survival (before border finishes).", NamedTextColor.RED));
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
        if (target.equals("death")) isDeath = true;
        else if (target.equals("shieldpop")) isDeath = false;
        else {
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

    private void handleEliminate(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(Component.text("Usage: /mafia eliminate <player>", NamedTextColor.RED));
            return;
        }
        if (gameManager.eliminateByName(args[1])) {
            sender.sendMessage(Component.text("Eliminated " + args[1] + ".", NamedTextColor.GREEN));
        } else {
            sender.sendMessage(Component.text("'" + args[1] + "' is not a living player in the active game.", NamedTextColor.RED));
        }
    }

    private void handleReload(CommandSender sender) {
        config.reload();
        sender.sendMessage(Component.text("Reloaded config.yml from disk.", NamedTextColor.GREEN));
    }

    private void handleStart(CommandSender sender, String[] args) {
        boolean test = args.length >= 2 && args[1].equalsIgnoreCase("test");
        boolean auto = args.length >= 2 && args[1].equalsIgnoreCase("auto");
        String error = gameManager.startGame(test, auto, sender);
        if (error != null) {
            sender.sendMessage(Component.text(error, NamedTextColor.RED));
        } else {
            String modeLabel = auto ? " (auto mode)." : (test ? " (test mode)." : ".");
            sender.sendMessage(Component.text("Started Mafia game" + modeLabel, NamedTextColor.GREEN));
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
        if (sender instanceof Player player && gameManager.getPhase().isActive()
                && gameManager.isAliveParticipant(player.getUniqueId())) {
            return List.of();
        }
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
                case "eliminate" -> filterPrefix(gameManager.getLivingRecords().stream().map(PlayerRecord::getName).toList(), args[1]);
                case "list" -> filterPrefix(List.of("test"), args[1]);
                case "start" -> filterPrefix(List.of("test", "auto"), args[1]);
                case "role" -> filterPrefix(ROLES, args[1]);
                case "feature" -> filterPrefix(FEATURES, args[1]);
                case "sneaky", "tracker" -> filterPrefix(List.of("duration", "cooldown"), args[1]);
                case "scatter" -> filterPrefix(List.of("60", "120", "180", "300"), args[1]);
                case "settings" -> filterPrefix(List.of("auto"), args[1]);
                case "grace" -> filterPrefix(List.of("pvp", "all", "time"), args[1]);
                case "shieldpop" -> filterPrefix(List.of("teleport", "stay"), args[1]);
                case "votemode" -> filterPrefix(List.of("public", "anonymous"), args[1]);
                case "announce", "chat", "votevoice", "meetingdc", "meetingfreeze", "combatlog" -> filterPrefix(List.of("on", "off"), args[1]);
                case "dimension" -> filterPrefix(DIMENSIONS, args[1]);
                case "meeting" -> filterPrefix(List.of("now", "6", "7", "8", "9", "15", "20", "30", "60"), args[1]);
                case "finalhunt" -> filterPrefix(List.of("1", "2", "3", "5"), args[1]);
                case "showdown" -> filterPrefix(List.of("30", "45", "60", "90"), args[1]);
                case "testtimer" -> filterPrefix(TEST_TIMERS, args[1]);
                case "sound" -> filterPrefix(SOUND_TARGETS, args[1]);
                case "border" -> filterPrefix(BORDER_FIELDS, args[1]);
                default -> List.of();
            };
        }
        if (args.length == 3) {
            return switch (sub) {
                case "sound" -> filterPrefix(SOUND_FIELDS, args[2]);
                case "dimension", "feature" -> filterPrefix(List.of("on", "off"), args[2]);
                case "settings" -> args[1].equalsIgnoreCase("auto") ? filterPrefix(AUTO_COUNTS, args[2]) : List.of();
                case "role" -> (args[1].equalsIgnoreCase("boss") || args[1].equalsIgnoreCase("saboteur")) ? filterPrefix(List.of("0", "1"), args[2]) : List.of();
                case "grace" -> args[1].equalsIgnoreCase("time") ? List.of("0", "3", "4", "5", "10") : List.of();
                case "sneaky" -> args[1].equalsIgnoreCase("duration") ? List.of("15", "20", "30") : List.of("60", "120", "180");
                case "tracker" -> args[1].equalsIgnoreCase("duration") ? List.of("5", "10", "15", "20") : List.of("30", "60", "90", "120");
                case "testtimer" -> List.of("0", "15", "20", "30", "60");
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
