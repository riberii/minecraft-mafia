package dev.riberii.mafia.core;

import java.util.Objects;
import java.util.UUID;

public final class PlayerRecord {

    private final UUID uuid;
    private String name;
    private final Role role;
    private PlayerStatus status = PlayerStatus.ALIVE;
    private long killerCooldownEndMs = 0L;
    private long innocentCountdownEndMs = 0L;
    private long pausedCountdownRemainingMs = 0L;
    private long combatTagEndMs = 0L;
    private long sneakyInvisEndMs = 0L;
    private long sneakyCooldownEndMs = 0L;
    private long lightsOutBlindEndMs = 0L;
    private int detectiveRevealsLeft;
    private int vigilanteFreeKillsLeft;
    private boolean pendingDeathAnnouncement = false;
    private boolean disconnected = false;

    public PlayerRecord(UUID uuid, String name, Role role, int detectiveRevealsLeft) {
        this(uuid, name, role, detectiveRevealsLeft, 0);
    }

    public PlayerRecord(UUID uuid, String name, Role role, int detectiveRevealsLeft, int vigilanteFreeKillsLeft) {
        this.uuid = Objects.requireNonNull(uuid, "uuid");
        this.name = Objects.requireNonNull(name, "name");
        this.role = Objects.requireNonNull(role, "role");
        this.detectiveRevealsLeft = Math.max(0, detectiveRevealsLeft);
        this.vigilanteFreeKillsLeft = Math.max(0, vigilanteFreeKillsLeft);
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.isBlank()) {
            this.name = name;
        }
    }

    public Role getRole() {
        return role;
    }

    public PlayerStatus getStatus() {
        return status;
    }

    public boolean isAlive() {
        return status == PlayerStatus.ALIVE;
    }

    public void markDead(boolean announceAtNextMeeting) {
        this.status = PlayerStatus.DEAD_SPECTATOR;
        this.innocentCountdownEndMs = 0L;
        this.pausedCountdownRemainingMs = 0L;
        this.killerCooldownEndMs = 0L;
        this.combatTagEndMs = 0L;
        this.sneakyInvisEndMs = 0L;
        this.sneakyCooldownEndMs = 0L;
        this.lightsOutBlindEndMs = 0L;
        this.pendingDeathAnnouncement = announceAtNextMeeting;
    }

    public boolean isPendingDeathAnnouncement() {
        return pendingDeathAnnouncement;
    }

    public void clearPendingDeathAnnouncement() {
        this.pendingDeathAnnouncement = false;
    }

    public long getKillerCooldownEndMs() {
        return killerCooldownEndMs;
    }

    public boolean isOnKillerCooldown(long nowMs) {
        return role.isKiller() && nowMs < killerCooldownEndMs;
    }

    public long getRemainingKillerCooldownMs(long nowMs) {
        return Math.max(0L, killerCooldownEndMs - nowMs);
    }

    public void startKillerCooldown(long nowMs, long durationMs) {
        if (durationMs > 0) {
            this.killerCooldownEndMs = nowMs + durationMs;
        }
    }

    public boolean hasActiveCountdown() {
        return innocentCountdownEndMs > 0L || pausedCountdownRemainingMs > 0L;
    }

    public boolean isCountdownPaused() {
        return pausedCountdownRemainingMs > 0L;
    }

    public long getInnocentCountdownEndMs() {
        return innocentCountdownEndMs;
    }

    public long getRemainingCountdownMs(long nowMs) {
        if (pausedCountdownRemainingMs > 0L) {
            return pausedCountdownRemainingMs;
        }
        return innocentCountdownEndMs > 0L ? Math.max(0L, innocentCountdownEndMs - nowMs) : 0L;
    }

    public void startInnocentCountdown(long nowMs, long durationMs) {
        if (durationMs <= 0) return;
        // Keep an existing earlier countdown so killing again cannot extend it
        if (!hasActiveCountdown()) {
            this.innocentCountdownEndMs = nowMs + durationMs;
            this.pausedCountdownRemainingMs = 0L;
        }
    }

    public void pauseInnocentCountdown(long nowMs) {
        if (innocentCountdownEndMs > 0L) {
            long rem = Math.max(0L, innocentCountdownEndMs - nowMs);
            this.pausedCountdownRemainingMs = rem;
            this.innocentCountdownEndMs = 0L;
        }
    }

    public void resumeInnocentCountdown(long nowMs) {
        if (pausedCountdownRemainingMs > 0L) {
            this.innocentCountdownEndMs = nowMs + pausedCountdownRemainingMs;
            this.pausedCountdownRemainingMs = 0L;
        }
    }

    public void clearCountdown() {
        this.innocentCountdownEndMs = 0L;
        this.pausedCountdownRemainingMs = 0L;
    }

    public boolean isInCombat(long nowMs) {
        return isAlive() && nowMs < combatTagEndMs;
    }

    public long getRemainingCombatTagMs(long nowMs) {
        return isAlive() ? Math.max(0L, combatTagEndMs - nowMs) : 0L;
    }

    public void tagInCombat(long nowMs, long durationMs) {
        if (durationMs > 0 && isAlive()) {
            this.combatTagEndMs = Math.max(this.combatTagEndMs, nowMs + durationMs);
        }
    }

    public void clearCombatTag() {
        this.combatTagEndMs = 0L;
    }

    // --- Sneaky Murderer invisibility ---

    public boolean isSneakyInvisible(long nowMs) {
        return isAlive() && role.isSneaky() && nowMs < sneakyInvisEndMs;
    }

    public long getRemainingSneakyInvisMs(long nowMs) {
        return isAlive() ? Math.max(0L, sneakyInvisEndMs - nowMs) : 0L;
    }

    public void startSneakyInvis(long nowMs, long durationMs) {
        if (durationMs > 0 && isAlive() && role.isSneaky()) {
            this.sneakyInvisEndMs = nowMs + durationMs;
        }
    }

    public void endSneakyInvis() {
        this.sneakyInvisEndMs = 0L;
    }

    public boolean isOnSneakyCooldown(long nowMs) {
        return isAlive() && role.isSneaky() && nowMs < sneakyCooldownEndMs;
    }

    public long getRemainingSneakyCooldownMs(long nowMs) {
        return isAlive() ? Math.max(0L, sneakyCooldownEndMs - nowMs) : 0L;
    }

    public void startSneakyCooldown(long nowMs, long cooldownMs) {
        if (cooldownMs > 0 && isAlive() && role.isSneaky()) {
            this.sneakyCooldownEndMs = nowMs + cooldownMs;
        }
    }

    // --- Lights Out blindness ---

    public boolean isLightsOutBlinded(long nowMs) {
        return isAlive() && !role.isKiller() && nowMs < lightsOutBlindEndMs;
    }

    public long getRemainingLightsOutMs(long nowMs) {
        return isAlive() ? Math.max(0L, lightsOutBlindEndMs - nowMs) : 0L;
    }

    public void applyLightsOutBlindness(long nowMs, long durationMs) {
        if (durationMs > 0 && isAlive() && !role.isKiller()) {
            this.lightsOutBlindEndMs = nowMs + durationMs;
        }
    }

    public void clearLightsOutBlindness() {
        this.lightsOutBlindEndMs = 0L;
    }

    public int getDetectiveRevealsLeft() {
        return detectiveRevealsLeft;
    }

    public boolean consumeDetectiveReveal() {
        if (detectiveRevealsLeft <= 0) return false;
        detectiveRevealsLeft--;
        return true;
    }

    public boolean grantDetectiveReveal(int maxReveals) {
        if (detectiveRevealsLeft >= maxReveals) return false;
        detectiveRevealsLeft++;
        return true;
    }

    public int getVigilanteFreeKillsLeft() {
        return vigilanteFreeKillsLeft;
    }

    public boolean consumeVigilanteFreeKill() {
        if (vigilanteFreeKillsLeft <= 0) return false;
        vigilanteFreeKillsLeft--;
        return true;
    }

    public boolean isDisconnected() {
        return disconnected;
    }

    public void setDisconnected(boolean disconnected) {
        this.disconnected = disconnected;
    }
}
