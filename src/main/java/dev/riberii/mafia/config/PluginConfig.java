package dev.riberii.mafia.config;

import dev.riberii.mafia.core.AutoConfigTable;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

    private static final int CURRENT_CONFIG_VERSION = 5;

    private final JavaPlugin plugin;
    private final Map<UUID, String> players = new LinkedHashMap<>();

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.saveDefaultConfig();
        reload();
        migrateIfNeeded();
    }

    private void migrateIfNeeded() {
        FileConfiguration cfg = config();
        int version = cfg.getInt("config-version", 1);
        if (version >= CURRENT_CONFIG_VERSION) return;

        boolean changed = false;
        if (version < 2) {
            if (cfg.isInt("timers.innocent-countdown-minutes") && cfg.getInt("timers.innocent-countdown-minutes") == 10) {
                cfg.set("timers.innocent-countdown-minutes", 5);
                changed = true;
            } else if (!cfg.contains("timers.innocent-countdown-minutes")) {
                cfg.set("timers.innocent-countdown-minutes", 5);
                changed = true;
            }
            if (!cfg.contains("announce-deaths")) {
                cfg.set("announce-deaths", false);
                changed = true;
            }
            if (!cfg.contains("abilities.doctor-shields")) {
                cfg.set("abilities.doctor-shields", 2);
                changed = true;
            }
        }

        if (version < 3) {
            if (!cfg.contains("discussion-chat") || !cfg.getBoolean("discussion-chat", true)) {
                cfg.set("discussion-chat", true);
                changed = true;
            }
            if (!cfg.contains("timers.combat-tag-seconds")) {
                cfg.set("timers.combat-tag-seconds", 15);
                changed = true;
            }
        }

        if (version < 4) {
            // Grace blocks ALL damage by default
            cfg.set("grace-block-mode", "all");
            plugin.getLogger().info("Migrated config.yml: grace-block-mode -> all.");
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
            if (!cfg.contains("auto-tiers")) {
                writeDefaultAutoTiers(cfg);
            }
            changed = true;
        }

        if (version < 5) {
            // Replace auto-tiers with the long-game auto tier table
            cfg.set("auto-tiers", null);
            writeDefaultAutoTiers(cfg);
            plugin.getLogger().info("Migrated config.yml: replaced auto-tiers with long-game auto tiers.");
            changed = true;
        }

        cfg.set("config-version", CURRENT_CONFIG_VERSION);
        plugin.saveConfig();
        if (changed) {
            plugin.getLogger().info("Updated config.yml to version " + CURRENT_CONFIG_VERSION + ".");
        }
    }

    private void writeDefaultAutoTiers(FileConfiguration cfg) {
        int i = 1;
        for (AutoConfigTable.Tier t : AutoConfigTable.DEFAULT_TIERS) {
            String base = "auto-tiers.tier" + i++;
            cfg.set(base + ".min-players", t.minPlayers());
            cfg.set(base + ".max-players", t.maxPlayers());
            cfg.set(base + ".killers", t.killers());
            cfg.set(base + ".detectives", t.detectives());
            cfg.set(base + ".doctors", t.doctors());
            cfg.set(base + ".scientists", t.scientists());
            cfg.set(base + ".reveals", t.detectiveReveals());
            cfg.set(base + ".shields", t.doctorShields());
            cfg.set(base + ".border-start", t.borderStart());
            cfg.set(base + ".border-end", t.borderEnd());
            cfg.set(base + ".border-shrink-minutes", t.borderShrinkMinutes());
            cfg.set(base + ".grace-minutes", t.graceMinutes());
            cfg.set(base + ".killer-cooldown-minutes", t.killerCooldownMinutes());
            cfg.set(base + ".innocent-countdown-minutes", t.innocentCountdownMinutes());
            cfg.set(base + ".meeting-interval-minutes", t.meetingIntervalMinutes());
            cfg.set(base + ".discussion-seconds", t.discussionSeconds());
            cfg.set(base + ".vote-seconds", t.voteSeconds());
        }
    }

    public List<AutoConfigTable.Tier> getAutoTiers() {
        ConfigurationSection section = config().getConfigurationSection("auto-tiers");
        if (section == null) {
            return AutoConfigTable.DEFAULT_TIERS;
        }
        List<AutoConfigTable.Tier> result = new ArrayList<>();
        for (String key : section.getKeys(false)) {
            ConfigurationSection t = section.getConfigurationSection(key);
            if (t == null) continue;
            result.add(new AutoConfigTable.Tier(
                    t.getInt("min-players"),
                    t.getInt("max-players"),
                    t.getInt("killers"),
                    t.getInt("detectives"),
                    t.getInt("doctors"),
                    t.getInt("scientists"),
                    t.getInt("reveals"),
                    t.getInt("shields"),
                    t.getDouble("border-start"),
                    t.getDouble("border-end"),
                    t.getInt("border-shrink-minutes"),
                    t.getInt("grace-minutes"),
                    t.getInt("killer-cooldown-minutes"),
                    t.getInt("innocent-countdown-minutes"),
                    t.getInt("meeting-interval-minutes"),
                    t.getInt("discussion-seconds"),
                    t.getInt("vote-seconds")
            ));
        }
        return result.isEmpty() ? AutoConfigTable.DEFAULT_TIERS : result;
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

    public int getDetectiveCount() { return Math.max(0, config().getInt("roles.detective", 2)); }
    public void setDetectiveCount(int count) { config().set("roles.detective", Math.max(0, count)); plugin.saveConfig(); }

    public int getDoctorCount() { return Math.max(0, config().getInt("roles.doctor", 1)); }
    public void setDoctorCount(int count) { config().set("roles.doctor", Math.max(0, count)); plugin.saveConfig(); }

    public int getScientistCount() { return Math.max(0, config().getInt("roles.scientist", 1)); }
    public void setScientistCount(int count) { config().set("roles.scientist", Math.max(0, count)); plugin.saveConfig(); }

    public int getVigilanteCount() { return Math.max(0, config().getInt("roles.vigilante", 0)); }
    public void setVigilanteCount(int count) { config().set("roles.vigilante", Math.max(0, count)); plugin.saveConfig(); }

    public int getDetectiveReveals() { return Math.max(0, config().getInt("abilities.detective-reveals", 2)); }
    public void setDetectiveReveals(int count) { config().set("abilities.detective-reveals", Math.max(0, count)); plugin.saveConfig(); }

    public int getDoctorShields() { return Math.max(0, config().getInt("abilities.doctor-shields", 2)); }
    public void setDoctorShields(int count) { config().set("abilities.doctor-shields", Math.max(0, count)); plugin.saveConfig(); }

    public int getVigilanteKills() { return Math.max(0, config().getInt("abilities.vigilante-kills", 1)); }
    public void setVigilanteKills(int count) { config().set("abilities.vigilante-kills", Math.max(0, count)); plugin.saveConfig(); }

    // --- Timers (normal) ---

    public int getGraceMinutes() { return Math.max(0, config().getInt("timers.grace-minutes", 10)); }
    public void setGraceMinutes(int minutes) { config().set("timers.grace-minutes", Math.max(0, minutes)); plugin.saveConfig(); }

    public int getKillerCooldownMinutes() { return Math.max(0, config().getInt("timers.killer-cooldown-minutes", 10)); }
    public void setKillerCooldownMinutes(int minutes) { config().set("timers.killer-cooldown-minutes", Math.max(0, minutes)); plugin.saveConfig(); }

    public int getInnocentCountdownMinutes() { return Math.max(0, config().getInt("timers.innocent-countdown-minutes", 5)); }
    public void setInnocentCountdownMinutes(int minutes) { config().set("timers.innocent-countdown-minutes", Math.max(0, minutes)); plugin.saveConfig(); }

    public int getCombatTagSeconds() { return Math.max(0, config().getInt("timers.combat-tag-seconds", 15)); }
    public void setCombatTagSeconds(int seconds) { config().set("timers.combat-tag-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getMeetingIntervalMinutes() { return Math.max(1, config().getInt("timers.meeting-interval-minutes", 60)); }
    public void setMeetingIntervalMinutes(int minutes) { config().set("timers.meeting-interval-minutes", Math.max(1, minutes)); plugin.saveConfig(); }

    public int getDiscussionSeconds() { return Math.max(5, config().getInt("timers.discussion-seconds", 180)); }
    public void setDiscussionSeconds(int seconds) { config().set("timers.discussion-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getVoteSeconds() { return Math.max(5, config().getInt("timers.vote-seconds", 45)); }
    public void setVoteSeconds(int seconds) { config().set("timers.vote-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    // --- Test Timers ---

    public int getTestGraceSeconds() { return Math.max(0, config().getInt("test-timers.grace-seconds", 15)); }
    public void setTestGraceSeconds(int seconds) { config().set("test-timers.grace-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getTestKillerCooldownSeconds() { return Math.max(0, config().getInt("test-timers.killer-cooldown-seconds", 30)); }
    public void setTestKillerCooldownSeconds(int seconds) { config().set("test-timers.killer-cooldown-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getTestInnocentCountdownSeconds() { return Math.max(0, config().getInt("test-timers.innocent-countdown-seconds", 30)); }
    public void setTestInnocentCountdownSeconds(int seconds) { config().set("test-timers.innocent-countdown-seconds", Math.max(0, seconds)); plugin.saveConfig(); }

    public int getTestMeetingIntervalSeconds() { return Math.max(5, config().getInt("test-timers.meeting-interval-seconds", 60)); }
    public void setTestMeetingIntervalSeconds(int seconds) { config().set("test-timers.meeting-interval-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getTestDiscussionSeconds() { return Math.max(5, config().getInt("test-timers.discussion-seconds", 30)); }
    public void setTestDiscussionSeconds(int seconds) { config().set("test-timers.discussion-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    public int getTestVoteSeconds() { return Math.max(5, config().getInt("test-timers.vote-seconds", 20)); }
    public void setTestVoteSeconds(int seconds) { config().set("test-timers.vote-seconds", Math.max(5, seconds)); plugin.saveConfig(); }

    // --- Toggles ---

    public GraceBlockMode getGraceBlockMode() {
        GraceBlockMode mode = GraceBlockMode.parse(config().getString("grace-block-mode", "all"));
        return mode != null ? mode : GraceBlockMode.ALL;
    }
    public void setGraceBlockMode(GraceBlockMode mode) { config().set("grace-block-mode", mode.name().toLowerCase(Locale.ROOT)); plugin.saveConfig(); }

    public boolean isMeetingShieldPopTeleport() { return config().getBoolean("meeting-shield-pop-teleport", true); }
    public void setMeetingShieldPopTeleport(boolean teleport) { config().set("meeting-shield-pop-teleport", teleport); plugin.saveConfig(); }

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

    public double getBorderStart() { return Math.max(10.0, config().getDouble("border.start", 1000.0)); }
    public void setBorderStart(double start) { config().set("border.start", Math.max(10.0, start)); plugin.saveConfig(); }

    public double getBorderEnd() { return Math.max(10.0, config().getDouble("border.end", 100.0)); }
    public void setBorderEnd(double end) { config().set("border.end", Math.max(10.0, end)); plugin.saveConfig(); }

    public int getBorderShrinkMinutes() { return Math.max(1, config().getInt("border.shrink-minutes", 180)); }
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

    public String getGeneratedWorldName() {
        return config().getString("generated-world", "");
    }

    public void setGeneratedWorldName(String name) {
        config().set("generated-world", name == null ? "" : name);
        plugin.saveConfig();
    }

    public List<String> getOwnedGeneratedWorlds() {
        return new ArrayList<>(config().getStringList("owned-generated-worlds"));
    }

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
