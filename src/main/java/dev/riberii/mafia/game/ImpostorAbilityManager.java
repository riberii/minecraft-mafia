package dev.riberii.mafia.game;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.ImpostorRules;
import dev.riberii.mafia.core.PlayerRecord;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Manages:
 * - Mafia Boss Compass (points to nearest other living online impostor in same world; spins when alone)
 * - Sneaky Murderer full invisibility (hidePlayer from all living players + hides detective role labels)
 * - Lights Out (single team use per game, Blindness on all living non-impostors, milk-proof)
 */
public final class ImpostorAbilityManager implements GameHooks {

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final SpecialItemManager specialItems;
    private final RevealManager revealManager;

    private final ImpostorRules.LightsOutState lightsOutState = new ImpostorRules.LightsOutState();
    private final Set<UUID> currentlyInvisible = new HashSet<>();

    public ImpostorAbilityManager(JavaPlugin plugin, GameManager gameManager,
                                  SpecialItemManager specialItems, RevealManager revealManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.specialItems = specialItems;
        this.revealManager = revealManager;
    }

    public boolean isLightsOutUsed() {
        return lightsOutState.isUsed();
    }

    public boolean isCurrentlyInvisible(UUID uuid) {
        return currentlyInvisible.contains(uuid);
    }

    // --- Sneaky Murderer Invisibility ---

    public void tryActivateSneakyInvis(Player player) {
        if (!gameManager.getPhase().isActive()) return;
        GameSettings settings = gameManager.getSettings();
        if (settings == null) return;

        PlayerRecord rec = gameManager.getRecord(player.getUniqueId());
        if (rec == null || !rec.isAlive() || !rec.getRole().isSneaky()) {
            return;
        }
        if (gameManager.getPhase() != GamePhase.SURVIVAL) {
            player.sendMessage(Component.text("Shadow Cloak can only be used during the survival phase.", NamedTextColor.RED));
            return;
        }
        long now = System.currentTimeMillis();
        if (rec.isInCombat(now)) {
            player.sendMessage(Component.text("You cannot become invisible while in combat!", NamedTextColor.RED));
            return;
        }
        if (rec.isSneakyInvisible(now)) {
            long rem = (rec.getRemainingSneakyInvisMs(now) + 999L) / 1000L;
            player.sendMessage(Component.text("Already invisible (" + rem + "s remaining).", NamedTextColor.DARK_PURPLE));
            return;
        }
        if (rec.isOnSneakyCooldown(now)) {
            long rem = (rec.getRemainingSneakyCooldownMs(now) + 999L) / 1000L;
            player.sendMessage(Component.text("Shadow Cloak is on cooldown (" + GameManager.formatDuration(rem) + " left).", NamedTextColor.RED));
            return;
        }

        long durMs = settings.sneakyDurationSeconds() * 1000L;
        long cdMs = settings.sneakyCooldownSeconds() * 1000L;
        rec.startSneakyInvis(now, durMs);
        rec.startSneakyCooldown(now, durMs + cdMs);
        currentlyInvisible.add(player.getUniqueId());

        // Fully hide from ALL living players (removes model, armor, held items, particles)
        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.getUniqueId().equals(player.getUniqueId())) continue;
            if (gameManager.isAliveParticipant(other.getUniqueId())) {
                other.hidePlayer(plugin, player);
            }
        }
        // Hide any detective role label floating above him
        revealManager.hideLabelsForTarget(player.getUniqueId());

        player.sendMessage(Component.text("Shadow Cloak activated! Invisible for "
                + settings.sneakyDurationSeconds() + "s.", NamedTextColor.DARK_PURPLE));
    }

    public void endSneakyInvis(UUID uuid, String reasonMessage) {
        PlayerRecord rec = gameManager.getRecord(uuid);
        if (rec != null) {
            rec.endSneakyInvis();
        }
        if (!currentlyInvisible.remove(uuid)) {
            return;
        }
        Player sneaky = Bukkit.getPlayer(uuid);
        if (sneaky != null) {
            for (Player other : Bukkit.getOnlinePlayers()) {
                if (other.getUniqueId().equals(uuid)) continue;
                other.showPlayer(plugin, sneaky);
            }
            if (reasonMessage != null && !reasonMessage.isBlank() && sneaky.isOnline()) {
                sneaky.sendMessage(Component.text(reasonMessage, NamedTextColor.YELLOW));
            }
        }
        // Restore detective role labels (only visible to their revealing detectives)
        revealManager.showLabelsForTarget(uuid);
    }

    public void endAllSneakyInvis() {
        for (UUID uuid : new ArrayList<>(currentlyInvisible)) {
            endSneakyInvis(uuid, null);
        }
        currentlyInvisible.clear();
    }

    // --- Lights Out (team single-use) ---

    public void tryActivateLightsOut(Player player) {
        GamePhase phase = gameManager.getPhase();
        GameSettings settings = gameManager.getSettings();
        if (!phase.isActive() || settings == null) return;

        PlayerRecord rec = gameManager.getRecord(player.getUniqueId());
        boolean validUser = rec != null && rec.isAlive() && rec.getRole().isKiller();
        if (!validUser) return;

        if (phase != GamePhase.SURVIVAL) {
            player.sendMessage(Component.text("Lights Out can only be used during the survival phase.", NamedTextColor.RED));
            return;
        }
        if (settings.lightsOutSeconds() <= 0) {
            player.sendMessage(Component.text("Lights Out is disabled.", NamedTextColor.RED));
            return;
        }
        if (!lightsOutState.tryConsume(phase, (int) settings.lightsOutSeconds(), true)) {
            player.sendMessage(Component.text("Lights Out has already been used by your team.", NamedTextColor.RED));
            specialItems.stripSpecialType(player, SpecialItemManager.TYPE_LIGHTS_OUT);
            return;
        }

        long now = System.currentTimeMillis();
        long durMs = settings.lightsOutSeconds() * 1000L;
        int durTicks = (int) (settings.lightsOutSeconds() * 20L);

        // Remove Lights Out item from ALL online impostors & notify only living impostors
        for (PlayerRecord member : gameManager.getAllRecords()) {
            if (!member.getRole().isKiller()) continue;
            Player online = Bukkit.getPlayer(member.getUuid());
            if (online != null && online.isOnline()) {
                specialItems.stripSpecialType(online, SpecialItemManager.TYPE_LIGHTS_OUT);
                if (member.isAlive()) {
                    online.sendMessage(Component.text("Lights Out has been triggered! All living innocents are blinded for "
                            + settings.lightsOutSeconds() + "s.", NamedTextColor.DARK_RED));
                }
            }
        }

        // Apply Blindness to every living non-impostor (impostors are unaffected)
        for (PlayerRecord member : gameManager.getLivingRecords()) {
            if (member.getRole().isKiller()) continue;
            member.applyLightsOutBlindness(now, durMs);
            Player online = Bukkit.getPlayer(member.getUuid());
            if (online != null && online.isOnline()) {
                applyBlindnessEffect(online, durTicks);
                online.sendMessage(Component.text("The lights went out!", NamedTextColor.DARK_GRAY));
            }
        }
    }

    public void applyBlindnessEffect(Player player, int ticks) {
        if (ticks <= 0) return;
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, ticks, 0, false, false, false));
    }

    public void clearAllLightsOutBlindness() {
        for (PlayerRecord rec : gameManager.getAllRecords()) {
            if (rec.getRemainingLightsOutMs(System.currentTimeMillis()) > 0 || rec.isLightsOutBlinded(System.currentTimeMillis())) {
                rec.clearLightsOutBlindness();
                Player p = Bukkit.getPlayer(rec.getUuid());
                if (p != null && p.isOnline()) {
                    p.removePotionEffect(PotionEffectType.BLINDNESS);
                }
            } else {
                rec.clearLightsOutBlindness();
            }
        }
    }

    public void reapplyLightsOutAfterMilk(Player player) {
        if (!gameManager.getPhase().isActive()) return;
        PlayerRecord rec = gameManager.getRecord(player.getUniqueId());
        if (rec == null || !rec.isAlive()) return;
        long remMs = rec.getRemainingLightsOutMs(System.currentTimeMillis());
        if (remMs > 200L) {
            int remTicks = (int) Math.max(10L, (remMs * 20L) / 1000L);
            applyBlindnessEffect(player, remTicks);
        }
    }

    // --- Boss Compass Update ---

    public void updateAllBossCompasses() {
        if (!gameManager.getPhase().isActive()) return;
        List<ImpostorRules.TargetCandidate> candidates = new ArrayList<>();
        for (PlayerRecord rec : gameManager.getLivingRecords()) {
            if (!rec.getRole().isKiller()) continue;
            Player online = Bukkit.getPlayer(rec.getUuid());
            if (online == null || !online.isOnline()) continue;
            Location loc = online.getLocation();
            candidates.add(new ImpostorRules.TargetCandidate(
                    rec.getUuid(),
                    loc.getWorld() != null ? loc.getWorld().getName() : "",
                    loc.getX(),
                    loc.getY(),
                    loc.getZ(),
                    true,
                    true,
                    true
            ));
        }

        for (PlayerRecord rec : gameManager.getLivingRecords()) {
            if (!rec.getRole().isBoss()) continue;
            Player boss = Bukkit.getPlayer(rec.getUuid());
            if (boss == null || !boss.isOnline()) continue;
            ItemStack compass = specialItems.findSpecialItem(boss, SpecialItemManager.TYPE_BOSS_COMPASS);
            if (compass == null) continue;

            Location bLoc = boss.getLocation();
            String worldName = bLoc.getWorld() != null ? bLoc.getWorld().getName() : "";
            Optional<ImpostorRules.TargetCandidate> nearest = ImpostorRules.selectNearestImpostor(
                    rec.getUuid(), worldName, bLoc.getX(), bLoc.getY(), bLoc.getZ(), candidates);

            if (nearest.isPresent()) {
                Player target = Bukkit.getPlayer(nearest.get().uuid());
                specialItems.updateBossCompass(compass, target != null ? target.getLocation() : null, bLoc.getWorld());
            } else {
                specialItems.updateBossCompass(compass, null, bLoc.getWorld());
            }
        }
    }

    // --- GameHooks lifecycle ---

    @Override
    public void onGameStarted() {
        lightsOutState.reset();
        currentlyInvisible.clear();
        updateAllBossCompasses();
    }

    @Override
    public void onTick(long nowMs) {
        if (!gameManager.getPhase().isActive()) return;

        // 1. Update Mafia Boss compasses once per second
        updateAllBossCompasses();

        // 2. Check Sneaky invisibility expiry & action bar timer
        for (UUID uuid : new ArrayList<>(currentlyInvisible)) {
            PlayerRecord rec = gameManager.getRecord(uuid);
            Player player = Bukkit.getPlayer(uuid);
            if (rec == null || !rec.isAlive() || player == null || !player.isOnline()) {
                endSneakyInvis(uuid, null);
                continue;
            }
            if (!rec.isSneakyInvisible(nowMs)) {
                endSneakyInvis(uuid, "Your Shadow Cloak wore off.");
            } else {
                long rem = (rec.getRemainingSneakyInvisMs(nowMs) + 999L) / 1000L;
                player.sendActionBar(Component.text("Invisible: " + rem + "s remaining", NamedTextColor.LIGHT_PURPLE));
            }
        }

        // 3. Re-ensure Lights Out blindness cleared once expired
        for (PlayerRecord rec : gameManager.getLivingRecords()) {
            if (!rec.getRole().isKiller() && rec.getRemainingLightsOutMs(nowMs) == 0L) {
                rec.clearLightsOutBlindness();
            }
        }
    }

    @Override
    public void onMeetingStarted() {
        endAllSneakyInvis();
        clearAllLightsOutBlindness();
    }

    @Override
    public void onPlayerEliminated(PlayerRecord record) {
        endSneakyInvis(record.getUuid(), null);
        updateAllBossCompasses();
    }

    @Override
    public void onPlayerJoined(Player player, boolean isSpectator) {
        if (!gameManager.getPhase().isActive()) return;
        UUID uuid = player.getUniqueId();

        // Strip Lights Out from rejoining impostors if team already used it
        if (lightsOutState.isUsed()) {
            specialItems.stripSpecialType(player, SpecialItemManager.TYPE_LIGHTS_OUT);
        }

        // Re-apply remaining Lights Out blindness if still active
        PlayerRecord rec = gameManager.getRecord(uuid);
        if (rec != null && rec.isAlive() && !rec.getRole().isKiller()) {
            long remMs = rec.getRemainingLightsOutMs(System.currentTimeMillis());
            if (remMs > 200L) {
                applyBlindnessEffect(player, (int) Math.max(10L, (remMs * 20L) / 1000L));
            }
        }

        // Ensure newly joined living player cannot see any currently invisible Sneaky Murderer
        if (!isSpectator && gameManager.isAliveParticipant(uuid)) {
            for (UUID invisUuid : currentlyInvisible) {
                if (invisUuid.equals(uuid)) continue;
                Player sneaky = Bukkit.getPlayer(invisUuid);
                if (sneaky != null && sneaky.isOnline()) {
                    player.hidePlayer(plugin, sneaky);
                }
            }
        }

        updateAllBossCompasses();
    }

    public void onPlayerQuit(UUID uuid) {
        endSneakyInvis(uuid, null);
        updateAllBossCompasses();
    }

    @Override
    public void onGameStopped() {
        endAllSneakyInvis();
        clearAllLightsOutBlindness();
        lightsOutState.reset();
        // Safety pass: make sure every online player can see every other online player
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            for (Player target : Bukkit.getOnlinePlayers()) {
                if (!viewer.getUniqueId().equals(target.getUniqueId())) {
                    viewer.showPlayer(plugin, target);
                }
            }
        }
    }
}
