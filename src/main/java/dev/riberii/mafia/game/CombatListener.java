package dev.riberii.mafia.game;

import dev.riberii.mafia.core.CombatRules;
import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.PlayerRecord;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CombatListener implements Listener {

    private static final Set<PotionEffectType> HARMFUL_EFFECTS = Set.of(
            PotionEffectType.INSTANT_DAMAGE,
            PotionEffectType.POISON,
            PotionEffectType.WITHER,
            PotionEffectType.SLOWNESS,
            PotionEffectType.WEAKNESS,
            PotionEffectType.MINING_FATIGUE,
            PotionEffectType.BLINDNESS,
            PotionEffectType.HUNGER,
            PotionEffectType.NAUSEA,
            PotionEffectType.LEVITATION,
            PotionEffectType.BAD_OMEN,
            PotionEffectType.DARKNESS,
            PotionEffectType.OOZING,
            PotionEffectType.INFESTED,
            PotionEffectType.WEAVING,
            PotionEffectType.WIND_CHARGED
    );

    private final JavaPlugin plugin;
    private final GameManager gameManager;
    private final Map<UUID, org.bukkit.Location> pendingRespawnLocations = new HashMap<>();

    public CombatListener(JavaPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) return;

        PlayerRecord victimRecord = gameManager.getRecord(victim.getUniqueId());
        if (victimRecord == null || !victimRecord.isAlive()) {
            event.setCancelled(true);
            return;
        }

        // No damage during meetings
        if (phase.isMeeting()) {
            event.setCancelled(true);
            return;
        }

        Player attacker = resolveAttacker(event);
        boolean isOtherPlayerAttack = attacker != null && !attacker.getUniqueId().equals(victim.getUniqueId());

        // Grace period protection: block all damage if mode=all, otherwise block all player-traceable damage
        if (phase == GamePhase.GRACE) {
            if (gameManager.getSettings().graceBlockAllDamage() || isOtherPlayerAttack) {
                event.setCancelled(true);
                return;
            }
        }

        long now = System.currentTimeMillis();
        PlayerRecord attackerRecord = isOtherPlayerAttack ? gameManager.getRecord(attacker.getUniqueId()) : null;

        // Killer on cooldown (or grace) cannot harm ANY player at all — cancel all damage, not just final blow
        if (isOtherPlayerAttack && CombatRules.isPlayerAttackBlocked(phase, attackerRecord, now)) {
            event.setCancelled(true);
            return;
        }

        double finalDamage = event.getFinalDamage();
        boolean wouldBeLethal = victim.getHealth() - finalDamage <= 0.0;

        // Doctor shield intercepts lethal damage (including fall, lava, mobs, PvP, projectiles, TNT)
        if (wouldBeLethal && gameManager.getShields().isShielded(victim.getUniqueId())) {
            event.setCancelled(true);
            gameManager.popShieldAndSave(victim, victimRecord, false);
            if (isOtherPlayerAttack && attackerRecord != null) {
                applyAttackerPenalty(attacker, attackerRecord, victimRecord, true, now);
            }
            return;
        }

        // Tag both players in combat for anti-combat-logging (SURVIVAL phase, non-lethal hits too)
        if (phase == GamePhase.SURVIVAL && isOtherPlayerAttack && attackerRecord != null && attackerRecord.isAlive()
                && !wouldBeLethal && event.getFinalDamage() > 0.0) {
            long tagMs = gameManager.getSettings().combatTagSeconds() * 1000L;
            victimRecord.tagInCombat(now, tagMs);
            attackerRecord.tagInCombat(now, tagMs);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPotionSplash(PotionSplashEvent event) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) return;
        if (!(event.getPotion().getShooter() instanceof Player attacker)) return;

        boolean hasHarmful = event.getPotion().getEffects().stream()
                .anyMatch(e -> HARMFUL_EFFECTS.contains(e.getType()));
        if (!hasHarmful) return;

        PlayerRecord attackerRecord = gameManager.getRecord(attacker.getUniqueId());
        long now = System.currentTimeMillis();
        if (CombatRules.isPlayerAttackBlocked(phase, attackerRecord, now)) {
            for (LivingEntity target : event.getAffectedEntities()) {
                if (target instanceof Player victim && !victim.getUniqueId().equals(attacker.getUniqueId())) {
                    event.setIntensity(victim, 0.0);
                }
            }
            return;
        }

        if (phase == GamePhase.SURVIVAL && attackerRecord != null && attackerRecord.isAlive()) {
            long tagMs = gameManager.getSettings().combatTagSeconds() * 1000L;
            for (LivingEntity target : event.getAffectedEntities()) {
                if (target instanceof Player victim && !victim.getUniqueId().equals(attacker.getUniqueId())
                        && event.getIntensity(victim) > 0.0) {
                    PlayerRecord victimRecord = gameManager.getRecord(victim.getUniqueId());
                    if (victimRecord != null && victimRecord.isAlive()) {
                        victimRecord.tagInCombat(now, tagMs);
                        attackerRecord.tagInCombat(now, tagMs);
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAreaEffectCloud(AreaEffectCloudApplyEvent event) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) return;
        AreaEffectCloud cloud = event.getEntity();
        if (!(cloud.getSource() instanceof Player attacker)) return;

        boolean hasHarmful = false;
        for (PotionEffect effect : cloud.getCustomEffects()) {
            if (HARMFUL_EFFECTS.contains(effect.getType())) {
                hasHarmful = true;
                break;
            }
        }
        if (!hasHarmful && cloud.getBasePotionType() != null) {
            for (PotionEffect effect : cloud.getBasePotionType().getPotionEffects()) {
                if (HARMFUL_EFFECTS.contains(effect.getType())) {
                    hasHarmful = true;
                    break;
                }
            }
        }
        if (!hasHarmful) return;

        PlayerRecord attackerRecord = gameManager.getRecord(attacker.getUniqueId());
        long now = System.currentTimeMillis();
        if (CombatRules.isPlayerAttackBlocked(phase, attackerRecord, now)) {
            event.getAffectedEntities().removeIf(target ->
                    target instanceof Player victim && !victim.getUniqueId().equals(attacker.getUniqueId()));
            return;
        }

        if (phase == GamePhase.SURVIVAL && attackerRecord != null && attackerRecord.isAlive()) {
            long tagMs = gameManager.getSettings().combatTagSeconds() * 1000L;
            for (LivingEntity target : event.getAffectedEntities()) {
                if (target instanceof Player victim && !victim.getUniqueId().equals(attacker.getUniqueId())) {
                    PlayerRecord victimRecord = gameManager.getRecord(victim.getUniqueId());
                    if (victimRecord != null && victimRecord.isAlive()) {
                        victimRecord.tagInCombat(now, tagMs);
                        attackerRecord.tagInCombat(now, tagMs);
                    }
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) return;

        Player victim = event.getEntity();
        PlayerRecord victimRecord = gameManager.getRecord(victim.getUniqueId());
        if (victimRecord == null || !victimRecord.isAlive()) return;

        // Never show vanilla death messages
        event.deathMessage(null);

        // Save location for death head & respawn-as-spectator spot
        org.bukkit.Location deathLoc = victim.getLocation().clone();
        pendingRespawnLocations.put(victim.getUniqueId(), deathLoc);

        // Spawn player head with name label; vanilla death handles normal item drops
        gameManager.spawnDeathHead(deathLoc, victimRecord.getName(), victim.getUniqueId());

        // Evaluate attacker penalty if killed by another player (direct, projectile, TNT, etc.)
        Player attacker = resolveDeathAttacker(event);
        if (attacker != null && !attacker.getUniqueId().equals(victim.getUniqueId())) {
            PlayerRecord attackerRecord = gameManager.getRecord(attacker.getUniqueId());
            if (attackerRecord != null && attackerRecord.isAlive()) {
                applyAttackerPenalty(attacker, attackerRecord, victimRecord, false, System.currentTimeMillis());
            }
        }

        // Mark dead immediately, clear shields, play global death sound, check win condition
        gameManager.eliminatePlayer(victimRecord, true, false);

        // Auto-respawn as spectator 1 tick later so player doesn't sit on death screen
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (victim.isOnline() && victim.isDead()) {
                victim.spigot().respawn();
            }
        }, 1L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        org.bukkit.Location loc = pendingRespawnLocations.remove(event.getPlayer().getUniqueId());
        if (loc != null) {
            event.setRespawnLocation(loc);
        }
        if (gameManager.getPhase().isActive() && gameManager.isSpectator(event.getPlayer().getUniqueId())) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (event.getPlayer().isOnline() && gameManager.getPhase().isActive()) {
                    gameManager.makeSpectator(event.getPlayer());
                }
            });
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFoodChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (gameManager.getPhase().isMeeting() && gameManager.isAliveParticipant(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    private void applyAttackerPenalty(Player attacker, PlayerRecord attackerRecord,
                                      PlayerRecord victimRecord, boolean wasShieldPop, long now) {
        CombatRules.PenaltyAction action = CombatRules.evaluateAttackerPenalty(
                attackerRecord.getRole(), victimRecord.getRole());
        switch (action) {
            case START_KILLER_COOLDOWN -> {
                // Silent: killers never get any message after a kill or shield pop
                long cdMs = gameManager.getSettings().killerCooldownSeconds() * 1000L;
                attackerRecord.startKillerCooldown(now, cdMs);
            }
            case START_INNOCENT_COUNTDOWN -> {
                long penaltySec = gameManager.getSettings().innocentCountdownSeconds();
                attackerRecord.startInnocentCountdown(now, penaltySec * 1000L);
                attacker.sendMessage(Component.text(
                        (wasShieldPop ? "Warning: You triggered a shield on an innocent! " : "Warning: You killed an innocent player! ")
                                + "You will die in " + GameManager.formatDuration(penaltySec) + ".",
                        NamedTextColor.RED
                ));
            }
            case NONE -> {}
        }
    }

    private Player resolveAttacker(EntityDamageEvent event) {
        Entity causing = event.getDamageSource().getCausingEntity();
        Player fromCausing = unwrapPlayerSource(causing);
        if (fromCausing != null) return fromCausing;

        if (event instanceof EntityDamageByEntityEvent byEntity) {
            return unwrapPlayerSource(byEntity.getDamager());
        }
        return null;
    }

    private Player resolveDeathAttacker(PlayerDeathEvent event) {
        Player fromCausing = unwrapPlayerSource(event.getDamageSource().getCausingEntity());
        if (fromCausing != null) return fromCausing;
        return event.getEntity().getKiller();
    }

    private Player unwrapPlayerSource(Entity entity) {
        if (entity == null) return null;
        if (entity instanceof Player p) return p;
        if (entity instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        if (entity instanceof TNTPrimed tnt && tnt.getSource() instanceof Player p) return p;
        if (entity instanceof AreaEffectCloud cloud && cloud.getSource() instanceof Player p) return p;
        if (entity instanceof EvokerFangs fangs && fangs.getOwner() instanceof Player p) return p;
        if (entity instanceof Tameable tame && tame.getOwner() instanceof Player p) return p;
        return null;
    }
}
