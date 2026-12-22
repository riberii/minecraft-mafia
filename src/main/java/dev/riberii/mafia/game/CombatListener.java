package dev.riberii.mafia.game;

import dev.riberii.mafia.core.CombatRules;
import dev.riberii.mafia.core.GamePhase;
import dev.riberii.mafia.core.PlayerRecord;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class CombatListener implements Listener {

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

        // Grace period protection
        if (phase == GamePhase.GRACE) {
            if (gameManager.getSettings().graceBlockAllDamage() || attacker != null) {
                event.setCancelled(true);
                return;
            }
        }

        long now = System.currentTimeMillis();
        PlayerRecord attackerRecord = attacker != null ? gameManager.getRecord(attacker.getUniqueId()) : null;
        double finalDamage = event.getFinalDamage();
        boolean wouldBeLethal = victim.getHealth() - finalDamage <= 0.0;

        // Killer cooldown blocks finishing blows (direct hits & projectiles)
        if (wouldBeLethal && attackerRecord != null && !attacker.getUniqueId().equals(victim.getUniqueId())
                && CombatRules.isFinishingBlowBlocked(attackerRecord, now)) {
            double capped = Math.max(0.0, victim.getHealth() - 1.0);
            event.setDamage(Math.min(event.getDamage(), capped));
            // Fallback clamp if armor math leaves it lethal
            if (victim.getHealth() - event.getFinalDamage() <= 0.0) {
                event.setCancelled(true);
            }
            long remSec = (attackerRecord.getRemainingKillerCooldownMs(now) + 999L) / 1000L;
            attacker.sendActionBar(Component.text("Kill cooldown active: " + GameManager.formatDuration(remSec), NamedTextColor.RED));
            return;
        }

        // Doctor shield intercepts lethal damage (including fall, lava, mobs, PvP, projectiles)
        if (wouldBeLethal && gameManager.getShields().isShielded(victim.getUniqueId())) {
            event.setCancelled(true);
            gameManager.popShieldAndSave(victim, victimRecord, false);
            if (attacker != null && attackerRecord != null && !attacker.getUniqueId().equals(victim.getUniqueId())) {
                applyAttackerPenalty(attacker, attackerRecord, victimRecord, true, now);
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

        // Evaluate attacker penalty if killed by another player (direct or projectile)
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
                long cdMs = gameManager.getSettings().killerCooldownSeconds() * 1000L;
                attackerRecord.startKillerCooldown(now, cdMs);
                if (wasShieldPop) {
                    attacker.sendMessage(Component.text("Your target's shield popped! Kill cooldown started ("
                            + GameManager.formatDuration(gameManager.getSettings().killerCooldownSeconds()) + ").", NamedTextColor.YELLOW));
                }
            }
            case REMIND_AND_START_KILLER_COOLDOWN -> {
                long cdMs = gameManager.getSettings().killerCooldownSeconds() * 1000L;
                attackerRecord.startKillerCooldown(now, cdMs);
                attacker.sendMessage(Component.text(
                        (wasShieldPop ? "You popped a shield on an innocent player! " : "Reminder: You killed an innocent player. ")
                                + "Cooldown: " + GameManager.formatDuration(gameManager.getSettings().killerCooldownSeconds()) + ".",
                        NamedTextColor.RED
                ));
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
        if (event instanceof EntityDamageByEntityEvent byEntity) {
            Entity damager = byEntity.getDamager();
            if (damager instanceof Player p) return p;
            if (damager instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        }
        return null;
    }

    private Player resolveDeathAttacker(PlayerDeathEvent event) {
        Entity causing = event.getDamageSource().getCausingEntity();
        if (causing instanceof Player p) return p;
        if (causing instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return event.getEntity().getKiller();
    }
}
