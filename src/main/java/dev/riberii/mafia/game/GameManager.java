package dev.riberii.mafia.game;

import dev.riberii.mafia.config.PluginConfig;
import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.Role;
import dev.riberii.mafia.core.RoleAllocator;
import dev.riberii.mafia.core.ShieldRules;
import dev.riberii.mafia.core.VoteTally;
import dev.riberii.mafia.core.WinChecker;
import dev.riberii.mafia.core.WinResult;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;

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
    private final List<GameHooks> hooks = new ArrayList<>();
    private RevealManager revealManager;

    private GamePhase phase = GamePhase.IDLE;
    private GameSettings settings;
    private final Map<UUID, PlayerRecord> records = new LinkedHashMap<>();
    private final ShieldRules shields = new ShieldRules();
    private final VoteTally voteTally = new VoteTally();
    private final Map<UUID, Location> savedPreMeetingLocations = new HashMap<>();
    private final Map<UUID, Location> pendingReturnLocations = new HashMap<>();
    private final Set<UUID> spectators = new HashSet<>();
    private final List<TextDisplay> headLabels = new ArrayList<>();

    private long phaseEndMs = 0L;
    private long nextMeetingMs = 0L;
    private BukkitTask tickerTask;

    private World gameWorld;
    private Location spawnCenter;
    private double originalBorderSize;
    private Location originalBorderCenter;
    private boolean borderSaved = false;

    public GameManager(JavaPlugin plugin, PluginConfig config, SoundHelper sounds) {
        this.plugin = plugin;
        this.config = config;
        this.sounds = sounds;
    }

    public void addHook(GameHooks hook) {
        hooks.add(hook);
    }

    public void setRevealManager(RevealManager revealManager) {
        this.revealManager = revealManager;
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
        return config.isAnnounceDeaths();
    }

    public boolean isDiscussionChatEnabled() {
        return config.isDiscussionChatEnabled();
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

    public String startGame(boolean testMode) {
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

        GameSettings newSettings = buildSettings(testMode);
        RoleAllocator.ValidationResult validation = RoleAllocator.validate(
                participantUuids.size(),
                newSettings.killerCount(),
                newSettings.detectiveCount(),
                newSettings.doctorCount(),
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
        this.spawnCenter = spawn.clone();
        this.gameWorld = spawn.getWorld();
        this.records.clear();
        this.shields.clear();
        this.voteTally.clear();
        this.savedPreMeetingLocations.clear();
        this.pendingReturnLocations.clear();
        this.spectators.clear();
        clearHeadLabels();

        Map<UUID, Role> assigned = RoleAllocator.assign(
                participantUuids,
                newSettings.killerCount(),
                newSettings.detectiveCount(),
                newSettings.doctorCount(),
                new Random()
        );

        for (UUID uuid : participantUuids) {
            Player player = Bukkit.getPlayer(uuid);
            String name = player != null ? player.getName() : configured.getOrDefault(uuid, uuid.toString());
            Role role = assigned.get(uuid);
            PlayerRecord record = new PlayerRecord(uuid, name, role,
                    role == Role.DETECTIVE ? newSettings.detectiveReveals() : 0);
            records.put(uuid, record);
            if (role == Role.DOCTOR) {
                shields.registerDoctor(uuid, newSettings.doctorShields());
            }
        }

        // Save and apply world border
        WorldBorder border = gameWorld.getWorldBorder();
        this.originalBorderSize = border.getSize();
        this.originalBorderCenter = border.getCenter().clone();
        this.borderSaved = true;
        border.setCenter(spawnCenter);
        border.setSize(newSettings.borderStart());
        border.changeSize(newSettings.borderEnd(), newSettings.borderShrinkSeconds() * 20L);

        // Prepare participants and non-listed spectators
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerRecord record = records.get(player.getUniqueId());
            if (record != null) {
                prepareParticipant(player, record);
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
        }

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

    public boolean skipCurrentPhase() {
        if (!phase.isActive()) return false;
        long now = System.currentTimeMillis();
        switch (phase) {
            case GRACE -> enterSurvival(now);
            case SURVIVAL -> startMeeting(now);
            case DISCUSSION -> startVote(now);
            case VOTE -> finishVoteAndMeeting(now);
            default -> { return false; }
        }
        return true;
    }

    public boolean callMeetingNow() {
        if (phase != GamePhase.GRACE && phase != GamePhase.SURVIVAL) {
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

        GamePhase old = phase;
        phase = GamePhase.IDLE;

        for (GameHooks hook : hooks) {
            hook.onGameStopped();
        }

        restoreBorder();
        clearHeadLabels();

        // Restore all players safely out of spectator/effects/titles
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.clearTitle();
            player.sendActionBar(Component.empty());
            if (spectators.contains(player.getUniqueId()) || (records.containsKey(player.getUniqueId()) && !records.get(player.getUniqueId()).isAlive())) {
                player.setGameMode(GameMode.SURVIVAL);
            }
        }

        records.clear();
        shields.clear();
        voteTally.clear();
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
        // Any player disconnected when discussion starts dies automatically
        eliminateDisconnectedPlayers("discussion started");
        if (!phase.isActive() || checkAndHandleWin()) {
            return;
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
                + (config.isDiscussionChatEnabled()
                    ? "Voice and text chat are open for living players."
                    : "Voice chat is open for living players. (Text chat is off.)"),
                NamedTextColor.YELLOW));
    }

    private void startVote(long now) {
        // Any player disconnected when voting starts dies automatically
        eliminateDisconnectedPlayers("voting started");
        if (!phase.isActive() || checkAndHandleWin()) {
            return;
        }

        voteTally.clear();
        setPhase(GamePhase.VOTE, now + settings.voteSeconds() * 1000L);
        broadcast(Component.text("Voting (" + formatDuration(settings.voteSeconds())
                + "): Use /vote to choose a player or skip. Votes are anonymous and can be changed until time ends.", NamedTextColor.GOLD));
    }

    private void finishVoteAndMeeting(long now) {
        setPhase(GamePhase.TALLY, now);

        for (GameHooks hook : hooks) {
            hook.onVotePhaseEnded();
        }

        // First tally votes among living participants
        List<UUID> eligible = getLivingRecords().stream().map(PlayerRecord::getUuid).toList();
        VoteTally.TallyResult result = voteTally.tally(eligible, eligible);

        broadcast(Component.text("=== VOTE RESULTS ===", NamedTextColor.GOLD, TextDecoration.BOLD));
        for (Map.Entry<UUID, Integer> entry : result.countsByTarget().entrySet()) {
            PlayerRecord target = records.get(entry.getKey());
            String name = target != null ? target.getName() : entry.getKey().toString();
            broadcast(Component.text(" - " + name + ": " + entry.getValue(), NamedTextColor.WHITE));
        }
        broadcast(Component.text(" - Skip: " + result.skipCount(), NamedTextColor.GRAY));

        if (result.electedTarget().isPresent()) {
            PlayerRecord elected = records.get(result.electedTarget().get());
            if (elected != null && elected.isAlive()) {
                if (config.isAnnounceDeaths()) {
                    broadcast(Component.text(elected.getName() + " was voted out! They were "
                            + elected.getRole().getTeamLabel() + ".", NamedTextColor.RED));
                } else {
                    broadcast(Component.text(elected.getName() + " was voted out.", NamedTextColor.RED));
                }
                // Shield does NOT block a vote-out
                eliminatePlayer(elected, false, true);
            }
        } else if (result.tied()) {
            broadcast(Component.text("The vote tied. Nobody was voted out.", NamedTextColor.YELLOW));
        } else {
            broadcast(Component.text("Skip won. Nobody was voted out.", NamedTextColor.YELLOW));
        }

        // Any player disconnected when voting ends dies automatically
        eliminateDisconnectedPlayers("voting ended");

        for (GameHooks hook : hooks) {
            hook.onMeetingEnded();
        }

        if (!phase.isActive() || checkAndHandleWin()) {
            return;
        }

        // Return surviving living players to saved pre-meeting locations (clamped inside border).
        // If a player is disconnected when the meeting ends, they keep their role/state and return on rejoin.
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

        nextMeetingMs = now + settings.meetingIntervalSeconds() * 1000L;
        setPhase(GamePhase.SURVIVAL, nextMeetingMs);
        broadcast(Component.text("Survivors returned to their positions. Next meeting in "
                + formatDuration(settings.meetingIntervalSeconds()) + ".", NamedTextColor.GREEN));
    }

    // --- Elimination / Shield Pop / Win check ---

    /**
     * Permanently eliminates a player, spawns their head + floating name label if online,
     * drops normal inventory (handled by death event if from damage, or manually for countdown/vote-out),
     * clears doctor shields if doctor, plays global wither spawn sound, and checks win condition.
     */
    public void eliminatePlayer(PlayerRecord record, boolean announceAtNextMeeting, boolean dropItemsIfAliveOnline) {
        if (record == null || !record.isAlive()) return;
        record.markDead(announceAtNextMeeting);
        spectators.add(record.getUuid());

        // Clear shields if a doctor dies (silently — players aren't told about shield status until saved)
        if (record.getRole() == Role.DOCTOR) {
            shields.onDoctorDied(record.getUuid());
        } else {
            shields.popShield(record.getUuid());
        }

        Player player = Bukkit.getPlayer(record.getUuid());
        if (player != null && player.isOnline()) {
            if (dropItemsIfAliveOnline) {
                Location loc = player.getLocation();
                for (ItemStack item : player.getInventory().getContents()) {
                    if (item != null && !item.getType().isAir()) {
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
            display.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            display.setPersistent(false);
            display.setSeeThrough(false);
        });
        headLabels.add(label);
    }

    public boolean checkAndHandleWin() {
        if (!phase.isActive()) return false;
        Optional<WinResult> result = WinChecker.check(records.values());
        if (result.isEmpty()) return false;

        WinResult win = result.get();
        broadcast(Component.text("=== GAME OVER ===", NamedTextColor.GOLD, TextDecoration.BOLD));
        broadcast(Component.text(win.getMessage(), NamedTextColor.AQUA, TextDecoration.BOLD));
        // Reveal roles summary at end of game
        for (PlayerRecord record : records.values()) {
            broadcast(Component.text(" - " + record.getName() + ": " + record.getRole().getDisplayName()
                    + (record.isAlive() ? " (alive)" : " (dead)"),
                    record.getRole().isKiller() ? NamedTextColor.RED : NamedTextColor.GREEN));
        }
        stopGame(null);
        return true;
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

            // 2. Phase timer checks
            if (phase == GamePhase.GRACE && now >= phaseEndMs) {
                enterSurvival(now);
            } else if (phase == GamePhase.SURVIVAL && now >= phaseEndMs) {
                startMeeting(now);
            } else if (phase == GamePhase.DISCUSSION && now >= phaseEndMs) {
                startVote(now);
            } else if (phase == GamePhase.VOTE && now >= phaseEndMs) {
                finishVoteAndMeeting(now);
            }

            for (GameHooks hook : hooks) {
                hook.onTick(now);
            }
        }, 20L, 20L);
    }

    // --- Helpers ---

    private void prepareParticipant(Player player, PlayerRecord record) {
        player.setGameMode(GameMode.SURVIVAL);
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.getInventory().setItemInOffHand(null);
        player.setHealth(20.0);
        player.setFoodLevel(20);
        player.setSaturation(20f);
        player.setFireTicks(0);
        player.setFallDistance(0f);
        player.setExp(0f);
        player.setLevel(0);
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        player.teleport(spawnCenter);

        Role role = record.getRole();
        NamedTextColor color = switch (role) {
            case KILLER -> NamedTextColor.RED;
            case DETECTIVE -> NamedTextColor.AQUA;
            case DOCTOR -> NamedTextColor.GREEN;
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

        if (role == Role.DETECTIVE) {
            giveDetectiveBook(player);
        }
    }

    private void giveDetectiveBook(Player player) {
        ItemStack book = new ItemStack(Material.WRITABLE_BOOK);
        if (book.getItemMeta() instanceof BookMeta meta) {
            meta.displayName(Component.text("Detective Notebook", NamedTextColor.AQUA, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("Right-click a living player to reveal their role.", NamedTextColor.GRAY)
                            .decoration(TextDecoration.ITALIC, false),
                    Component.text("Reveals remaining: " + settings.detectiveReveals(), NamedTextColor.YELLOW)
                            .decoration(TextDecoration.ITALIC, false)
            ));
            book.setItemMeta(meta);
        }
        if (revealManager != null) {
            revealManager.tagDetectiveBook(book);
        }
        // Place in main inventory (slot 9+) instead of the hotbar (0-8) so it isn't accidentally shown
        int targetSlot = -1;
        for (int slot = 9; slot <= 35; slot++) {
            ItemStack existing = player.getInventory().getItem(slot);
            if (existing == null || existing.getType().isAir()) {
                targetSlot = slot;
                break;
            }
        }
        if (targetSlot >= 0) {
            player.getInventory().setItem(targetSlot, book);
        } else {
            player.getInventory().addItem(book);
        }
    }

    private String roleSubtitle(Role role) {
        return switch (role) {
            case KILLER -> "Eliminate innocents. Cooldown applies after each kill.";
            case DETECTIVE -> "Right-click a player with your book to reveal their role.";
            case DOCTOR -> "Use /shield to protect players and /vitals for vital signs.";
            case INNOCENT -> "Survive and uncover the killers at meetings.";
        };
    }

    public void makeSpectator(Player player) {
        spectators.add(player.getUniqueId());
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
                Location pendingReturn = pendingReturnLocations.remove(player.getUniqueId());
                if (pendingReturn != null) {
                    World world = gameWorld != null ? gameWorld : pendingReturn.getWorld();
                    player.teleport(SafeLocationFinder.clampInsideBorder(world, pendingReturn));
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
        PlayerRecord record = records.get(player.getUniqueId());
        if (record == null) return;

        long now = System.currentTimeMillis();
        record.setDisconnected(true);

        // Combat logging: logging out while tagged in combat during survival kills the player automatically
        if (phase == GamePhase.SURVIVAL && record.isAlive() && record.isInCombat(now)) {
            if (config.isAnnounceDeaths()) {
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
                if (config.isAnnounceDeaths()) {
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
        double radius = settings.meetingCircleRadius();
        int count = living.size();
        for (int i = 0; i < count; i++) {
            Player player = Bukkit.getPlayer(living.get(i).getUuid());
            if (player == null || !player.isOnline()) continue;
            double angle = (2.0 * Math.PI * i) / count;
            double x = spawnCenter.getX() + radius * Math.cos(angle);
            double z = spawnCenter.getZ() + radius * Math.sin(angle);
            Location spot = new Location(spawnCenter.getWorld(), x, spawnCenter.getY(), z);
            // Face the center of the circle
            double dx = spawnCenter.getX() - x;
            double dz = spawnCenter.getZ() - z;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            spot.setYaw(yaw);
            spot.setPitch(0f);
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
        if (!config.isAnnounceDeaths()) {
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

    private void clearHeadLabels() {
        for (TextDisplay label : headLabels) {
            if (label != null && label.isValid()) {
                label.remove();
            }
        }
        headLabels.clear();
    }

    private GameSettings buildSettings(boolean testMode) {
        return new GameSettings(
                testMode,
                testMode ? config.getTestGraceSeconds() : config.getGraceMinutes() * 60L,
                testMode ? config.getTestKillerCooldownSeconds() : config.getKillerCooldownMinutes() * 60L,
                testMode ? config.getTestInnocentCountdownSeconds() : config.getInnocentCountdownMinutes() * 60L,
                config.getCombatTagSeconds(),
                testMode ? config.getTestMeetingIntervalSeconds() : config.getMeetingIntervalMinutes() * 60L,
                testMode ? config.getTestDiscussionSeconds() : config.getDiscussionSeconds(),
                testMode ? config.getTestVoteSeconds() : config.getVoteSeconds(),
                config.getBorderStart(),
                config.getBorderEnd(),
                config.getBorderShrinkMinutes() * 60L,
                config.getMeetingCircleRadius(),
                config.getKillerCount(),
                config.getDetectiveCount(),
                config.getDoctorCount(),
                config.getDetectiveReveals(),
                config.getDoctorShields(),
                config.getGraceBlockMode() == PluginConfig.GraceBlockMode.ALL,
                config.isMeetingShieldPopTeleport(),
                config.isAnnounceDeaths(),
                config.isDiscussionChatEnabled()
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
