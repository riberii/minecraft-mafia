package dev.riberii.mafia.game;

import dev.riberii.mafia.core.CombatRules;
import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.HungerRules;
import dev.riberii.mafia.core.ImpostorRules;
import dev.riberii.mafia.core.PlayerRecord;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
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
import org.bukkit.event.player.PlayerItemConsumeEvent;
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
    private ImpostorAbilityManager impostorAbilities;
    private final Map<UUID, org.bukkit.Location> pendingRespawnLocations = new HashMap<>();

    public CombatListener(JavaPlugin plugin, GameManager gameManager) {
        this.plugin = plugin;
        this.gameManager = gameManager;
    }

    public void setImpostorAbilities(ImpostorAbilityManager impostorAbilities) {
        this.impostorAbilities = impostorAbilities;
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

        if (phase.isMeeting()) {
            event.setCancelled(true);
            return;
        }

        // 3-second no-damage grace after teleporting into Final Showdown
        if (gameManager.isShowdownGraceActive()) {
            event.setCancelled(true);
            return;
        }

        Player attacker = resolveAttacker(event);
        boolean isOtherPlayerAttack = attacker != null && !attacker.getUniqueId().equals(victim.getUniqueId());

        // Grace period protection
        if (phase == GamePhase.GRACE) {
            if (gameManager.getSettings().graceBlockAllDamage() || isOtherPlayerAttack) {
                event.setCancelled(true);
                return;
            }
        }

        long now = System.currentTimeMillis();
        PlayerRecord attackerRecord = isOtherPlayerAttack ? gameManager.getRecord(attacker.getUniqueId()) : null;

        // Killer on cooldown (or grace) cannot harm ANY player at all
        if (isOtherPlayerAttack && CombatRules.isPlayerAttackBlocked(phase, attackerRecord, now)) {
            event.setCancelled(true);
            return;
        }

        // Impostor damage buff (melee & own projectiles only, players only, BEFORE lethal/shield checks)
        if (isOtherPlayerAttack && attackerRecord != null && attackerRecord.getRole().isKiller()
                && isDirectOrProjectileHit(event)) {
            double mult = gameManager.getSettings().killerDamageMultiplier();
            if (mult > 1.0) {
                double boosted = ImpostorRules.applyKillerDamageMultiplier(event.getDamage(), attackerRecord.getRole(), mult);
                event.setDamage(boosted);
            }
        }

        // Break Sneaky invisibility IMMEDIATELY when entering combat (attacker or victim, first hit, lethal, projectile, shield pop)
        if (isOtherPlayerAttack && impostorAbilities != null) {
            if (attackerRecord != null && impostorAbilities.isCurrentlyInvisible(attacker.getUniqueId())) {
                impostorAbilities.endSneakyInvis(attacker.getUniqueId(), "Your Shadow Cloak broke because you entered combat!");
            }
            if (impostorAbilities.isCurrentlyInvisible(victim.getUniqueId())) {
                impostorAbilities.endSneakyInvis(victim.getUniqueId(), "Your Shadow Cloak broke because you were attacked!");
            }
        }

        double finalDamage = event.getFinalDamage();
        boolean wouldBeLethal = victim.getHealth() - finalDamage <= 0.0;

        // Doctor shield intercepts lethal damage (after multiplier!)
        if (wouldBeLethal && gameManager.getShields().isShielded(victim.getUniqueId())) {
            event.setCancelled(true);
            gameManager.popShieldAndSave(victim, victimRecord, false);
            if (isOtherPlayerAttack && attackerRecord != null) {
                applyAttackerPenalty(attacker, attackerRecord, victimRecord, true, now);
            }
            return;
        }

        // Tag both players in combat for anti-combat-logging (combat phases, non-lethal hits too)
        if (phase.isCombatPhase() && isOtherPlayerAttack && attackerRecord != null && attackerRecord.isAlive()
                && !wouldBeLethal && event.getFinalDamage() > 0.0) {
            long tagMs = gameManager.getSettings().combatTagSeconds() * 1000L;
            victimRecord.tagInCombat(now, tagMs);
            attackerRecord.tagInCombat(now, tagMs);
        }
    }

    private boolean isDirectOrProjectileHit(EntityDamageEvent event) {
        if (!(event instanceof EntityDamageByEntityEvent byEntity)) return false;
        Entity damager = byEntity.getDamager();
        if (damager instanceof Player) return true;
        return damager instanceof Projectile proj && proj.getShooter() instanceof Player;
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

        if (phase.isCombatPhase() && attackerRecord != null && attackerRecord.isAlive()) {
            long tagMs = gameManager.getSettings().combatTagSeconds() * 1000L;
            for (LivingEntity target : event.getAffectedEntities()) {
                if (target instanceof Player victim && !victim.getUniqueId().equals(attacker.getUniqueId())
                        && event.getIntensity(victim) > 0.0) {
                    PlayerRecord victimRecord = gameManager.getRecord(victim.getUniqueId());
                    if (victimRecord != null && victimRecord.isAlive()) {
                        victimRecord.tagInCombat(now, tagMs);
                        attackerRecord.tagInCombat(now, tagMs);
                        if (impostorAbilities != null) {
                            impostorAbilities.endSneakyInvis(attacker.getUniqueId(), "Your Shadow Cloak broke because you entered combat!");
                            impostorAbilities.endSneakyInvis(victim.getUniqueId(), "Your Shadow Cloak broke because you were attacked!");
                        }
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

        if (phase.isCombatPhase() && attackerRecord != null && attackerRecord.isAlive()) {
            long tagMs = gameManager.getSettings().combatTagSeconds() * 1000L;
            for (LivingEntity target : event.getAffectedEntities()) {
                if (target instanceof Player victim && !victim.getUniqueId().equals(attacker.getUniqueId())) {
                    PlayerRecord victimRecord = gameManager.getRecord(victim.getUniqueId());
                    if (victimRecord != null && victimRecord.isAlive()) {
                        victimRecord.tagInCombat(now, tagMs);
                        attackerRecord.tagInCombat(now, tagMs);
                        if (impostorAbilities != null) {
                            impostorAbilities.endSneakyInvis(attacker.getUniqueId(), "Your Shadow Cloak broke because you entered combat!");
                            impostorAbilities.endSneakyInvis(victim.getUniqueId(), "Your Shadow Cloak broke because you were attacked!");
                        }
                    }
                }
            }
        }
    }

    /** Milk must NOT clear Lights Out blindness; re-apply remaining duration 1 tick after drinking. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsumeMilk(PlayerItemConsumeEvent event) {
        if (event.getItem().getType() != Material.MILK_BUCKET) return;
        if (impostorAbilities == null || !gameManager.getPhase().isActive()) return;
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                impostorAbilities.reapplyLightsOutAfterMilk(player);
            }
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        GamePhase phase = gameManager.getPhase();
        if (!phase.isActive()) return;

        Player victim = event.getEntity();
        PlayerRecord victimRecord = gameManager.getRecord(victim.getUniqueId());
        if (victimRecord == null || !victimRecord.isAlive()) return;

        event.deathMessage(null);

        org.bukkit.Location deathLoc = victim.getLocation().clone();
        pendingRespawnLocations.put(victim.getUniqueId(), deathLoc);

        gameManager.spawnDeathHead(deathLoc, victimRecord.getName(), victim.getUniqueId());

        Player attacker = resolveDeathAttacker(event);
        if (attacker != null && !attacker.getUniqueId().equals(victim.getUniqueId())) {
            PlayerRecord attackerRecord = gameManager.getRecord(attacker.getUniqueId());
            if (attackerRecord != null && attackerRecord.isAlive()) {
                applyAttackerPenalty(attacker, attackerRecord, victimRecord, false, System.currentTimeMillis());
            }
        }

        gameManager.eliminatePlayer(victimRecord, true, false);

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
        if (HungerRules.isHungerFrozen(gameManager.getPhase(), gameManager.isAliveParticipant(player.getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    private void applyAttackerPenalty(Player attacker, PlayerRecord attackerRecord,
                                      PlayerRecord victimRecord, boolean wasShieldPop, long now) {
        CombatRules.PenaltyAction action = CombatRules.evaluateAttackerPenalty(
                attackerRecord, victimRecord.getRole());
        switch (action) {
            case START_KILLER_COOLDOWN -> {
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
