package dev.riberii.mafia.game;

import dev.riberii.mafia.config.PluginConfig;
import dev.riberii.mafia.core.AutoConfigTable;
import dev.riberii.mafia.core.EndgameRules;
import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.HungerRules;
import dev.riberii.mafia.core.InvestigationRules;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.Role;
import dev.riberii.mafia.core.RoleAllocator;
import dev.riberii.mafia.core.ShieldRules;
import dev.riberii.mafia.core.VoteTally;
import dev.riberii.mafia.core.WinChecker;
import dev.riberii.mafia.core.WinResult;
import dev.riberii.mafia.ui.TrackerMenu;
import dev.riberii.mafia.ui.VoteResultsMenu;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class GameManager {

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final SoundHelper sounds;
    private final MeetingPlatformManager platformManager;
    private final SpecialItemManager specialItems;
    private final List<GameHooks> hooks = new ArrayList<>();
    private VoteResultsMenu voteResultsMenu;
    private ImpostorAbilityManager impostorAbilities;
    private TrackerMenu trackerMenu;

    private GamePhase phase = GamePhase.IDLE;
    private GameSettings settings;
    private final Map<UUID, PlayerRecord> records = new LinkedHashMap<>();
    private final ShieldRules shields = new ShieldRules();
    private final VoteTally voteTally = new VoteTally();
    private final EndgameRules endgameRules = new EndgameRules();
    private final Map<UUID, Location> savedPreMeetingLocations = new HashMap<>();
    private final Map<UUID, Location> pendingReturnLocations = new HashMap<>();
    private final Set<UUID> spectators = new HashSet<>();
    private final List<TextDisplay> headLabels = new ArrayList<>();
    private final List<TextDisplay> voteLabels = new ArrayList<>();

    private long phaseEndMs = 0L;
    private long nextMeetingMs = 0L;
    private long lastTickSoundSec = -1L;
    private BukkitTask tickerTask;
    private BukkitTask tallyFollowUpTask;

    private World gameWorld;
    private Location spawnCenter;
    private double originalBorderSize;
    private Location originalBorderCenter;
    private boolean borderSaved = false;
    private final Map<UUID, Difficulty> savedDifficulties = new HashMap<>();

    public GameManager(JavaPlugin plugin, PluginConfig config, SoundHelper sounds,
                       MeetingPlatformManager platformManager, SpecialItemManager specialItems) {
        this.plugin = plugin;
        this.config = config;
        this.sounds = sounds;
        this.platformManager = platformManager;
        this.specialItems = specialItems;
    }

    public void addHook(GameHooks hook) {
        hooks.add(hook);
    }

    public void setVoteResultsMenu(VoteResultsMenu voteResultsMenu) {
        this.voteResultsMenu = voteResultsMenu;
    }

    public void setImpostorAbilities(ImpostorAbilityManager impostorAbilities) {
        this.impostorAbilities = impostorAbilities;
    }

    public void setTrackerMenu(TrackerMenu trackerMenu) {
        this.trackerMenu = trackerMenu;
    }

    public boolean isMeetingFreezeActive() {
        return phase.isMeeting() && settings != null && settings.meetingFreezeEnabled();
    }

    /**
     * Platform confinement is active during meetings when meetingfreeze is ON,
     * AND ALWAYS during FINAL_SHOWDOWN regardless of meetingfreeze.
     */
    public boolean isPlatformConfinedActive() {
        return phase == GamePhase.FINAL_SHOWDOWN || isMeetingFreezeActive();
    }

    public boolean isShowdownGraceActive() {
        return phase == GamePhase.FINAL_SHOWDOWN && endgameRules.isShowdownGraceActive(System.currentTimeMillis());
    }

    public long getShowdownGraceRemainingSeconds(long nowMs) {
        return (endgameRules.getShowdownGraceRemainingMs(nowMs) + 999L) / 1000L;
    }

    // --- State queries ---

    public GamePhase getPhase() {
        return phase;
    }

    public GameSettings getSettings() {
        return settings;
    }

    public ShieldRules getShields() {
        return shields;
    }

    public VoteTally getVoteTally() {
        return voteTally;
    }

    public SoundHelper getSounds() {
        return sounds;
    }

    public World getGameWorld() {
        return gameWorld;
    }

    public boolean isAnnounceDeaths() {
        return settings != null ? settings.announceDeaths() : config.isAnnounceDeaths();
    }

    public boolean isDiscussionChatEnabled() {
        return settings != null ? settings.discussionChat() : config.isDiscussionChatEnabled();
    }

    public boolean isVoteVoiceEnabled() {
        return settings != null ? settings.voteVoice() : config.isVoteVoiceEnabled();
    }

    public boolean isPublicVoteMode() {
        return settings != null ? settings.publicVoteMode() : config.getVoteMode() == PluginConfig.VoteMode.PUBLIC;
    }

    public Location getSpawnCenter() {
        return spawnCenter != null ? spawnCenter.clone() : config.getSpawnLocation();
    }

    public PlayerRecord getRecord(UUID uuid) {
        return records.get(uuid);
    }

    public Collection<PlayerRecord> getAllRecords() {
        return Collections.unmodifiableCollection(records.values());
    }

    public List<PlayerRecord> getLivingRecords() {
        return records.values().stream().filter(PlayerRecord::isAlive).toList();
    }

    public boolean isParticipant(UUID uuid) {
        return records.containsKey(uuid);
    }

    public boolean isAliveParticipant(UUID uuid) {
        PlayerRecord r = records.get(uuid);
        return r != null && r.isAlive();
    }

    public boolean isSpectator(UUID uuid) {
        if (!phase.isActive()) return false;
        PlayerRecord r = records.get(uuid);
        return r == null || !r.isAlive() || spectators.contains(uuid);
    }

    public long getPhaseRemainingSeconds(long nowMs) {
        return Math.max(0L, (phaseEndMs - nowMs + 999L) / 1000L);
    }

    public long getNextMeetingRemainingSeconds(long nowMs) {
        return Math.max(0L, (nextMeetingMs - nowMs + 999L) / 1000L);
    }

    // --- Start / Stop / Skip ---

    public String startGame(boolean testMode, boolean autoMode, CommandSender initiator) {
        if (phase.isActive()) {
            return "A game is already running. Use /mafia stop first.";
        }

        Map<UUID, String> configured = config.getPlayers();
        List<UUID> participantUuids = new ArrayList<>();
        for (UUID uuid : configured.keySet()) {
            if (Bukkit.getPlayer(uuid) != null) {
                participantUuids.add(uuid);
            }
        }
        int offlineCount = configured.size() - participantUuids.size();

        GameSettings newSettings;
        if (autoMode) {
            Optional<AutoConfigTable.Row> rowOpt = AutoConfigTable.select(participantUuids.size(), config.getAutoTable());
            if (rowOpt.isEmpty()) {
                return "Auto mode requires between " + AutoConfigTable.MIN_AUTO_PLAYERS + " and "
                        + AutoConfigTable.MAX_AUTO_PLAYERS + " online listed players (currently " + participantUuids.size() + ").";
            }
            newSettings = buildAutoSettings(rowOpt.get());
        } else {
            newSettings = buildSettings(testMode);
        }

        RoleAllocator.ValidationResult validation = RoleAllocator.validate(
                participantUuids.size(),
                newSettings.killerCount(),
                newSettings.bossCount(),
                newSettings.saboteurCount(),
                newSettings.sneakyCount(),
                newSettings.detectiveCount(),
                newSettings.doctorCount(),
                newSettings.scientistCount(),
                newSettings.trackerCount(),
                newSettings.vigilanteCount(),
                newSettings.minPlayers(),
                newSettings.maxPlayers()
        );
        if (!validation.valid()) {
            String extra = offlineCount > 0 ? " (" + offlineCount + " listed player(s) are offline.)" : "";
            return validation.errorMessage() + extra;
        }

        Location spawn = config.getSpawnLocation();
        if (spawn == null || spawn.getWorld() == null) {
            return "No world/spawn available to start the game.";
        }

        this.settings = newSettings;
        // Build flat, protected meeting platform fitting 30 players at spawn
        this.spawnCenter = platformManager.buildPlatform(spawn, newSettings.meetingCircleRadius());
        this.gameWorld = spawnCenter.getWorld();
        this.records.clear();
        this.shields.clear();
        this.voteTally.clear();
        this.endgameRules.reset();
        this.lastTickSoundSec = -1L;
        this.savedPreMeetingLocations.clear();
        this.pendingReturnLocations.clear();
        this.spectators.clear();
        clearHeadLabels();
        clearVoteLabels();

        if (autoMode && initiator != null) {
            sendAutoSummary(initiator, participantUuids.size(), newSettings);
        }

        Map<UUID, Role> assigned = RoleAllocator.assign(
                participantUuids,
                newSettings.killerCount(),
                newSettings.bossCount(),
                newSettings.saboteurCount(),
                newSettings.sneakyCount(),
                newSettings.detectiveCount(),
                newSettings.doctorCount(),
                newSettings.scientistCount(),
                newSettings.trackerCount(),
                newSettings.vigilanteCount(),
                new Random()
        );

        int startReveals = InvestigationRules.initialReveals(newSettings.investigationEnabled(), newSettings.detectiveReveals());
        for (UUID uuid : participantUuids) {
            Player player = Bukkit.getPlayer(uuid);
            String name = player != null ? player.getName() : configured.getOrDefault(uuid, uuid.toString());
            Role role = assigned.get(uuid);
            PlayerRecord record = new PlayerRecord(
                    uuid,
                    name,
                    role,
                    role == Role.DETECTIVE ? startReveals : 0,
                    role == Role.VIGILANTE ? newSettings.vigilanteFreeKills() : 0
            );
            records.put(uuid, record);
            if (role == Role.DOCTOR) {
                shields.registerDoctor(uuid, newSettings.doctorShields());
            }
        }

        // Upgrade Peaceful worlds to Normal for the duration of the game so hunger drains normally
        applyGameDifficulty();

        // Save and apply world border
        WorldBorder border = gameWorld.getWorldBorder();
        this.originalBorderSize = border.getSize();
        this.originalBorderCenter = border.getCenter().clone();
        this.borderSaved = true;
        border.setCenter(spawnCenter);
        border.setSize(newSettings.borderStart());
        border.changeSize(newSettings.borderEnd(), newSettings.borderShrinkSeconds() * 20L);

        // Compute unique safe start spots on the platform
        List<Location> startSpots = SafeLocationFinder.findUniqueCircleSpots(spawnCenter, Math.min(6.0, newSettings.meetingCircleRadius()), participantUuids.size());
        int spotIdx = 0;

        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerRecord record = records.get(player.getUniqueId());
            if (record != null) {
                Location spot = spotIdx < startSpots.size() ? startSpots.get(spotIdx++) : spawnCenter;
                prepareParticipant(player, record, spot);
            } else {
                makeSpectator(player);
            }
        }

        long now = System.currentTimeMillis();
        this.nextMeetingMs = now + newSettings.meetingIntervalSeconds() * 1000L;

        broadcast(Component.text("Minecraft Mafia has started! ", NamedTextColor.GOLD)
                .append(Component.text("Grace period: " + formatDuration(newSettings.graceSeconds())
                        + (newSettings.graceBlockAllDamage() ? " (all damage off)." : " (PvP off)."), NamedTextColor.YELLOW)));
        if (testMode) {
            broadcast(Component.text("[Test mode enabled: short timers active.]", NamedTextColor.GRAY));
        } else if (autoMode) {
            broadcast(Component.text("[Auto mode enabled for " + participantUuids.size() + " players.]", NamedTextColor.GRAY));
        }
        broadcastGameSettings(newSettings, participantUuids.size());

        for (GameHooks hook : hooks) {
            hook.onGameStarted();
        }

        if (newSettings.graceSeconds() > 0) {
            setPhase(GamePhase.GRACE, now + newSettings.graceSeconds() * 1000L);
        } else {
            setPhase(GamePhase.SURVIVAL, nextMeetingMs);
        }

        startTicker();
        return null;
    }

    private void sendAutoSummary(CommandSender sender, int playerCount, GameSettings s) {
        int normalKillers = Math.max(0, s.killerCount() - s.bossCount() - s.saboteurCount() - s.sneakyCount());
        sender.sendMessage(Component.text("=== Auto Settings Applied (" + playerCount + " players, game only) ===", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("Impostors: " + s.killerCount()
                + " (Normal=" + normalKillers + ", Boss=" + s.bossCount() + ", Sab=" + s.saboteurCount() + ", Sneaky=" + s.sneakyCount() + ")"
                + " | Det=" + s.detectiveCount()
                + ", Doc=" + s.doctorCount()
                + ", Sci=" + s.scientistCount()
                + ", Track=" + s.trackerCount()
                + ", Vig=" + s.vigilanteCount(), NamedTextColor.AQUA));
        sender.sendMessage(Component.text("Abilities: reveals=" + s.detectiveReveals()
                + ", shields=" + s.doctorShields()
                + ", sneaky=" + s.sneakyDurationSeconds() + "s/" + s.sneakyCooldownSeconds() + "s"
                + ", tracker=" + s.trackerDurationSeconds() + "s/" + s.trackerCooldownSeconds() + "s"
                + ", scatter=" + s.scatterCooldownSeconds() + "s/30s"
                + ", lightsout=" + s.lightsOutSeconds() + "s (Saboteur)"
                + ", dmg=" + String.format(java.util.Locale.ROOT, "%.2fx", s.killerDamageMultiplier()), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Border: " + (int) s.borderStart() + " -> " + (int) s.borderEnd()
                + " over " + (s.borderShrinkSeconds() / 60L) + "m"
                + " | finalHunt=" + formatDuration(s.finalHuntSeconds())
                + ", showdown=" + formatDuration(s.showdownSeconds()), NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Timers: grace=" + (s.graceSeconds() / 60L) + "m"
                + ", cooldown=" + formatCooldown(s.killerCooldownSeconds())
                + ", countdown=" + (s.innocentCountdownSeconds() / 60L) + "m"
                + ", combatTag=" + s.combatTagSeconds() + "s", NamedTextColor.GRAY));
        sender.sendMessage(Component.text("Meeting: every " + (s.meetingIntervalSeconds() / 60L) + "m"
                + ", discussion=" + s.discussionSeconds() + "s"
                + ", vote=" + s.voteSeconds() + "s", NamedTextColor.GRAY));
    }

    public boolean skipCurrentPhase() {
        if (!phase.isActive()) return false;
        long now = System.currentTimeMillis();
        switch (phase) {
            case GRACE -> enterSurvival(now);
            case SURVIVAL -> {
                if (endgameRules.areMeetingsDisabled()) return false;
                startMeeting(now);
            }
            case DISCUSSION -> startVote(now);
            case VOTE -> finishVoteAndMeeting(now);
            case FINAL_HUNT -> startFinalShowdown(now);
            case FINAL_SHOWDOWN -> finishWithWin(WinResult.TOWN_WIN);
            default -> { return false; }
        }
        return true;
    }

    public boolean callMeetingNow() {
        if ((phase != GamePhase.GRACE && phase != GamePhase.SURVIVAL) || endgameRules.areMeetingsDisabled()) {
            return false;
        }
        startMeeting(System.currentTimeMillis());
        return true;
    }

    public void stopGame(String reason) {
        if (tickerTask != null) {
            tickerTask.cancel();
            tickerTask = null;
        }
        if (tallyFollowUpTask != null) {
            tallyFollowUpTask.cancel();
            tallyFollowUpTask = null;
        }

        GamePhase old = phase;
        phase = GamePhase.IDLE;

        for (GameHooks hook : hooks) {
            hook.onGameStopped();
        }

        restoreBorder();
        restoreDifficulties();
        clearHeadLabels();
        clearVoteLabels();
        if (voteResultsMenu != null) {
            voteResultsMenu.closeAll();
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            player.clearTitle();
            player.sendActionBar(Component.empty());
            specialItems.stripSpecialItems(player);
            if (spectators.contains(player.getUniqueId()) || (records.containsKey(player.getUniqueId()) && !records.get(player.getUniqueId()).isAlive())) {
                player.setGameMode(GameMode.SURVIVAL);
            }
        }

        records.clear();
        shields.clear();
        voteTally.clear();
        endgameRules.reset();
        lastTickSoundSec = -1L;
        savedPreMeetingLocations.clear();
        pendingReturnLocations.clear();
        spectators.clear();
        settings = null;
        phaseEndMs = 0L;
        nextMeetingMs = 0L;

        if (old.isActive() && reason != null && !reason.isBlank()) {
            broadcast(Component.text(reason, NamedTextColor.YELLOW));
        }
    }

    public void shutdown() {
        stopGame(null);
    }

    // --- Phase transitions ---

    private void setPhase(GamePhase next, long endMs) {
        GamePhase old = this.phase;
        this.phase = next;
        this.phaseEndMs = endMs;
        for (GameHooks hook : hooks) {
            hook.onPhaseChanged(old, next);
        }
    }

    private void enterSurvival(long now) {
        if (nextMeetingMs <= now) {
            nextMeetingMs = now + settings.meetingIntervalSeconds() * 1000L;
        }
        setPhase(GamePhase.SURVIVAL, nextMeetingMs);
        broadcast(Component.text("Grace period is over! Combat is now enabled.", NamedTextColor.RED));
    }

    private void startMeeting(long now) {
        // Remove floating names above all corpses when a meeting is called; head blocks stay
        clearHeadLabels();

        if (settings.meetingDisconnectKills()) {
            eliminateDisconnectedPlayers("discussion started");
            if (!phase.isActive() || checkAndHandleWin()) {
                return;
            }
        }

        savedPreMeetingLocations.clear();
        List<PlayerRecord> living = getLivingRecords();
        for (PlayerRecord record : living) {
            Player player = Bukkit.getPlayer(record.getUuid());
            if (player != null && player.isOnline()) {
                savedPreMeetingLocations.put(record.getUuid(), player.getLocation().clone());
            }
        }

        teleportLivingToCircle(living);

        setPhase(GamePhase.DISCUSSION, now + settings.discussionSeconds() * 1000L);
        broadcast(Component.text("=== MEETING CALLED ===", NamedTextColor.GOLD, TextDecoration.BOLD));
        announceDeathsSinceLastMeeting();

        if (checkAndHandleWin()) {
            return;
        }

        for (GameHooks hook : hooks) {
            hook.onMeetingStarted();
        }
        broadcast(Component.text("Discussion (" + formatDuration(settings.discussionSeconds()) + "): "
                + (isDiscussionChatEnabled()
                    ? "Voice and text chat are open for living players."
                    : "Voice chat is open for living players. (Text chat is off.)"),
                NamedTextColor.YELLOW));
    }

    private void startVote(long now) {
        if (settings.meetingDisconnectKills()) {
            eliminateDisconnectedPlayers("voting started");
            if (!phase.isActive() || checkAndHandleWin()) {
                return;
            }
        }

        voteTally.clear();
        setPhase(GamePhase.VOTE, now + settings.voteSeconds() * 1000L);
        broadcast(Component.text("Voting (" + formatDuration(settings.voteSeconds())
                + "): Use /vote to choose a player or skip. Votes can be changed until time ends.", NamedTextColor.GOLD));
    }

    private void finishVoteAndMeeting(long now) {
        setPhase(GamePhase.TALLY, now);

        for (GameHooks hook : hooks) {
            hook.onVotePhaseEnded();
        }

        List<UUID> eligible = getLivingRecords().stream().map(PlayerRecord::getUuid).toList();
        VoteTally.TallyResult result = voteTally.tally(eligible, eligible);

        broadcast(Component.text("=== VOTE RESULTS ===", NamedTextColor.GOLD, TextDecoration.BOLD));
        for (Map.Entry<UUID, Integer> entry : result.countsByTarget().entrySet()) {
            PlayerRecord target = records.get(entry.getKey());
            String name = target != null ? target.getName() : entry.getKey().toString();
            broadcast(Component.text(" - " + name + ": " + entry.getValue(), NamedTextColor.WHITE));
        }
        broadcast(Component.text(" - Skip: " + result.skipCount(), NamedTextColor.GRAY));

        if (settings.publicVoteMode()) {
            // Public mode: results menu + floating text above each voter for 10 seconds
            if (voteResultsMenu != null) {
                voteResultsMenu.openForAll(result);
            }
            spawnVoteLabels(result.votesByVoter());
            tallyFollowUpTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                tallyFollowUpTask = null;
                clearVoteLabels();
                if (voteResultsMenu != null) {
                    voteResultsMenu.closeAll();
                }
                if (!phase.isActive()) return;
                completeExecutionAndReturn(result, System.currentTimeMillis());
            }, 200L); // 10 seconds
        } else {
            // Anonymous mode: execute right away
            completeExecutionAndReturn(result, now);
        }
    }

    private void completeExecutionAndReturn(VoteTally.TallyResult result, long now) {
        if (result.electedTarget().isPresent()) {
            PlayerRecord elected = records.get(result.electedTarget().get());
            if (elected != null && elected.isAlive()) {
                if (isAnnounceDeaths()) {
                    broadcast(Component.text(elected.getName() + " was voted out! They were "
                            + elected.getRole().getTeamLabel() + ".", NamedTextColor.RED));
                } else {
                    broadcast(Component.text(elected.getName() + " was voted out.", NamedTextColor.RED));
                }

                // Teleport voted-out player to middle of the circle and strike lightning effect (no damage to others)
                Location execCenter = platformManager.getCenterTop() != null ? platformManager.getCenterTop() : spawnCenter;
                Player onlineElected = Bukkit.getPlayer(elected.getUuid());
                if (onlineElected != null && onlineElected.isOnline() && execCenter != null) {
                    onlineElected.teleport(execCenter);
                    execCenter.getWorld().strikeLightningEffect(execCenter);
                } else if (execCenter != null) {
                    execCenter.getWorld().strikeLightningEffect(execCenter);
                }

                // Shield does NOT block a vote-out
                eliminatePlayer(elected, false, true);
            }
        } else if (result.tied()) {
            broadcast(Component.text("The vote tied. Nobody was voted out.", NamedTextColor.YELLOW));
        } else {
            broadcast(Component.text("Skip won. Nobody was voted out.", NamedTextColor.YELLOW));
        }

        if (settings.meetingDisconnectKills()) {
            eliminateDisconnectedPlayers("voting ended");
        }

        for (GameHooks hook : hooks) {
            hook.onMeetingEnded();
        }

        if (!phase.isActive() || checkAndHandleWin()) {
            return;
        }

        // Return surviving living players to saved pre-meeting locations (safe & clamped inside border)
        for (PlayerRecord record : getLivingRecords()) {
            Location saved = savedPreMeetingLocations.get(record.getUuid());
            if (saved == null) continue;
            Player player = Bukkit.getPlayer(record.getUuid());
            if (player != null && player.isOnline()) {
                World world = gameWorld != null ? gameWorld : saved.getWorld();
                player.teleport(SafeLocationFinder.clampInsideBorder(world, saved));
            } else {
                pendingReturnLocations.put(record.getUuid(), saved);
            }
        }
        savedPreMeetingLocations.clear();

        if (endgameRules.onMeetingEnded() == EndgameRules.EndgameAction.START_FINAL_HUNT) {
            startFinalHunt(now);
            return;
        }

        nextMeetingMs = now + settings.meetingIntervalSeconds() * 1000L;
        setPhase(GamePhase.SURVIVAL, nextMeetingMs);
        broadcast(Component.text("Survivors returned to their positions. Next meeting in "
                + formatDuration(settings.meetingIntervalSeconds()) + ".", NamedTextColor.GREEN));
    }

    private void startFinalHunt(long now) {
        lastTickSoundSec = -1L;
        long huntEndMs = now + settings.finalHuntSeconds() * 1000L;
        setPhase(GamePhase.FINAL_HUNT, huntEndMs);

        Title title = Title.title(
                Component.text("FINAL HUNT", NamedTextColor.GOLD, TextDecoration.BOLD),
                Component.text("Border finished! No more meetings.", NamedTextColor.YELLOW),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(700))
        );
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(title);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.9f, 0.9f);
        }

        broadcast(Component.text("=== FINAL HUNT ===", NamedTextColor.GOLD, TextDecoration.BOLD));
        broadcast(Component.text("The border has finished shrinking! No more meetings will be called. "
                + "Final Showdown begins in " + formatDuration(settings.finalHuntSeconds()) + ".", NamedTextColor.YELLOW));

        for (PlayerRecord rec : getLivingRecords()) {
            Player p = Bukkit.getPlayer(rec.getUuid());
            if (p == null || !p.isOnline()) continue;
            if (rec.getRole().isKiller()) {
                p.sendMessage(Component.text("Goal: Eliminate the innocents before Final Showdown begins!", NamedTextColor.RED));
            } else {
                p.sendMessage(Component.text("Goal: Survive until Final Showdown!", NamedTextColor.GREEN));
            }
        }
    }

    private void startFinalShowdown(long now) {
        lastTickSoundSec = -1L;
        clearHeadLabels();

        if (platformManager.getCenterTop() == null && spawnCenter != null) {
            spawnCenter = platformManager.buildPlatform(spawnCenter, settings.meetingCircleRadius());
        }
        List<PlayerRecord> living = getLivingRecords();
        teleportLivingToCircle(living);

        endgameRules.beginShowdownGrace(now);
        long showdownEndMs = now + (EndgameRules.SHOWDOWN_GRACE_SECONDS + settings.showdownSeconds()) * 1000L;
        setPhase(GamePhase.FINAL_SHOWDOWN, showdownEndMs);

        Title title = Title.title(
                Component.text("FINAL SHOWDOWN", NamedTextColor.RED, TextDecoration.BOLD),
                Component.text("Fight! 3s grace, then " + formatDuration(settings.showdownSeconds()) + "!", NamedTextColor.YELLOW),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofMillis(700))
        );
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showTitle(title);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 0.7f);
        }

        broadcast(Component.text("=== FINAL SHOWDOWN ===", NamedTextColor.RED, TextDecoration.BOLD));
        broadcast(Component.text("All living players have been teleported to the platform! "
                + "No leaving the platform, no voting, PvP ON, role items work! "
                + "3s damage grace, then " + formatDuration(settings.showdownSeconds())
                + " — if time runs out, INNOCENTS WIN!", NamedTextColor.YELLOW));

        for (PlayerRecord rec : living) {
            Player p = Bukkit.getPlayer(rec.getUuid());
            if (p == null || !p.isOnline()) continue;
            if (rec.getRole().isKiller()) {
                p.sendMessage(Component.text("Goal: Eliminate the innocents within "
                        + formatDuration(settings.showdownSeconds()) + " or the Innocents win!", NamedTextColor.RED));
            } else {
                p.sendMessage(Component.text("Goal: Survive "
                        + formatDuration(settings.showdownSeconds()) + " to win!", NamedTextColor.GREEN));
            }
        }
    }

    // --- Elimination / Shield Pop / Win check ---

    public void eliminatePlayer(PlayerRecord record, boolean announceAtNextMeeting, boolean dropItemsIfAliveOnline) {
        if (record == null || !record.isAlive()) return;
        record.markDead(announceAtNextMeeting);
        spectators.add(record.getUuid());

        if (record.getRole() == Role.DOCTOR) {
            shields.onDoctorDied(record.getUuid());
        } else {
            // Convert any active shield to silent decoy so the doctor cannot deduce death
            shields.onProtectedPlayerDied(record.getUuid());
        }

        Player player = Bukkit.getPlayer(record.getUuid());
        if (player != null && player.isOnline()) {
            // Strip role special items first so they vanish and never drop
            specialItems.stripSpecialItems(player);
            if (dropItemsIfAliveOnline) {
                Location loc = player.getLocation();
                for (ItemStack item : player.getInventory().getContents()) {
                    if (item != null && !item.getType().isAir() && !specialItems.isSpecialItem(item)) {
                        loc.getWorld().dropItemNaturally(loc, item);
                    }
                }
                player.getInventory().clear();
                spawnDeathHead(loc, record.getName(), record.getUuid());
            }
            makeSpectator(player);
            player.sendMessage(Component.text("You have died and are now a spectator.", NamedTextColor.RED));
        }

        sounds.playDeathSound();

        for (GameHooks hook : hooks) {
            hook.onPlayerEliminated(record);
        }

        checkAndHandleWin();
    }

    public boolean eliminateByName(String playerName) {
        if (!phase.isActive()) return false;
        for (PlayerRecord rec : getLivingRecords()) {
            if (rec.getName().equalsIgnoreCase(playerName)) {
                if (isAnnounceDeaths()) {
                    broadcast(Component.text(rec.getName() + " was eliminated by a moderator ("
                            + rec.getRole().getTeamLabel() + ").", NamedTextColor.RED));
                }
                eliminatePlayer(rec, false, true);
                return true;
            }
        }
        return false;
    }

    public void popShieldAndSave(Player player, PlayerRecord record, boolean isCountdownInMeeting) {
        boolean popped = shields.popShield(record.getUuid());
        if (!popped) return;

        record.clearCountdown();
        AttributeInstance maxHealthAttr = player.getAttribute(Attribute.MAX_HEALTH);
        double maxHealth = maxHealthAttr != null ? maxHealthAttr.getValue() : 20.0;
        player.setHealth(maxHealth);
        player.setFoodLevel(20);
        player.setFireTicks(0);
        player.setFallDistance(0f);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }

        boolean shouldTeleport = !isCountdownInMeeting || settings.meetingShieldPopTeleport();
        if (shouldTeleport && gameWorld != null) {
            Location safe = SafeLocationFinder.findRandomSafeInsideBorder(gameWorld, spawnCenter);
            player.teleport(safe);
            player.sendMessage(Component.text("Your doctor shield saved you and teleported you to safety!", NamedTextColor.AQUA));
        } else {
            player.sendMessage(Component.text("Your doctor shield saved you from dying!", NamedTextColor.AQUA));
        }

        sounds.playShieldPopSound();
    }

    public void spawnDeathHead(Location location, String name, UUID ownerUuid) {
        if (location == null || location.getWorld() == null) return;
        Location blockLoc = location.getBlock().getLocation();
        if (blockLoc.getBlock().getType().isAir() || !blockLoc.getBlock().getType().isSolid()) {
            blockLoc.getBlock().setType(Material.PLAYER_HEAD, false);
            if (blockLoc.getBlock().getState() instanceof org.bukkit.block.Skull skull) {
                skull.setOwningPlayer(Bukkit.getOfflinePlayer(ownerUuid));
                skull.update(true, false);
            }
        }
        Location labelLoc = blockLoc.clone().add(0.5, 0.9, 0.5);
        TextDisplay label = location.getWorld().spawn(labelLoc, TextDisplay.class, display -> {
            display.text(Component.text(name, NamedTextColor.WHITE));
            display.setBillboard(Display.Billboard.CENTER);
            display.setPersistent(false);
            display.setSeeThrough(false);
        });
        headLabels.add(label);
    }

    private void spawnVoteLabels(Map<UUID, UUID> votesByVoter) {
        clearVoteLabels();
        for (Map.Entry<UUID, UUID> entry : votesByVoter.entrySet()) {
            Player voter = Bukkit.getPlayer(entry.getKey());
            if (voter == null || !voter.isOnline()) continue;
            UUID targetUuid = entry.getValue();
            Component labelText;
            if (VoteTally.SKIP.equals(targetUuid)) {
                labelText = Component.text("→ Skip", NamedTextColor.YELLOW, TextDecoration.BOLD);
            } else {
                PlayerRecord target = records.get(targetUuid);
                labelText = Component.text("→ " + (target != null ? target.getName() : "Unknown"), NamedTextColor.RED, TextDecoration.BOLD);
            }
            TextDisplay display = voter.getWorld().spawn(voter.getLocation().add(0, 2.2, 0), TextDisplay.class, d -> {
                d.text(labelText);
                d.setBillboard(Display.Billboard.CENTER);
                d.setSeeThrough(false);
                d.setPersistent(false);
                d.setBackgroundColor(Color.fromARGB(180, 0, 0, 0));
                d.setTransformation(new Transformation(
                        new Vector3f(0f, 0.65f, 0f),
                        new AxisAngle4f(),
                        new Vector3f(1f, 1f, 1f),
                        new AxisAngle4f()
                ));
            });
            voter.addPassenger(display);
            voteLabels.add(display);
        }
    }

    public boolean checkAndHandleWin() {
        if (!phase.isActive()) return false;
        Optional<WinResult> result = WinChecker.check(records.values());
        if (result.isEmpty()) return false;
        finishWithWin(result.get());
        return true;
    }

    private void finishWithWin(WinResult win) {
        if (!phase.isActive()) return;
        broadcast(Component.text("=== GAME OVER ===", NamedTextColor.GOLD, TextDecoration.BOLD));
        broadcast(Component.text(win.getMessage(), NamedTextColor.AQUA, TextDecoration.BOLD));
        for (PlayerRecord record : records.values()) {
            broadcast(Component.text(" - " + record.getName() + ": " + record.getRole().getDisplayName()
                    + (record.isAlive() ? " (alive)" : " (dead)"),
                    record.getRole().isKiller() ? NamedTextColor.RED : NamedTextColor.GREEN));
        }
        stopGame(null);
    }

    // --- Ticker ---

    private void startTicker() {
        if (tickerTask != null) {
            tickerTask.cancel();
        }
        tickerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!phase.isActive()) return;
            long now = System.currentTimeMillis();

            // 1. Innocent countdown checks (keeps ticking during meetings; paused while disconnected!)
            for (PlayerRecord record : getLivingRecords()) {
                if (record.isDisconnected() || record.isCountdownPaused()) continue;
                long endMs = record.getInnocentCountdownEndMs();
                if (endMs > 0L && now >= endMs) {
                    record.clearCountdown();
                    Player player = Bukkit.getPlayer(record.getUuid());
                    if (player != null && player.isOnline() && shields.isShielded(record.getUuid())) {
                        popShieldAndSave(player, record, phase.isMeeting());
                    } else {
                        if (player != null && player.isOnline()) {
                            player.sendMessage(Component.text("Your countdown expired!", NamedTextColor.RED));
                        }
                        eliminatePlayer(record, true, true);
                        if (!phase.isActive()) return;
                    }
                }
            }

            // 2. Check world border shrink completion
            if (gameWorld != null && settings != null && !endgameRules.isBorderFinished()
                    && gameWorld.getWorldBorder().getSize() <= settings.borderEnd() + 0.5) {
                EndgameRules.EndgameAction borderAction = endgameRules.onBorderFinished(phase);
                if (borderAction == EndgameRules.EndgameAction.START_FINAL_HUNT) {
                    startFinalHunt(now);
                }
            }

            // 3. Phase & endgame timer checks
            if (phase == GamePhase.GRACE && now >= phaseEndMs) {
                enterSurvival(now);
            } else if (phase == GamePhase.SURVIVAL && now >= phaseEndMs && !endgameRules.areMeetingsDisabled()) {
                startMeeting(now);
            } else if (phase == GamePhase.DISCUSSION && now >= phaseEndMs) {
                startVote(now);
            } else if (phase == GamePhase.VOTE && now >= phaseEndMs) {
                finishVoteAndMeeting(now);
            } else if (phase.isEndgame()) {
                EndgameRules.EndgameAction endgameAction = endgameRules.evaluateTick(phase, phaseEndMs, now);
                switch (endgameAction) {
                    case START_FINAL_SHOWDOWN -> startFinalShowdown(now);
                    case SHOWDOWN_GRACE_ENDED -> {
                        phaseEndMs = now + settings.showdownSeconds() * 1000L;
                        lastTickSoundSec = -1L;
                        broadcast(Component.text("Final Showdown begins! Fight!", NamedTextColor.RED, TextDecoration.BOLD));
                        for (Player p : Bukkit.getOnlinePlayers()) {
                            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 1.2f);
                        }
                    }
                    case INNOCENTS_WIN_TIMEOUT -> {
                        finishWithWin(EndgameRules.timeoutResult().orElse(WinResult.TOWN_WIN));
                        return;
                    }
                    default -> {}
                }

                // Tick sound for last 10 seconds of Final Hunt & Final Showdown (after grace)
                if (phase.isEndgame() && !(phase == GamePhase.FINAL_SHOWDOWN && endgameRules.isShowdownGraceActive(now))) {
                    long remSec = getPhaseRemainingSeconds(now);
                    if (remSec >= 1L && remSec <= 10L && remSec != lastTickSoundSec) {
                        lastTickSoundSec = remSec;
                        for (Player p : Bukkit.getOnlinePlayers()) {
                            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, remSec <= 3L ? 1.8f : 1.2f);
                        }
                    }
                }
            }

            for (GameHooks hook : hooks) {
                hook.onTick(now);
            }
        }, 20L, 20L);
    }

    // --- Helpers ---

    private void prepareParticipant(Player player, PlayerRecord record, Location startSpot) {
        player.setGameMode(GameMode.SURVIVAL);
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.getInventory().setItemInOffHand(null);
        player.setHealth(20.0);
        player.setFoodLevel(HungerRules.START_FOOD_LEVEL);
        player.setSaturation(HungerRules.START_SATURATION);
        player.setFireTicks(0);
        player.setFallDistance(0f);
        player.setExp(0f);
        player.setLevel(0);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.teleport(startSpot);

        Role role = record.getRole();
        NamedTextColor color = switch (role) {
            case KILLER -> NamedTextColor.RED;
            case MAFIA_BOSS -> NamedTextColor.DARK_RED;
            case SABOTEUR -> NamedTextColor.GOLD;
            case SNEAKY_MURDERER -> NamedTextColor.DARK_PURPLE;
            case DETECTIVE -> NamedTextColor.AQUA;
            case DOCTOR -> NamedTextColor.GREEN;
            case SCIENTIST -> NamedTextColor.DARK_AQUA;
            case TRACKER -> NamedTextColor.LIGHT_PURPLE;
            case VIGILANTE -> NamedTextColor.GOLD;
            case INNOCENT -> NamedTextColor.WHITE;
        };

        player.showTitle(Title.title(
                Component.text(role.getDisplayName(), color, TextDecoration.BOLD),
                Component.text(roleSubtitle(role), NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(400), Duration.ofSeconds(4), Duration.ofMillis(600))
        ));
        player.sendMessage(Component.text("Your role: ", NamedTextColor.GRAY)
                .append(Component.text(role.getDisplayName(), color, TextDecoration.BOLD))
                .append(Component.text(" — " + roleSubtitle(role), NamedTextColor.GRAY)));

        // Slot index 5 (6th hotbar slot): Scatter Charge for every impostor type
        if (role.isKiller() && settings.scatterChargeEnabled()) {
            specialItems.giveInSlot6(player, specialItems.createScatterChargeItem(settings.scatterCooldownSeconds()));
        }

        // Slot index 6 (7th hotbar slot): Boss Compass or Sneaky Shadow Cloak
        if (role.isBoss()) {
            specialItems.giveInSlot7(player, specialItems.createBossCompass(gameWorld));
        } else if (role.isSneaky()) {
            specialItems.giveInSlot7(player, specialItems.createSneakyInvisItem(settings.sneakyDurationSeconds(), settings.sneakyCooldownSeconds()));
        }

        // Slot index 7 (8th hotbar slot): private role-specific handbook
        specialItems.giveInSlot8(player, specialItems.createRoleHandbook(role, settings, records.size()));

        // Slot index 8 (9th hotbar slot): Detective book, Doctor stick, Scientist clock, Tracker, or Lights Out (Saboteur ONLY)
        if (role.isSaboteur()) {
            if (settings.lightsOutSeconds() > 0) {
                specialItems.giveInSlot9(player, specialItems.createLightsOutItem(settings.lightsOutSeconds()));
            }
        } else if (!role.isKiller()) {
            switch (role) {
                case DETECTIVE -> specialItems.giveInSlot9(player, specialItems.createDetectiveBook(record.getDetectiveRevealsLeft()));
                case DOCTOR -> specialItems.giveInSlot9(player, specialItems.createDoctorShieldItem());
                case SCIENTIST -> specialItems.giveInSlot9(player, specialItems.createScientistVitalsItem());
                case TRACKER -> specialItems.giveInSlot9(player, specialItems.createTrackerItem(settings.trackerDurationSeconds(), settings.trackerCooldownSeconds()));
                default -> {}
            }
        }
    }

    private void broadcastGameSettings(GameSettings s, int totalPlayers) {
        String rolesLine = "Roles (" + totalPlayers + "p): "
                + s.killerCount() + " impostor" + (s.killerCount() == 1 ? "" : "s")
                + " (Boss=" + s.bossCount() + ", Sab=" + s.saboteurCount() + ", Sneaky=" + s.sneakyCount() + ")"
                + ", " + s.detectiveCount() + " detective" + (s.detectiveCount() == 1 ? "" : "s")
                + " (" + s.detectiveReveals() + " max rev)"
                + ", " + s.doctorCount() + " doctor" + (s.doctorCount() == 1 ? "" : "s")
                + " (" + s.doctorShields() + " shields)"
                + ", " + s.scientistCount() + " scientist" + (s.scientistCount() == 1 ? "" : "s")
                + ", " + s.trackerCount() + " tracker" + (s.trackerCount() == 1 ? "" : "s")
                + (s.vigilanteCount() > 0 ? ", " + s.vigilanteCount() + " vigilante" + (s.vigilanteCount() == 1 ? "" : "s") + " (" + s.vigilanteFreeKills() + " free)" : "");
        broadcast(Component.text("=== Game Settings ===", NamedTextColor.GOLD));
        broadcast(Component.text(rolesLine, NamedTextColor.AQUA));
        broadcast(Component.text("Impostors: damage=" + String.format(java.util.Locale.ROOT, "%.2fx", s.killerDamageMultiplier())
                + " | killer CD=" + formatCooldown(s.killerCooldownSeconds())
                + " | Lights Out=" + (s.lightsOutSeconds() <= 0 ? "off" : s.lightsOutSeconds() + "s (Saboteur only)")
                + " | Sneaky=" + s.sneakyDurationSeconds() + "s/" + s.sneakyCooldownSeconds() + "s"
                + " | Scatter=" + (s.scatterChargeEnabled() ? formatDuration(s.scatterCooldownSeconds()) + "/30s team" : "off")
                + " | Tracker=" + s.trackerDurationSeconds() + "s/" + s.trackerCooldownSeconds() + "s", NamedTextColor.GRAY));
        broadcast(Component.text("Features: drops=" + (s.supplyDropsEnabled() ? "on" : "off")
                + " | investigate=" + (s.investigationEnabled() ? "on" : "off")
                + " | scatter=" + (s.scatterChargeEnabled() ? "on" : "off"), NamedTextColor.GRAY));
        broadcast(Component.text("Timers: grace=" + formatDuration(s.graceSeconds())
                + " (" + (s.graceBlockAllDamage() ? "all dmg off" : "PvP off") + ")"
                + " | innocent CD=" + formatDuration(s.innocentCountdownSeconds())
                + " | meeting every " + formatDuration(s.meetingIntervalSeconds())
                + " | discuss=" + formatDuration(s.discussionSeconds())
                + " | vote=" + formatDuration(s.voteSeconds())
                + " (" + (s.publicVoteMode() ? "public" : "anonymous") + ")", NamedTextColor.GRAY));
        broadcast(Component.text("Border: " + (int) s.borderStart() + " -> " + (int) s.borderEnd()
                + " over " + formatDuration(s.borderShrinkSeconds())
                + " | finalHunt=" + formatDuration(s.finalHuntSeconds())
                + " | showdown=" + formatDuration(s.showdownSeconds())
                + " | chat=" + (s.discussionChat() ? "discussion" : "off")
                + " | voteVoice=" + (s.voteVoice() ? "on" : "muted")
                + " | meetFreeze=" + (s.meetingFreezeEnabled() ? "on" : "off")
                + " | announce=" + (s.announceDeaths() ? "on" : "off"), NamedTextColor.GRAY));
        broadcast(Component.text("CombatLog=" + (s.combatLogKills() ? "on (" + s.combatTagSeconds() + "s)" : "off")
                + " | meetingDC=" + (s.meetingDisconnectKills() ? "on" : "off")
                + " | Nether/End=" + (s.netherEnabled() ? "on" : "off") + "/" + (s.endEnabled() ? "on" : "off"), NamedTextColor.GRAY));
        broadcast(Component.text("Check your role handbook in hotbar slot 8 for full details.", NamedTextColor.YELLOW));
    }

    private String roleSubtitle(Role role) {
        String cdLabel = formatCooldown(settings.killerCooldownSeconds());
        return switch (role) {
            case KILLER -> "Eliminate innocents. " + cdLabel + ".";
            case MAFIA_BOSS -> "Track impostors with your Boss Compass. " + cdLabel + ".";
            case SABOTEUR -> "Use Lights Out to blind all living innocents once. " + cdLabel + ".";
            case SNEAKY_MURDERER -> "Use Shadow Cloak to vanish. " + cdLabel + ".";
            case DETECTIVE -> "Right-click a player with your book to reveal their role.";
            case DOCTOR -> "Use your Protector stick or /shield to protect players.";
            case SCIENTIST -> "Use your clock item or /vitals to check vital signs.";
            case TRACKER -> "Use your Tracker item to see live player coordinates.";
            case VIGILANTE -> "Eliminate impostors. You have " + settings.vigilanteFreeKills() + " free innocent kill(s).";
            case INNOCENT -> "Survive and uncover the impostors at meetings.";
        };
    }

    public static String formatCooldown(long seconds) {
        return seconds <= 0 ? "No cooldown" : "Cooldown: " + formatDuration(seconds);
    }

    public void revealAllRoles(CommandSender sender) {
        if (!phase.isActive()) {
            sender.sendMessage(Component.text("No game is currently running.", NamedTextColor.RED));
            return;
        }
        sender.sendMessage(Component.text("=== Player Roles (" + records.size() + " players) ===", NamedTextColor.GOLD));
        for (PlayerRecord rec : records.values()) {
            NamedTextColor c = rec.getRole().isKiller() ? NamedTextColor.RED : NamedTextColor.GREEN;
            String state = rec.isAlive() ? (rec.isDisconnected() ? "ALIVE/DC" : "ALIVE") : "DEAD";
            sender.sendMessage(Component.text(" - " + rec.getName() + ": ", NamedTextColor.WHITE)
                    .append(Component.text(rec.getRole().getDisplayName(), c, TextDecoration.BOLD))
                    .append(Component.text(" [" + state + "]", rec.isAlive() ? NamedTextColor.GRAY : NamedTextColor.DARK_GRAY)));
        }
    }

    public void makeSpectator(Player player) {
        spectators.add(player.getUniqueId());
        specialItems.stripSpecialItems(player);
        player.setGameMode(GameMode.SPECTATOR);
        player.sendActionBar(Component.empty());
    }

    public void handleJoin(Player player) {
        if (!phase.isActive()) return;
        PlayerRecord record = records.get(player.getUniqueId());
        if (record != null) {
            record.setDisconnected(false);
            record.setName(player.getName());
            if (record.isAlive()) {
                record.resumeInnocentCountdown(System.currentTimeMillis());
                if (phase.isMeeting()) {
                    // Move back to a safe spot on the meeting circle
                    List<Location> spots = SafeLocationFinder.findUniqueCircleSpots(spawnCenter, settings.meetingCircleRadius(), 1);
                    player.teleport(spots.isEmpty() ? spawnCenter : spots.getFirst());
                } else {
                    Location pendingReturn = pendingReturnLocations.remove(player.getUniqueId());
                    if (pendingReturn != null) {
                        World world = gameWorld != null ? gameWorld : pendingReturn.getWorld();
                        player.teleport(SafeLocationFinder.clampInsideBorder(world, pendingReturn));
                    }
                }
            } else {
                makeSpectator(player);
            }
        } else {
            makeSpectator(player);
        }
        for (GameHooks hook : hooks) {
            hook.onPlayerJoined(player, isSpectator(player.getUniqueId()));
        }
    }

    public void handleQuit(Player player) {
        if (!phase.isActive()) return;
        if (impostorAbilities != null) {
            impostorAbilities.onPlayerQuit(player.getUniqueId());
        }
        if (trackerMenu != null) {
            trackerMenu.onPlayerQuit(player.getUniqueId());
        }
        PlayerRecord record = records.get(player.getUniqueId());
        if (record == null) return;

        long now = System.currentTimeMillis();
        record.setDisconnected(true);

        if (phase.isCombatPhase() && settings.combatLogKills() && record.isAlive() && record.isInCombat(now)) {
            if (isAnnounceDeaths()) {
                broadcast(Component.text(record.getName() + " logged out in combat and died ("
                        + record.getRole().getTeamLabel() + ").", NamedTextColor.RED));
            }
            eliminatePlayer(record, false, true);
            return;
        }

        record.pauseInnocentCountdown(now);
    }

    private void eliminateDisconnectedPlayers(String stageLabel) {
        for (PlayerRecord record : getLivingRecords()) {
            Player online = Bukkit.getPlayer(record.getUuid());
            if (online == null || !online.isOnline() || record.isDisconnected()) {
                if (isAnnounceDeaths()) {
                    broadcast(Component.text(record.getName() + " was disconnected when " + stageLabel
                            + " and died (" + record.getRole().getTeamLabel() + ").", NamedTextColor.RED));
                }
                eliminatePlayer(record, false, false);
                if (!phase.isActive()) return;
            }
        }
    }

    private void teleportLivingToCircle(List<PlayerRecord> living) {
        if (spawnCenter == null || living.isEmpty()) return;
        List<Location> spots = SafeLocationFinder.findUniqueCircleSpots(spawnCenter, settings.meetingCircleRadius(), living.size());
        for (int i = 0; i < living.size(); i++) {
            Player player = Bukkit.getPlayer(living.get(i).getUuid());
            if (player == null || !player.isOnline()) continue;
            Location spot = i < spots.size() ? spots.get(i) : spawnCenter;
            player.teleport(spot);
            player.setFallDistance(0f);
            player.setFireTicks(0);
        }
    }

    private void announceDeathsSinceLastMeeting() {
        List<PlayerRecord> pending = records.values().stream()
                .filter(PlayerRecord::isPendingDeathAnnouncement)
                .toList();
        for (PlayerRecord dead : pending) {
            dead.clearPendingDeathAnnouncement();
        }
        if (!isAnnounceDeaths()) {
            return;
        }
        if (pending.isEmpty()) {
            broadcast(Component.text("No one died since the last meeting.", NamedTextColor.GREEN));
            return;
        }
        broadcast(Component.text("Deaths since the last meeting:", NamedTextColor.RED));
        for (PlayerRecord dead : pending) {
            broadcast(Component.text(" - " + dead.getName() + " (" + dead.getRole().getTeamLabel() + ")", NamedTextColor.RED));
        }
    }

    private void restoreBorder() {
        if (borderSaved && gameWorld != null) {
            WorldBorder border = gameWorld.getWorldBorder();
            border.setCenter(originalBorderCenter);
            border.setSize(originalBorderSize);
            borderSaved = false;
        }
    }

    private void applyGameDifficulty() {
        savedDifficulties.clear();
        for (World w : Bukkit.getWorlds()) {
            Difficulty diff = w.getDifficulty();
            if (HungerRules.shouldOverridePeaceful(diff.name())) {
                savedDifficulties.put(w.getUID(), diff);
                w.setDifficulty(Difficulty.NORMAL);
            }
        }
        if (!savedDifficulties.isEmpty()) {
            plugin.getLogger().info("Temporarily switched " + savedDifficulties.size()
                    + " Peaceful world(s) to Normal so hunger drains normally during the game.");
        }
    }

    private void restoreDifficulties() {
        for (Map.Entry<UUID, Difficulty> entry : savedDifficulties.entrySet()) {
            World w = Bukkit.getWorld(entry.getKey());
            if (w != null) {
                w.setDifficulty(entry.getValue());
            }
        }
        savedDifficulties.clear();
    }

    private void clearHeadLabels() {
        for (TextDisplay label : headLabels) {
            if (label != null && label.isValid()) {
                label.remove();
            }
        }
        headLabels.clear();
    }

    private void clearVoteLabels() {
        for (TextDisplay label : voteLabels) {
            if (label != null && label.isValid()) {
                label.remove();
            }
        }
        voteLabels.clear();
    }

    private GameSettings buildSettings(boolean testMode) {
        return new GameSettings(
                testMode,
                false,
                testMode ? config.getTestGraceSeconds() : config.getGraceMinutes() * 60L,
                testMode ? config.getTestKillerCooldownSeconds() : config.getKillerCooldownMinutes() * 60L,
                testMode ? config.getTestInnocentCountdownSeconds() : config.getInnocentCountdownMinutes() * 60L,
                config.getCombatTagSeconds(),
                testMode ? config.getTestMeetingIntervalSeconds() : config.getMeetingIntervalMinutes() * 60L,
                testMode ? config.getTestDiscussionSeconds() : config.getDiscussionSeconds(),
                testMode ? config.getTestVoteSeconds() : config.getVoteSeconds(),
                testMode ? config.getTestFinalHuntSeconds() : config.getFinalHuntMinutes() * 60L,
                testMode ? config.getTestShowdownSeconds() : config.getShowdownSeconds(),
                config.getBorderStart(),
                config.getBorderEnd(),
                config.getBorderShrinkMinutes() * 60L,
                config.getMeetingCircleRadius(),
                config.getKillerCount(),
                config.getBossCount(),
                config.getSaboteurCount(),
                config.getSneakyCount(),
                config.getDetectiveCount(),
                config.getDoctorCount(),
                config.getScientistCount(),
                config.getTrackerCount(),
                config.getVigilanteCount(),
                config.getDetectiveReveals(),
                config.getDoctorShields(),
                config.getVigilanteKills(),
                config.getSneakyDurationSeconds(),
                config.getSneakyCooldownSeconds(),
                config.getTrackerDurationSeconds(),
                config.getTrackerCooldownSeconds(),
                config.getScatterCooldownSeconds(),
                config.getLightsOutSeconds(),
                config.getKillerDamageMultiplier(),
                config.getGraceBlockMode() == PluginConfig.GraceBlockMode.ALL,
                config.isMeetingShieldPopTeleport(),
                config.isAnnounceDeaths(),
                config.isDiscussionChatEnabled(),
                config.isVoteVoiceEnabled(),
                config.getVoteMode() == PluginConfig.VoteMode.PUBLIC,
                config.isMeetingDisconnectKills(),
                config.isCombatLogKills(),
                config.isMeetingFreezeEnabled(),
                config.isNetherEnabled(),
                config.isEndEnabled(),
                config.isDropsEnabled(),
                config.isInvestigateEnabled(),
                config.isScatterEnabled()
        );
    }

    private GameSettings buildAutoSettings(AutoConfigTable.Row row) {
        return new GameSettings(
                false,
                true,
                row.graceMinutes() * 60L,
                AutoConfigTable.SHARED_KILLER_COOLDOWN_MINUTES * 60L,
                AutoConfigTable.SHARED_INNOCENT_COUNTDOWN_MINUTES * 60L,
                config.getCombatTagSeconds(),
                row.meetingIntervalMinutes() * 60L,
                row.discussionSeconds(),
                row.voteSeconds(),
                AutoConfigTable.SHARED_FINAL_HUNT_MINUTES * 60L,
                AutoConfigTable.SHARED_SHOWDOWN_SECONDS,
                row.borderStart(),
                row.borderEnd(),
                row.borderShrinkMinutes() * 60L,
                config.getMeetingCircleRadius(),
                row.impostors(),
                row.boss(),
                row.saboteur(),
                row.sneaky(),
                row.detectives(),
                row.doctors(),
                row.scientists(),
                row.trackers(),
                row.vigilantes(),
                row.reveals(),
                row.shields(),
                config.getVigilanteKills(),
                AutoConfigTable.SHARED_SNEAKY_DURATION_SECONDS,
                AutoConfigTable.SHARED_SNEAKY_COOLDOWN_SECONDS,
                AutoConfigTable.SHARED_TRACKER_DURATION_SECONDS,
                AutoConfigTable.SHARED_TRACKER_COOLDOWN_SECONDS,
                AutoConfigTable.SHARED_SCATTER_COOLDOWN_SECONDS,
                AutoConfigTable.SHARED_LIGHTS_OUT_SECONDS,
                AutoConfigTable.SHARED_KILLER_DAMAGE_MULTIPLIER,
                config.getGraceBlockMode() == PluginConfig.GraceBlockMode.ALL,
                config.isMeetingShieldPopTeleport(),
                config.isAnnounceDeaths(),
                config.isDiscussionChatEnabled(),
                config.isVoteVoiceEnabled(),
                config.getVoteMode() == PluginConfig.VoteMode.PUBLIC,
                config.isMeetingDisconnectKills(),
                config.isCombatLogKills(),
                config.isMeetingFreezeEnabled(),
                config.isNetherEnabled(),
                config.isEndEnabled(),
                config.isDropsEnabled(),
                config.isInvestigateEnabled(),
                config.isScatterEnabled()
        );
    }

    public void broadcast(Component message) {
        Bukkit.getServer().sendMessage(message);
    }

    public static String formatDuration(long totalSeconds) {
        long s = Math.max(0, totalSeconds);
        long mins = s / 60;
        long secs = s % 60;
        if (mins > 0) {
            return secs == 0 ? mins + "m" : mins + "m " + secs + "s";
        }
        return secs + "s";
    }
}
