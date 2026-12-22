package dev.riberii.mafia.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CoreRulesTest {

    @Test
    void roleValidationAllowsAnyPlayerCountAboveZeroWhileCheckingRoleRatios() {
        assertFalse(RoleAllocator.validate(0, 0, 0, 0, 1, Integer.MAX_VALUE).valid()); // 0 players
        assertTrue(RoleAllocator.validate(1, 0, 0, 0, 1, Integer.MAX_VALUE).valid());  // 1 player allowed
        assertTrue(RoleAllocator.validate(3, 1, 1, 1, 1, Integer.MAX_VALUE).valid());  // 3 players allowed
        assertTrue(RoleAllocator.validate(50, 5, 2, 1, 1, Integer.MAX_VALUE).valid()); // >30 players allowed
        assertFalse(RoleAllocator.validate(6, 3, 0, 0, 1, Integer.MAX_VALUE).valid()); // killers == half
        assertFalse(RoleAllocator.validate(6, 4, 0, 0, 1, Integer.MAX_VALUE).valid()); // killers > half
        assertFalse(RoleAllocator.validate(5, 2, 2, 2, 1, Integer.MAX_VALUE).valid()); // specials > players
        assertTrue(RoleAllocator.validate(25, 5, 2, 1, 1, Integer.MAX_VALUE).valid());
    }

    @Test
    void roleAssignmentProducesExactCounts() {
        List<UUID> ids = List.of(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        Map<UUID, Role> roles = RoleAllocator.assign(ids, 2, 1, 1, new Random(42));
        assertEquals(6, roles.size());
        assertEquals(2, roles.values().stream().filter(r -> r == Role.KILLER).count());
        assertEquals(1, roles.values().stream().filter(r -> r == Role.DETECTIVE).count());
        assertEquals(1, roles.values().stream().filter(r -> r == Role.DOCTOR).count());
        assertEquals(2, roles.values().stream().filter(r -> r == Role.INNOCENT).count());
    }

    @Test
    void winCheckerHandlesTownKillerParityAndDraw() {
        PlayerRecord k = new PlayerRecord(UUID.randomUUID(), "K", Role.KILLER, 0);
        PlayerRecord i1 = new PlayerRecord(UUID.randomUUID(), "I1", Role.INNOCENT, 0);
        PlayerRecord i2 = new PlayerRecord(UUID.randomUUID(), "I2", Role.DOCTOR, 0);

        assertTrue(WinChecker.check(List.of(k, i1, i2)).isEmpty());

        i1.markDead(true);
        assertEquals(Optional.of(WinResult.KILLERS_WIN), WinChecker.check(List.of(k, i1, i2)));

        k.markDead(true);
        assertEquals(Optional.of(WinResult.TOWN_WIN), WinChecker.check(List.of(k, i1, i2)));

        i2.markDead(true);
        assertEquals(Optional.of(WinResult.DRAW), WinChecker.check(List.of(k, i1, i2)));
    }

    @Test
    void combatRulesBlockAllAttacksDuringGraceOrCooldownAndHaveNoKillerReminder() {
        // Killers get cooldown only — no reminder distinction between innocent and killer
        assertEquals(CombatRules.PenaltyAction.START_KILLER_COOLDOWN,
                CombatRules.evaluateAttackerPenalty(Role.KILLER, Role.INNOCENT));
        assertEquals(CombatRules.PenaltyAction.START_KILLER_COOLDOWN,
                CombatRules.evaluateAttackerPenalty(Role.KILLER, Role.DOCTOR));
        assertEquals(CombatRules.PenaltyAction.START_KILLER_COOLDOWN,
                CombatRules.evaluateAttackerPenalty(Role.KILLER, Role.KILLER));
        assertEquals(CombatRules.PenaltyAction.START_INNOCENT_COUNTDOWN,
                CombatRules.evaluateAttackerPenalty(Role.INNOCENT, Role.DETECTIVE));
        assertEquals(CombatRules.PenaltyAction.NONE,
                CombatRules.evaluateAttackerPenalty(Role.INNOCENT, Role.KILLER));

        PlayerRecord killer = new PlayerRecord(UUID.randomUUID(), "K", Role.KILLER, 0);
        PlayerRecord innocent = new PlayerRecord(UUID.randomUUID(), "I", Role.INNOCENT, 0);

        // During GRACE, everyone's attacks against players are blocked
        assertTrue(CombatRules.isPlayerAttackBlocked(GamePhase.GRACE, killer, 1000L));
        assertTrue(CombatRules.isPlayerAttackBlocked(GamePhase.GRACE, innocent, 1000L));

        // During SURVIVAL, killer on cooldown is blocked from harming anyone
        assertFalse(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, killer, 1000L));
        killer.startKillerCooldown(1000L, 5000L);
        assertTrue(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, killer, 3000L));
        assertFalse(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, killer, 6000L));
        assertFalse(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, innocent, 3000L));
    }

    @Test
    void countdownPausesWhileDisconnectedAndResumesOnRejoin() {
        PlayerRecord innocent = new PlayerRecord(UUID.randomUUID(), "I", Role.INNOCENT, 0);
        innocent.startInnocentCountdown(1_000L, 300_000L); // 5 min = 300s
        assertTrue(innocent.hasActiveCountdown());
        assertFalse(innocent.isCountdownPaused());
        assertEquals(240_000L, innocent.getRemainingCountdownMs(61_000L));

        // Disconnect 60s in -> pause with 240s remaining
        innocent.setDisconnected(true);
        innocent.pauseInnocentCountdown(61_000L);
        assertTrue(innocent.hasActiveCountdown());
        assertTrue(innocent.isCountdownPaused());
        assertEquals(0L, innocent.getInnocentCountdownEndMs());
        assertEquals(240_000L, innocent.getRemainingCountdownMs(999_999L));

        // Rejoin 10 minutes later -> still has full 240s remaining
        innocent.setDisconnected(false);
        innocent.resumeInnocentCountdown(661_000L);
        assertFalse(innocent.isCountdownPaused());
        assertEquals(901_000L, innocent.getInnocentCountdownEndMs());
        assertEquals(240_000L, innocent.getRemainingCountdownMs(661_000L));

        // Killing another innocent does not extend existing countdown
        innocent.startInnocentCountdown(700_000L, 300_000L);
        assertEquals(901_000L, innocent.getInnocentCountdownEndMs());

        // Death clears countdown completely
        innocent.markDead(true);
        assertFalse(innocent.hasActiveCountdown());
        assertFalse(innocent.isCountdownPaused());
    }

    @Test
    void shieldRulesHandlePlaceMovePopAndDoctorDeath() {
        UUID doc = UUID.randomUUID();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();

        ShieldRules shields = new ShieldRules();
        shields.registerDoctor(doc, 2);

        assertEquals(ShieldRules.PlaceResult.SELF_NOT_ALLOWED, shields.placeShield(doc, doc, true, true));
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc, a, true, true));
        assertEquals(ShieldRules.PlaceResult.ALREADY_SHIELDED, shields.placeShield(doc, a, true, true));
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc, b, true, true));
        assertEquals(ShieldRules.PlaceResult.NEED_MOVE_CHOICE, shields.placeShield(doc, c, true, true));

        // Move keeps charges at 2
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.moveShield(doc, a, c, true, true));
        assertFalse(shields.isShielded(a));
        assertTrue(shields.isShielded(c));
        assertEquals(2, shields.getRemainingCharges(doc));

        // Pop permanently consumes 1 charge
        assertTrue(shields.popShield(c));
        assertFalse(shields.isShielded(c));
        assertEquals(1, shields.getRemainingCharges(doc));
        assertTrue(shields.needsMoveSelection(doc)); // 1 active (b) == 1 remaining

        // Doctor death removes remaining shields
        Set<UUID> cleared = shields.onDoctorDied(doc);
        assertEquals(Set.of(b), cleared);
        assertFalse(shields.isShielded(b));
        assertEquals(0, shields.getRemainingCharges(doc));
    }

    @Test
    void multipleDoctorsEachHaveTwoIndependentShields() {
        UUID doc1 = UUID.randomUUID();
        UUID doc2 = UUID.randomUUID();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID p4 = UUID.randomUUID();
        UUID p5 = UUID.randomUUID();

        ShieldRules shields = new ShieldRules();
        shields.registerDoctor(doc1, 2);
        shields.registerDoctor(doc2, 2);

        assertEquals(2, shields.getRemainingCharges(doc1));
        assertEquals(2, shields.getRemainingCharges(doc2));

        // Doctor 1 places 2 shields
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc1, p1, true, true));
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc1, p2, true, true));
        assertEquals(ShieldRules.PlaceResult.NEED_MOVE_CHOICE, shields.placeShield(doc1, p3, true, true));

        // Doctor 2 cannot double-shield p1, but has 2 independent shields for p3 and p4
        assertEquals(ShieldRules.PlaceResult.ALREADY_SHIELDED, shields.placeShield(doc2, p1, true, true));
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc2, p3, true, true));
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc2, p4, true, true));
        assertEquals(ShieldRules.PlaceResult.NEED_MOVE_CHOICE, shields.placeShield(doc2, p5, true, true));

        // Popping p3 consumes only doctor 2's charge
        assertTrue(shields.popShield(p3));
        assertEquals(2, shields.getRemainingCharges(doc1));
        assertEquals(1, shields.getRemainingCharges(doc2));

        // Doctor 1 dying clears only p1 and p2; doctor 2's shield on p4 stays intact
        Set<UUID> cleared = shields.onDoctorDied(doc1);
        assertEquals(Set.of(p1, p2), cleared);
        assertFalse(shields.isShielded(p1));
        assertFalse(shields.isShielded(p2));
        assertTrue(shields.isShielded(p4));
        assertEquals(1, shields.getRemainingCharges(doc2));
    }

    @Test
    void voteTallyHandlesChangeableVotesSkipAndTie() {
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        UUID v3 = UUID.randomUUID();
        List<UUID> all = List.of(v1, v2, v3);

        VoteTally tally = new VoteTally();
        tally.castVote(v1, v2);
        tally.castVote(v1, v3); // changed vote
        tally.castVote(v2, v3);
        // v3 does not vote -> skip

        VoteTally.TallyResult result = tally.tally(all, all);
        assertEquals(Optional.of(v3), result.electedTarget());
        assertEquals(1, result.skipCount());
        assertFalse(result.tied());

        // Tie between v2 and v3
        tally.clear();
        tally.castVote(v1, v2);
        tally.castVote(v2, v3);
        VoteTally.TallyResult tieResult = tally.tally(all, all);
        assertTrue(tieResult.electedTarget().isEmpty());
        assertTrue(tieResult.tied());

        // Skip wins
        tally.clear();
        tally.castVote(v1, v2);
        VoteTally.TallyResult skipWins = tally.tally(all, all);
        assertTrue(skipWins.electedTarget().isEmpty());
        assertEquals(2, skipWins.skipCount());
    }

    @Test
    void combatTagTracksExpiryExtensionAndClearsOnDeath() {
        PlayerRecord p = new PlayerRecord(UUID.randomUUID(), "P", Role.INNOCENT, 0);
        assertFalse(p.isInCombat(1_000L));
        assertEquals(0L, p.getRemainingCombatTagMs(1_000L));

        p.tagInCombat(1_000L, 15_000L);
        assertTrue(p.isInCombat(1_000L));
        assertTrue(p.isInCombat(15_999L));
        assertEquals(5_000L, p.getRemainingCombatTagMs(11_000L));
        assertFalse(p.isInCombat(16_000L));

        // Extending refreshes combat tag forward, never shortens it
        p.tagInCombat(10_000L, 15_000L);
        assertEquals(15_000L, p.getRemainingCombatTagMs(10_000L));
        p.tagInCombat(12_000L, 5_000L);
        assertEquals(13_000L, p.getRemainingCombatTagMs(12_000L));

        // Death clears combat tag immediately
        p.markDead(false);
        assertFalse(p.isInCombat(12_000L));
        assertEquals(0L, p.getRemainingCombatTagMs(12_000L));
    }

    @Test
    void gamePhaseHelpersMatchActiveAndMeetingStates() {
        assertFalse(GamePhase.IDLE.isActive());
        assertFalse(GamePhase.ENDED.isActive());
        assertTrue(GamePhase.GRACE.isActive());
        assertTrue(GamePhase.SURVIVAL.isActive());
        assertTrue(GamePhase.DISCUSSION.isActive());
        assertTrue(GamePhase.VOTE.isActive());
        assertTrue(GamePhase.TALLY.isActive());

        assertFalse(GamePhase.IDLE.isMeeting());
        assertFalse(GamePhase.GRACE.isMeeting());
        assertFalse(GamePhase.SURVIVAL.isMeeting());
        assertTrue(GamePhase.DISCUSSION.isMeeting());
        assertTrue(GamePhase.VOTE.isMeeting());
        assertTrue(GamePhase.TALLY.isMeeting());
        assertFalse(GamePhase.ENDED.isMeeting());
    }
}
