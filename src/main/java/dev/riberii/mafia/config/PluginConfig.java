package dev.riberii.mafia.config;

import dev.riberii.mafia.core.AutoConfigTable;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class PluginConfig {

    public enum GraceBlockMode {
        PVP,
        ALL;

        public static GraceBlockMode parse(String value) {
            if (value == null) return ALL;
            return switch (value.toLowerCase(Locale.ROOT)) {
                case "all" -> ALL;
                case "pvp" -> PVP;
                default -> null;
            };
        }
    }

    public enum VoteMode {
        PUBLIC,
        ANONYMOUS;

        public static VoteMode parse(String value) {
            if (value == null) return PUBLIC;
            return switch (value.toLowerCase(Locale.ROOT)) {
                case "public" -> PUBLIC;
                case "anonymous" -> ANONYMOUS;
                default -> null;
            };
        }
    }

    private static final int CURRENT_CONFIG_VERSION = 8;

    private final JavaPlugin plugin;
    private final Map<UUID, String> players = new LinkedHashMap<>();

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.saveDefaultConfig();
        reload();
        migrateIfNeeded();
    }

    private void backupConfigFile(int fromVersion) {
        File configFile = new File(plugin.getDataFolder(), "config.yml");
        if (!configFile.exists()) return;
        File backup = new File(plugin.getDataFolder(), "config.yml.bak-v" + fromVersion + "-" + System.currentTimeMillis());
        try {
            Files.copy(configFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().info("Backed up config.yml to " + backup.getName());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not back up config.yml: " + e.getMessage());
        }
    }

    private void migrateIfNeeded() {
        FileConfiguration cfg = config();
        int version = cfg.getInt("config-version", 1);
        if (version >= CURRENT_CONFIG_VERSION) return;

        backupConfigFile(version);

        if (version < 4) {
            if (!cfg.contains("grace-block-mode")) cfg.set("grace-block-mode", "all");
            if (!cfg.contains("roles.scientist")) cfg.set("roles.scientist", 1);
            if (!cfg.contains("roles.vigilante")) cfg.set("roles.vigilante", 0);
            if (!cfg.contains("abilities.vigilante-kills")) cfg.set("abilities.vigilante-kills", 1);
            if (!cfg.contains("vote-mode")) cfg.set("vote-mode", "public");
            if (!cfg.contains("vote-voice")) cfg.set("vote-voice", true);
            if (!cfg.contains("meeting-dc-kills")) cfg.set("meeting-dc-kills", false);
            if (!cfg.contains("combat-log-kills")) cfg.set("combat-log-kills", true);
            if (!cfg.contains("dimensions.nether")) cfg.set("dimensions.nether", false);
            if (!cfg.contains("dimensions.end")) cfg.set("dimensions.end", false);
            if (!cfg.contains("generated-world")) cfg.set("generated-world", "");
            if (!cfg.contains("owned-generated-worlds")) cfg.set("owned-generated-worlds", new ArrayList<>());
            if (!cfg.contains("discussion-chat")) cfg.set("discussion-chat", true);
            if (!cfg.contains("timers.combat-tag-seconds")) cfg.set("timers.combat-tag-seconds", 15);
            if (!cfg.contains("announce-deaths")) cfg.set("announce-deaths", false);
            if (!cfg.contains("abilities.doctor-shields")) cfg.set("abilities.doctor-shields", 2);
        }

        if (version < 6) {
            cfg.set("timers.killer-cooldown-minutes", 0);
            cfg.set("test-timers.killer-cooldown-seconds", 0);
            cfg.set("timers.innocent-countdown-minutes", 1);
            if (!cfg.contains("roles.boss")) cfg.set("roles.boss", 1);
            if (!cfg.contains("roles.sneaky")) cfg.set("roles.sneaky", 1);
            if (!cfg.contains("abilities.sneaky-duration-seconds")) cfg.set("abilities.sneaky-duration-seconds", 20);
            if (!cfg.contains("abilities.sneaky-cooldown-seconds")) cfg.set("abilities.sneaky-cooldown-seconds", 180);
            if (!cfg.contains("abilities.lights-out-seconds")) cfg.set("abilities.lights-out-seconds", 15);
            if (!cfg.contains("killer-damage-multiplier")) cfg.set("killer-damage-multiplier", 1.25);
            if (!cfg.contains("meeting-freeze")) cfg.set("meeting-freeze", true);
            cfg.set("auto-tiers", null);
            if (!cfg.contains("auto-table")) {
                writeDefaultAutoTable(cfg);
            }
        }

        if (version < 7) {
            // Remove deprecated meeting-reveal key (role items are always blocked during meetings)
            if (cfg.contains("meeting-reveal")) {
                cfg.set("meeting-reveal", null);
            }
            if (!cfg.contains("roles.tracker")) cfg.set("roles.tracker", 1);
            if (!cfg.contains("abilities.tracker-duration-seconds")) cfg.set("abilities.tracker-duration-seconds", 10);
            if (!cfg.contains("abilities.tracker-cooldown-seconds")) cfg.set("abilities.tracker-cooldown-seconds", 90);
            if (!cfg.contains("timers.final-hunt-minutes")) cfg.set("timers.final-hunt-minutes", 3);
            if (!cfg.contains("timers.showdown-seconds")) cfg.set("timers.showdown-seconds", 60);
            if (!cfg.contains("test-timers.final-hunt-seconds")) cfg.set("test-timers.final-hunt-seconds", 30);
            if (!cfg.contains("test-timers.showdown-seconds")) cfg.set("test-timers.showdown-seconds", 20);

            // Preserve all existing user edits in auto-table; only add missing tracker & vigilante keys
            ConfigurationSection autoSection = cfg.getConfigurationSection("auto-table");
            if (autoSection == null) {
                writeDefaultAutoTable(cfg);
            } else {
                for (int count = AutoConfigTable.MIN_AUTO_PLAYERS; count <= AutoConfigTable.MAX_AUTO_PLAYERS; count++) {
                    String base = "auto-table." + count;
                    if (!cfg.isConfigurationSection(base)) {
                        AutoConfigTable.Row r = AutoConfigTable.DEFAULT_TABLE.get(count);
                        if (r != null) writeAutoRow(cfg, base, r);
                    } else {
                        if (!cfg.contains(base + ".tracker")) {
                            cfg.set(base + ".tracker", AutoConfigTable.defaultTrackersFor(count));
                        }
                        if (!cfg.contains(base + ".vigilante")) {
                            cfg.set(base + ".vigilante", AutoConfigTable.defaultVigilantesFor(count));
                        }
                    }
                }
            }
            plugin.getLogger().info("Migrated config.yml to v7: added Tracker role, Final Hunt/Showdown timers, auto-table tracker & vigilante entries, removed meeting-reveal.");
        }

        if (version < 8) {
            if (!cfg.contains("roles.saboteur")) cfg.set("roles.saboteur", 1);
            if (!cfg.contains("abilities.scatter-cooldown-seconds")) cfg.set("abilities.scatter-cooldown-seconds", 300);
            if (!cfg.contains("features.drops")) cfg.set("features.drops", true);
            if (!cfg.contains("features.investigate")) cfg.set("features.investigate", true);
            if (!cfg.contains("features.scatter")) cfg.set("features.scatter", true);

            // Manual border defaults updated to the 12-player formula (450 -> 78 in 18m)
            cfg.set("border.start", 450);
            cfg.set("border.end", 78);
            cfg.set("border.shrink-minutes", 18);

            // Update auto-table border formula & add saboteur: 1 while preserving unrelated user edits
            ConfigurationSection autoSection = cfg.getConfigurationSection("auto-table");
            if (autoSection == null) {
                writeDefaultAutoTable(cfg);
            } else {
                for (int count = AutoConfigTable.MIN_AUTO_PLAYERS; count <= AutoConfigTable.MAX_AUTO_PLAYERS; count++) {
                    String base = "auto-table." + count;
                    if (!cfg.isConfigurationSection(base)) {
                        AutoConfigTable.Row r = AutoConfigTable.DEFAULT_TABLE.get(count);
                        if (r != null) writeAutoRow(cfg, base, r);
                    } else {
                        if (!cfg.contains(base + ".saboteur")) {
                            cfg.set(base + ".saboteur", 1);
                        }
                        cfg.set(base + ".border-start", AutoConfigTable.borderStartFor(count));
                        cfg.set(base + ".border-end", AutoConfigTable.borderEndFor(count));
                        cfg.set(base + ".border-shrink-minutes", AutoConfigTable.borderShrinkMinutesFor(count));
                    }
                }
            }
            plugin.getLogger().info("Migrated config.yml to v8: added Saboteur role, Scatter Charge, feature flags, and updated border formula.");
        }

        cfg.set("config-version", CURRENT_CONFIG_VERSION);
        plugin.saveConfig();
    }

    private void writeDefaultAutoTable(FileConfiguration cfg) {
        cfg.set("auto-table", null);
        for (AutoConfigTable.Row r : AutoConfigTable.DEFAULT_TABLE.values()) {
            writeAutoRow(cfg, "auto-table." + r.players(), r);
        }
    }

    private void writeAutoRow(FileConfiguration cfg, String base, AutoConfigTable.Row r) {
        cfg.set(base + ".impostors", r.impostors());
        cfg.set(base + ".boss", r.boss());
        cfg.set(base + ".saboteur", r.saboteur());
        cfg.set(base + ".sneaky", r.sneaky());
        cfg.set(base + ".detectives", r.detectives());
        cfg.set(base + ".doctors", r.doctors());
        cfg.set(base + ".scientists", r.scientists());
        cfg.set(base + ".tracker", r.trackers());
        cfg.set(base + ".vigilante", r.vigilantes());
        cfg.set(base + ".reveals", r.reveals());
        cfg.set(base + ".shields", r.shields());
        cfg.set(base + ".border-start", r.borderStart());
        cfg.set(base + ".border-end", r.borderEnd());
        cfg.set(base + ".border-shrink-minutes", r.borderShrinkMinutes());
        cfg.set(base + ".grace-minutes", r.graceMinutes());
        cfg.set(base + ".meeting-interval-minutes", r.meetingIntervalMinutes());
        cfg.set(base + ".discussion-seconds", r.discussionSeconds());
        cfg.set(base + ".vote-seconds", r.voteSeconds());
    }

    public Map<Integer, AutoConfigTable.Row> getAutoTable() {
        ConfigurationSection section = config().getConfigurationSection("auto-table");
        if (section == null) {
            return AutoConfigTable.DEFAULT_TABLE;
        }
        Map<Integer, AutoConfigTable.Row> result = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            int count;
            try {
                count = Integer.parseInt(key);
            } catch (NumberFormatException ignored) {
                continue;
            }
            ConfigurationSection t = section.getConfigurationSection(key);
            if (t == null) continue;
            int impostors = t.getInt("impostors", 1);
            int boss = t.getInt("boss", Math.min(1, impostors));
            int saboteur = Math.max(0, Math.min(1, t.getInt("saboteur", 1)));
            int sneaky = t.getInt("sneaky", 0);
            int normal = Math.max(0, impostors - boss - saboteur - sneaky);
            int trackers = t.getInt("tracker", AutoConfigTable.defaultTrackersFor(count));
            int vigilantes = t.getInt("vigilante", AutoConfigTable.defaultVigilantesFor(count));
            result.put(count, new AutoConfigTable.Row(
                    count,
                    impostors,
                    normal,
                    boss,
                    saboteur,
                    sneaky,
                    t.getInt("detectives", 1),
                    t.getInt("doctors", 1),
                    t.getInt("scientists", 0),
                    Math.max(0, trackers),
                    Math.max(0, vigilantes),
                    t.getInt("reveals", 1),
                    t.getInt("shields", 2),
                    t.getDouble("border-start", AutoConfigTable.borderStartFor(count)),
                    t.getDouble("border-end", AutoConfigTable.borderEndFor(count)),
                    t.getInt("border-shrink-minutes", AutoConfigTable.borderShrinkMinutesFor(count)),
                    t.getInt("grace-minutes", 3),
                    t.getInt("meeting-interval-minutes", 7),
                    t.getInt("discussion-seconds", 90),
                    t.getInt("vote-seconds", 45)
            ));
        }
        return result.isEmpty() ? AutoConfigTable.DEFAULT_TABLE : result;
    }

    /**
     * Copies a row from {@code auto-table} (6..30) into manual settings and saves config.yml.
     * Leaves combat tag, toggles, dimensions, spawn, sounds, test timers, player list, and auto-table untouched.
     */
    public Optional<AutoConfigTable.Row> loadAutoRowIntoManual(int playerCount) {
        Optional<AutoConfigTable.Row> rowOpt = AutoConfigTable.select(playerCount, getAutoTable());
        if (rowOpt.isEmpty()) return Optional.empty();
        AutoConfigTable.Row r = rowOpt.get();

        FileConfiguration cfg = config();
        cfg.set("roles.killer", r.impostors());
        cfg.set("roles.boss", r.boss());
        cfg.set("roles.saboteur", r.saboteur());
        cfg.set("roles.sneaky", r.sneaky());
        cfg.set("roles.detective", r.detectives());
        cfg.set("roles.doctor", r.doctors());
        cfg.set("roles.scientist", r.scientists());
        cfg.set("roles.tracker", r.trackers());
        cfg.set("roles.vigilante", r.vigilantes());

        cfg.set("abilities.detective-reveals", r.reveals());
        cfg.set("abilities.doctor-shields", r.shields());
        cfg.set("abilities.lights-out-seconds", AutoConfigTable.SHARED_LIGHTS_OUT_SECONDS);
        cfg.set("abilities.sneaky-duration-seconds", AutoConfigTable.SHARED_SNEAKY_DURATION_SECONDS);
        cfg.set("abilities.sneaky-cooldown-seconds", AutoConfigTable.SHARED_SNEAKY_COOLDOWN_SECONDS);
        cfg.set("abilities.tracker-duration-seconds", AutoConfigTable.SHARED_TRACKER_DURATION_SECONDS);
        cfg.set("abilities.tracker-cooldown-seconds", AutoConfigTable.SHARED_TRACKER_COOLDOWN_SECONDS);
        cfg.set("abilities.scatter-cooldown-seconds", AutoConfigTable.SHARED_SCATTER_COOLDOWN_SECONDS);

        cfg.set("border.start", r.borderStart());
        cfg.set("border.end", r.borderEnd());
        cfg.set("border.shrink-minutes", r.borderShrinkMinutes());

        cfg.set("timers.grace-minutes", r.graceMinutes());
        cfg.set("timers.meeting-interval-minutes", r.meetingIntervalMinutes());
        cfg.set("timers.discussion-seconds", r.discussionSeconds());
        cfg.set("timers.vote-seconds", r.voteSeconds());
        cfg.set("timers.killer-cooldown-minutes", AutoConfigTable.SHARED_KILLER_COOLDOWN_MINUTES);
        cfg.set("timers.innocent-countdown-minutes", AutoConfigTable.SHARED_INNOCENT_COUNTDOWN_MINUTES);
        cfg.set("timers.final-hunt-minutes", AutoConfigTable.SHARED_FINAL_HUNT_MINUTES);
        cfg.set("timers.showdown-seconds", AutoConfigTable.SHARED_SHOWDOWN_SECONDS);

        cfg.set("killer-damage-multiplier", AutoConfigTable.SHARED_KILLER_DAMAGE_MULTIPLIER);

        plugin.saveConfig();
        return Optional.of(r);
    }

    public void reload() {
        plugin.reloadConfig();
        players.clear();
        ConfigurationSection section = config().getConfigurationSection("players");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    String name = section.getString(key, key);
                    players.put(uuid, name);
                } catch (IllegalArgumentException ignored) {
                    plugin.getLogger().warning("Skipping invalid UUID in config players: " + key);
                }
            }
        }
    }

    public void save() {
        config().set("players", null);
        for (Map.Entry<UUID, String> entry : players.entrySet()) {
            config().set("players." + entry.getKey(), entry.getValue());
        }
        plugin.saveConfig();
    }

    private FileConfiguration config() {
        return plugin.getConfig();
    }

    // --- Players ---

    public Map<UUID, String> getPlayers() {
        return Collections.unmodifiableMap(players);
    }

    public boolean addPlayer(UUID uuid, String name) {
        String prev = players.put(uuid, name);
        save();
        return prev == null;
    }

    public boolean removePlayer(UUID uuid) {
        boolean removed = players.remove(uuid) != null;
        if (removed) save();
        return removed;
    }

    public int addPlayers(Map<UUID, String> batch) {
        int added = 0;
        for (Map.Entry<UUID, String> entry : batch.entrySet()) {
            if (players.put(entry.getKey(), entry.getValue()) == null) added++;
        }
        save();
        return added;
    }

    public int clearPlayers() {
        int count = players.size();
        players.clear();
        save();
        return count;
    }

    public UUID findPlayerUuidByName(String name) {
        for (Map.Entry<UUID, String> entry : players.entrySet()) {
            if (entry.getValue().equalsIgnoreCase(name)) return entry.getKey();
        }
        return null;
    }

    // --- Roles & Abilities ---

    public int getKillerCount() { return Math.max(0, config().getInt("roles.killer", 5)); }
    public void setKillerCount(int count) { config().set("roles.killer", Math.max(0, count)); plugin.saveConfig(); }

    public int getBossCount() { return Math.max(0, Math.min(1, config().getInt("roles.boss", 1))); }
    public void setBossCount(int count) { config().set("roles.boss", Math.max(0, Math.min(1, count))); plugin.saveConfig(); }

    public int getSaboteurCount() { return Math.max(0, Math.min(1, config().getInt("roles.saboteur", 1))); }
    public void setSaboteurCount(int count) { config().set("roles.saboteur", Math.max(0, Math.min(1, count))); plugin.saveConfig(); }

    public int getSneakyCount() { return Math.max(0, config().getInt("roles.sneaky", 1)); }
    public void setSneakyCount(int count) { config().set("roles.sneaky", Math.max(0, count)); plugin.saveConfig(); }

    public int getDetectiveCount() { return Math.max(0, config().getInt("roles.detective", 2)); }
    public void setDetectiveCount(int count) { config().set("roles.detective", Math.max(0, count)); plugin.saveConfig(); }

    public int getDoctorCount() { return Math.max(0, config().getInt("roles.doctor", 1)); }
    public void setDoctorCount(int count) { config().set("roles.doctor", Math.max(0, count)); plugin.saveConfig(); }

    public int getScientistCount() { return Math.max(0, config().getInt("roles.scientist", 1)); }
    public void setScientistCount(int count) { config().set("roles.scientist", Math.max(0, count)); plugin.saveConfig(); }

    public int getTrackerCount() { return Math.max(0, config().getInt("roles.tracker", 1)); }
    public void setTrackerCount(int count) { config().set("roles.tracker", Math.max(0, count)); plugin.saveConfig(); }

    public int getVigilanteCount() { return Math.max(0, config().getInt("roles.vigilante", 0)); }
    public void setVigilanteCount(int count) { config().set("roles.vigilante", Math.max(0, count)); plugin.saveConfig(); }

    public int getDetectiveReveals() { return Math.max(0, config().getInt("abilities.detective-reveals", 2)); }
    public void setDetectiveReveals(int count) { config().set("abilities.detective-reveals", Math.max(0, count)); plugin.saveConfig(); }

    public int getDoctorShields() { return Math.max(0, config().getInt("abilities.doctor-shields", 2)); }
    public void setDoctorShields(int count) { config().set("abilities.doctor-shields", Math.max(0, count)); plugin.saveConfig(); }

    public int getVigilanteKills() { return Math.max(0, config().getInt("abilities.vigilante-kills", 1)); }
    public void setVigilanteKills(int count) { config().set("abilities.vigilante-kills", Math.max(0, count)); plugin.saveConfig(); }

    public int getSneakyDurationSeconds() { return Math.max(1, config().getInt("abilities.sneaky-duration-seconds", 20)); }
    public void setSneakyDurationSeconds(int seconds) { config().set("abilities.sneaky-duration-seconds", Math.max(1, seconds)); plugin.saveConfig(); }

    public int getSneakyCooldownSeconds() { return Math.max(0, config().getInt("abilities.sneaky-cooldown-seconds", 180)); }
    public void setSneakyCooldownSeconds(int seconds) { config().set("abilities.sneaky-cooldown-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getTrackerDurationSeconds() { return Math.max(1, config().getInt("abilities.tracker-duration-seconds", 10)); }
    public void setTrackerDurationSeconds(int seconds) { config().set("abilities.tracker-duration-seconds", Math.max(1, seconds)); plugin.saveConfig(); }

    public int getTrackerCooldownSeconds() { return Math.max(0, config().getInt("abilities.tracker-cooldown-seconds", 90)); }
    public void setTrackerCooldownSeconds(int seconds) { config().set("abilities.tracker-cooldown-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getScatterCooldownSeconds() { return Math.max(0, config().getInt("abilities.scatter-cooldown-seconds", 300)); }
    public void setScatterCooldownSeconds(int seconds) { config().set("abilities.scatter-cooldown-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public boolean isDropsEnabled() { return config().getBoolean("features.drops", true); }
    public void setDropsEnabled(boolean enabled) { config().set("features.drops", enabled); plugin.saveConfig(); }

    public boolean isInvestigateEnabled() { return config().getBoolean("features.investigate", true); }
    public void setInvestigateEnabled(boolean enabled) { config().set("features.investigate", enabled); plugin.saveConfig(); }

    public boolean isScatterEnabled() { return config().getBoolean("features.scatter", true); }
    public void setScatterEnabled(boolean enabled) { config().set("features.scatter", enabled); plugin.saveConfig(); }

    public int getLightsOutSeconds() { return Math.max(0, config().getInt("abilities.lights-out-seconds", 15)); }
    public void setLightsOutSeconds(int seconds) { config().set("abilities.lights-out-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public double getKillerDamageMultiplier() {
        double v = config().getDouble("killer-damage-multiplier", 1.25);
        return Math.max(1.0, Math.min(2.0, v));
    }
    public void setKillerDamageMultiplier(double multiplier) {
        double clamped = Math.max(1.0, Math.min(2.0, multiplier));
        config().set("killer-damage-multiplier", clamped);
        plugin.saveConfig();
    }

    // --- Timers (normal) ---

    public int getGraceMinutes() { return Math.max(0, config().getInt("timers.grace-minutes", 10)); }
    public void setGraceMinutes(int minutes) { config().set("timers.grace-minutes", Math.max(0, minutes)); plugin.saveConfig(); }

    public int getKillerCooldownMinutes() { return Math.max(0, config().getInt("timers.killer-cooldown-minutes", 0)); }
    public void setKillerCooldownMinutes(int minutes) { config().set("timers.killer-cooldown-minutes", Math.max(0, minutes)); plugin.saveConfig(); }

    public int getInnocentCountdownMinutes() { return Math.max(0, config().getInt("timers.innocent-countdown-minutes", 1)); }
    public void setInnocentCountdownMinutes(int minutes) { config().set("timers.innocent-countdown-minutes", Math.max(0, minutes)); plugin.saveConfig(); }

    public int getCombatTagSeconds() { return Math.max(0, config().getInt("timers.combat-tag-seconds", 15)); }
    public void setCombatTagSeconds(int seconds) { config().set("timers.combat-tag-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getMeetingIntervalMinutes() { return Math.max(1, config().getInt("timers.meeting-interval-minutes", 60)); }
    public void setMeetingIntervalMinutes(int minutes) { config().set("timers.meeting-interval-minutes", Math.max(1, minutes)); plugin.saveConfig(); }

    public int getDiscussionSeconds() { return Math.max(5, config().getInt("timers.discussion-seconds", 180)); }
    public void setDiscussionSeconds(int seconds) { config().set("timers.discussion-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getVoteSeconds() { return Math.max(5, config().getInt("timers.vote-seconds", 45)); }
    public void setVoteSeconds(int seconds) { config().set("timers.vote-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getFinalHuntMinutes() { return Math.max(1, config().getInt("timers.final-hunt-minutes", 3)); }
    public void setFinalHuntMinutes(int minutes) { config().set("timers.final-hunt-minutes", Math.max(1, minutes)); plugin.saveConfig(); }

    public int getShowdownSeconds() { return Math.max(10, config().getInt("timers.showdown-seconds", 60)); }
    public void setShowdownSeconds(int seconds) { config().set("timers.showdown-seconds", Math.max(10, seconds)); plugin.saveConfig(); }

    // --- Test Timers ---

    public int getTestGraceSeconds() { return Math.max(0, config().getInt("test-timers.grace-seconds", 15)); }
    public void setTestGraceSeconds(int seconds) { config().set("test-timers.grace-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getTestKillerCooldownSeconds() { return Math.max(0, config().getInt("test-timers.killer-cooldown-seconds", 0)); }
    public void setTestKillerCooldownSeconds(int seconds) { config().set("test-timers.killer-cooldown-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getTestInnocentCountdownSeconds() { return Math.max(0, config().getInt("test-timers.innocent-countdown-seconds", 30)); }
    public void setTestInnocentCountdownSeconds(int seconds) { config().set("test-timers.innocent-countdown-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getTestMeetingIntervalSeconds() { return Math.max(5, config().getInt("test-timers.meeting-interval-seconds", 60)); }
    public void setTestMeetingIntervalSeconds(int seconds) { config().set("test-timers.meeting-interval-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getTestDiscussionSeconds() { return Math.max(5, config().getInt("test-timers.discussion-seconds", 30)); }
    public void setTestDiscussionSeconds(int seconds) { config().set("test-timers.discussion-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getTestVoteSeconds() { return Math.max(5, config().getInt("test-timers.vote-seconds", 20)); }
    public void setTestVoteSeconds(int seconds) { config().set("test-timers.vote-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getTestFinalHuntSeconds() { return Math.max(5, config().getInt("test-timers.final-hunt-seconds", 30)); }
    public void setTestFinalHuntSeconds(int seconds) { config().set("test-timers.final-hunt-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getTestShowdownSeconds() { return Math.max(5, config().getInt("test-timers.showdown-seconds", 20)); }
    public void setTestShowdownSeconds(int seconds) { config().set("test-timers.showdown-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    // --- Toggles ---

    public GraceBlockMode getGraceBlockMode() {
        GraceBlockMode mode = GraceBlockMode.parse(config().getString("grace-block-mode", "all"));
        return mode != null ? mode : GraceBlockMode.ALL;
    }
    public void setGraceBlockMode(GraceBlockMode mode) { config().set("grace-block-mode", mode.name().toLowerCase(Locale.ROOT)); plugin.saveConfig(); }

    public boolean isMeetingShieldPopTeleport() { return config().getBoolean("meeting-shield-pop-teleport", true); }
    public void setMeetingShieldPopTeleport(boolean teleport) { config().set("meeting-shield-pop-teleport", teleport); plugin.saveConfig(); }

    public boolean isMeetingFreezeEnabled() { return config().getBoolean("meeting-freeze", true); }
    public void setMeetingFreezeEnabled(boolean enabled) { config().set("meeting-freeze", enabled); plugin.saveConfig(); }

    public boolean isAnnounceDeaths() { return config().getBoolean("announce-deaths", false); }
    public void setAnnounceDeaths(boolean announce) { config().set("announce-deaths", announce); plugin.saveConfig(); }

    public boolean isDiscussionChatEnabled() { return config().getBoolean("discussion-chat", true); }
    public void setDiscussionChatEnabled(boolean enabled) { config().set("discussion-chat", enabled); plugin.saveConfig(); }

    public boolean isVoteVoiceEnabled() { return config().getBoolean("vote-voice", true); }
    public void setVoteVoiceEnabled(boolean enabled) { config().set("vote-voice", enabled); plugin.saveConfig(); }

    public VoteMode getVoteMode() {
        VoteMode mode = VoteMode.parse(config().getString("vote-mode", "public"));
        return mode != null ? mode : VoteMode.PUBLIC;
    }
    public void setVoteMode(VoteMode mode) { config().set("vote-mode", mode.name().toLowerCase(Locale.ROOT)); plugin.saveConfig(); }

    public boolean isMeetingDisconnectKills() { return config().getBoolean("meeting-dc-kills", false); }
    public void setMeetingDisconnectKills(boolean kills) { config().set("meeting-dc-kills", kills); plugin.saveConfig(); }

    public boolean isCombatLogKills() { return config().getBoolean("combat-log-kills", true); }
    public void setCombatLogKills(boolean kills) { config().set("combat-log-kills", kills); plugin.saveConfig(); }

    public boolean isNetherEnabled() { return config().getBoolean("dimensions.nether", false); }
    public void setNetherEnabled(boolean enabled) { config().set("dimensions.nether", enabled); plugin.saveConfig(); }

    public boolean isEndEnabled() { return config().getBoolean("dimensions.end", false); }
    public void setEndEnabled(boolean enabled) { config().set("dimensions.end", enabled); plugin.saveConfig(); }

    // --- Border ---

    public double getBorderStart() { return Math.max(10.0, config().getDouble("border.start", 450.0)); }
    public void setBorderStart(double start) { config().set("border.start", Math.max(10.0, start)); plugin.saveConfig(); }

    public double getBorderEnd() { return Math.max(10.0, config().getDouble("border.end", 78.0)); }
    public void setBorderEnd(double end) { config().set("border.end", Math.max(10.0, end)); plugin.saveConfig(); }

    public int getBorderShrinkMinutes() { return Math.max(1, config().getInt("border.shrink-minutes", 18)); }
    public void setBorderShrinkMinutes(int minutes) { config().set("border.shrink-minutes", Math.max(1, minutes)); plugin.saveConfig(); }

    public void setBorder(double start, double end, int shrinkMinutes) {
        config().set("border.start", Math.max(10.0, start));
        config().set("border.end", Math.max(10.0, end));
        config().set("border.shrink-minutes", Math.max(1, shrinkMinutes));
        plugin.saveConfig();
    }

    public double getMeetingCircleRadius() { return Math.max(1.0, config().getDouble("meeting-circle-radius", 5.0)); }
    public void setMeetingCircleRadius(double radius) { config().set("meeting-circle-radius", Math.max(1.0, radius)); plugin.saveConfig(); }

    // --- Sounds ---

    public String getDeathSound() { return config().getString("sounds.death.sound", "entity.wither.spawn"); }
    public void setDeathSound(String soundKey) { config().set("sounds.death.sound", soundKey); plugin.saveConfig(); }

    public float getDeathSoundVolume() { return (float) config().getDouble("sounds.death.volume", 1.0); }
    public void setDeathSoundVolume(double volume) { config().set("sounds.death.volume", Math.max(0.0, volume)); plugin.saveConfig(); }

    public float getDeathSoundPitch() { return (float) config().getDouble("sounds.death.pitch", 1.0); }
    public void setDeathSoundPitch(double pitch) { config().set("sounds.death.pitch", Math.max(0.1, Math.min(2.0, pitch))); plugin.saveConfig(); }

    public String getShieldPopSound() { return config().getString("sounds.shield-pop.sound", "item.totem.use"); }
    public void setShieldPopSound(String soundKey) { config().set("sounds.shield-pop.sound", soundKey); plugin.saveConfig(); }

    public float getShieldPopSoundVolume() { return (float) config().getDouble("sounds.shield-pop.volume", 1.0); }
    public void setShieldPopSoundVolume(double volume) { config().set("sounds.shield-pop.volume", Math.max(0.0, volume)); plugin.saveConfig(); }

    public float getShieldPopSoundPitch() { return (float) config().getDouble("sounds.shield-pop.pitch", 1.0); }
    public void setShieldPopSoundPitch(double pitch) { config().set("sounds.shield-pop.pitch", Math.max(0.1, Math.min(2.0, pitch))); plugin.saveConfig(); }

    // --- Generated worlds ---

    public String getGeneratedWorldName() { return config().getString("generated-world", ""); }
    public void setGeneratedWorldName(String name) { config().set("generated-world", name == null ? "" : name); plugin.saveConfig(); }

    public List<String> getOwnedGeneratedWorlds() { return new ArrayList<>(config().getStringList("owned-generated-worlds")); }

    public void addOwnedGeneratedWorld(String name) {
        if (name == null || name.isBlank()) return;
        List<String> list = getOwnedGeneratedWorlds();
        if (!list.contains(name)) {
            list.add(name);
            config().set("owned-generated-worlds", list);
            plugin.saveConfig();
        }
    }

    public void removeOwnedGeneratedWorld(String name) {
        List<String> list = getOwnedGeneratedWorlds();
        if (list.remove(name)) {
            config().set("owned-generated-worlds", list);
            plugin.saveConfig();
        }
    }

    // --- Spawn / Meeting Circle ---

    public Location getSpawnLocation() {
        ConfigurationSection section = config().getConfigurationSection("spawn");
        if (section == null || !section.isString("world")) {
            return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst().getSpawnLocation();
        }
        String worldName = section.getString("world");
        World world = worldName != null ? Bukkit.getWorld(worldName) : null;
        if (world == null) {
            return Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst().getSpawnLocation();
        }
        return new Location(
                world,
                section.getDouble("x"),
                section.getDouble("y"),
                section.getDouble("z"),
                (float) section.getDouble("yaw", 0.0),
                (float) section.getDouble("pitch", 0.0)
        );
    }

    public boolean hasCustomSpawn() { return config().isString("spawn.world"); }

    public void setSpawnLocation(Location location) {
        if (location == null || location.getWorld() == null) return;
        config().set("spawn.world", location.getWorld().getName());
        config().set("spawn.x", location.getX());
        config().set("spawn.y", location.getY());
        config().set("spawn.z", location.getZ());
        config().set("spawn.yaw", location.getYaw());
        config().set("spawn.pitch", location.getPitch());
        plugin.saveConfig();
    }

    public void clearSpawnLocation() {
        config().set("spawn", null);
        plugin.saveConfig();
    }
}
