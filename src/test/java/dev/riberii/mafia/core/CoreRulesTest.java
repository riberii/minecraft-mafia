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
    void roleValidationRefusesTooFewOrTooManyKillersOrSpecials() {
        assertFalse(RoleAllocator.validate(2, 0, 0, 0, 3, 30).valid());
        assertFalse(RoleAllocator.validate(31, 5, 2, 1, 25, 30).valid());
        assertFalse(RoleAllocator.validate(6, 3, 0, 0, 3, 30).valid()); // killers == half
        assertFalse(RoleAllocator.validate(6, 4, 0, 0, 3, 30).valid()); // killers > half
        assertFalse(RoleAllocator.validate(5, 2, 2, 2, 3, 30).valid()); // specials > players
        assertTrue(RoleAllocator.validate(25, 5, 2, 1, 25, 30).valid());
        assertTrue(RoleAllocator.validate(3, 1, 1, 1, 3, 30).valid());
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
    void combatRulesEvaluateCooldownAndInnocentPenalty() {
        assertEquals(CombatRules.PenaltyAction.REMIND_AND_START_KILLER_COOLDOWN,
                CombatRules.evaluateAttackerPenalty(Role.KILLER, Role.INNOCENT));
        assertEquals(CombatRules.PenaltyAction.REMIND_AND_START_KILLER_COOLDOWN,
                CombatRules.evaluateAttackerPenalty(Role.KILLER, Role.DOCTOR));
        assertEquals(CombatRules.PenaltyAction.START_KILLER_COOLDOWN,
                CombatRules.evaluateAttackerPenalty(Role.KILLER, Role.KILLER));
        assertEquals(CombatRules.PenaltyAction.START_INNOCENT_COUNTDOWN,
                CombatRules.evaluateAttackerPenalty(Role.INNOCENT, Role.DETECTIVE));
        assertEquals(CombatRules.PenaltyAction.NONE,
                CombatRules.evaluateAttackerPenalty(Role.INNOCENT, Role.KILLER));

        PlayerRecord killer = new PlayerRecord(UUID.randomUUID(), "K", Role.KILLER, 0);
        killer.startKillerCooldown(1000L, 5000L);
        assertTrue(CombatRules.isFinishingBlowBlocked(killer, 3000L));
        assertFalse(CombatRules.isFinishingBlowBlocked(killer, 6000L));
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
}
