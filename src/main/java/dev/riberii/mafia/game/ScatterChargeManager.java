package dev.riberii.mafia.game;

import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.GameSettings;
import dev.riberii.mafia.core.PlayerRecord;
import dev.riberii.mafia.core.ScatterChargeRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Handles the impostor Scatter Charge ability:
 * - Launches nearby living non-impostors within 8 blocks outward + Slowness for 4s.
 * - No damage, no block breaking, no fall damage from the launch, no combat tag.
 * - Cannot push players outside the world border or off the Final Showdown platform.
 * - Personal cooldown (default 5m, /mafia scatter <seconds>) and 30s team cooldown.
 */
public final class ScatterChargeManager implements Listener, GameHooks {

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final MeetingPlatformManager platformManager;
    private final NamespacedKey projectileKey;
    private final ScatterChargeRules rules = new ScatterChargeRules();
    private final Map<UUID, Long> fallImmunityUntilMs = new HashMap<>();

    public ScatterChargeManager(JavaPlugin plugin, GameManager gameManager, MeetingPlatformManager platformManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
        this.platformManager = platformManager;
        this.projectileKey = new NamespacedKey(plugin, "scatter_charge_proj");
    }

    public void tryThrow(Player player) {
        GamePhase phase = gameManager.getPhase();
        GameSettings settings = gameManager.getSettings();
        if (!phase.isActive() || settings == null) return;

        PlayerRecord rec = gameManager.getRecord(player.getUniqueId());
        if (rec == null || !rec.isAlive() || !rec.getRole().isKiller()) return;

        long now = System.currentTimeMillis();
        ScatterChargeRules.UseResult res = rules.tryConsume(
                settings.scatterChargeEnabled(),
                phase,
                player.getUniqueId(),
                now,
                settings.scatterCooldownSeconds()
        );

        switch (res) {
            case FEATURE_DISABLED -> player.sendMessage(Component.text("Scatter Charge is disabled for this game.", NamedTextColor.RED));
            case BLOCKED_GRACE -> player.sendMessage(Component.text("Scatter Charge is available after the grace period.", NamedTextColor.RED));
            case BLOCKED_MEETING -> player.sendMessage(Component.text("Scatter Charge is disabled during meetings. Try again afterward.", NamedTextColor.RED));
            case BLOCKED_INACTIVE -> player.sendMessage(Component.text("Scatter Charge cannot be used right now.", NamedTextColor.RED));
            case PERSONAL_COOLDOWN -> {
                long rem = (rules.getRemainingPersonalCooldownMs(player.getUniqueId(), now) + 999L) / 1000L;
                player.sendMessage(Component.text("Your Scatter Charge is on cooldown (" + GameManager.formatDuration(rem) + " left).", NamedTextColor.RED));
            }
            case TEAM_COOLDOWN -> {
                long rem = (rules.getRemainingTeamCooldownMs(now) + 999L) / 1000L;
                player.sendMessage(Component.text("Your team recently used Scatter Charge (" + rem + "s left).", NamedTextColor.RED));
            }
            case ALLOWED -> {
                Vector dir = player.getEyeLocation().getDirection().normalize().multiply(1.45);
                player.launchProjectile(Snowball.class, dir, proj -> {
                    proj.setItem(new ItemStack(Material.FIRE_CHARGE));
                    proj.getPersistentDataContainer().set(projectileKey, PersistentDataType.BYTE, (byte) 1);
                });
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_WIND_CHARGE_THROW, 1.0f, 0.9f);
                player.sendMessage(Component.text("Scatter Charge thrown!", NamedTextColor.GOLD));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onProjectileHit(ProjectileHitEvent event) {
        Projectile proj = event.getEntity();
        if (!proj.getPersistentDataContainer().has(projectileKey, PersistentDataType.BYTE)) return;

        Location impact = proj.getLocation();
        World world = impact.getWorld();
        proj.remove();
        if (world == null || !gameManager.getPhase().isActive()) return;

        // Visible & audible impact effect
        world.spawnParticle(Particle.GUST_EMITTER_LARGE, impact, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.CLOUD, impact, 28, 1.2, 0.4, 1.2, 0.15);
        world.playSound(impact, Sound.ENTITY_WIND_CHARGE_WIND_BURST, 1.4f, 0.85f);

        // No effect during meetings/inactive
        GamePhase phase = gameManager.getPhase();
        if (!phase.isCombatPhase()) return;

        boolean inShowdown = phase == GamePhase.FINAL_SHOWDOWN;
        Location platformCenter = platformManager.getCenterTop();
        double platformMaxR = Math.max(1.0, platformManager.getRadius() - 1.2);
        WorldBorder border = world.getWorldBorder();
        Location borderCenter = border.getCenter();
        double borderHalf = Math.max(1.0, border.getSize() / 2.0 - 2.0);
        long now = System.currentTimeMillis();

        for (PlayerRecord rec : gameManager.getLivingRecords()) {
            Player target = Bukkit.getPlayer(rec.getUuid());
            if (target == null || !target.isOnline() || !target.getWorld().equals(world)) continue;

            double dist = target.getLocation().distance(impact);
            if (!ScatterChargeRules.shouldAffectTarget(rec.getRole(), rec.isAlive(), dist)) continue;

            Location tLoc = target.getLocation();
            double dx = tLoc.getX() - impact.getX();
            double dz = tLoc.getZ() - impact.getZ();

            // Compute safe max distance in outward direction so neither border nor Showdown platform is crossed
            double maxDist = computeMaxOutwardDistance(tLoc, dx, dz, borderCenter, borderHalf, inShowdown, platformCenter, platformMaxR);
            double strength = inShowdown ? 1.15 : 1.55;
            double[] hv = ScatterChargeRules.computeHorizontalVelocity(dx, dz, strength, maxDist);

            // Upward lift kept gentler in Final Showdown to stay well inside platform
            double vy = inShowdown ? 0.38 : 0.62;
            target.setVelocity(new Vector(hv[0], vy, hv[1]));
            target.addPotionEffect(new PotionEffect(
                    PotionEffectType.SLOWNESS,
                    ScatterChargeRules.SLOWNESS_DURATION_TICKS,
                    ScatterChargeRules.SLOWNESS_AMPLIFIER,
                    false, true, true
            ));
            // Fall damage immunity for 6 seconds after launch
            fallImmunityUntilMs.put(target.getUniqueId(), now + 6000L);
            target.setFallDistance(0f);
        }
    }

    private double computeMaxOutwardDistance(Location loc, double dx, double dz,
                                             Location borderCenter, double borderHalf,
                                             boolean inShowdown, Location platformCenter, double platformMaxR) {
        double distToBorderX = dx >= 0
                ? (borderCenter.getX() + borderHalf) - loc.getX()
                : loc.getX() - (borderCenter.getX() - borderHalf);
        double distToBorderZ = dz >= 0
                ? (borderCenter.getZ() + borderHalf) - loc.getZ()
                : loc.getZ() - (borderCenter.getZ() - borderHalf);
        double maxDist = Math.max(0.0, Math.min(distToBorderX, distToBorderZ));

        if (inShowdown && platformCenter != null && platformCenter.getWorld().equals(loc.getWorld())) {
            double rx = loc.getX() - platformCenter.getX();
            double rz = loc.getZ() - platformCenter.getZ();
            double distFromCenter = Math.sqrt(rx * rx + rz * rz);
            double remPlatform = Math.max(0.0, platformMaxR - distFromCenter);
            maxDist = Math.min(maxDist, remPlatform);
        }
        return maxDist;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        if (!(event.getEntity() instanceof Player player)) return;
        Long until = fallImmunityUntilMs.get(player.getUniqueId());
        if (until == null) return;
        if (System.currentTimeMillis() <= until) {
            event.setCancelled(true);
            player.setFallDistance(0f);
        } else {
            fallImmunityUntilMs.remove(player.getUniqueId());
        }
    }

    @Override
    public void onGameStarted() {
        rules.reset();
        fallImmunityUntilMs.clear();
    }

    @Override
    public void onGameStopped() {
        rules.reset();
        fallImmunityUntilMs.clear();
    }
}
