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
        assertFalse(RoleAllocator.validate(0, 0, 0, 0, 1, Integer.MAX_VALUE).valid());
        assertTrue(RoleAllocator.validate(1, 0, 0, 0, 1, Integer.MAX_VALUE).valid());
        assertTrue(RoleAllocator.validate(3, 1, 1, 1, 1, Integer.MAX_VALUE).valid());
        assertTrue(RoleAllocator.validate(50, 5, 2, 1, 1, 0, 1, Integer.MAX_VALUE).valid());
        assertFalse(RoleAllocator.validate(6, 3, 0, 0, 1, Integer.MAX_VALUE).valid());
        assertFalse(RoleAllocator.validate(6, 4, 0, 0, 1, Integer.MAX_VALUE).valid());
        assertFalse(RoleAllocator.validate(5, 2, 2, 2, 1, Integer.MAX_VALUE).valid());
        assertTrue(RoleAllocator.validate(25, 5, 2, 1, 1, 0, 1, Integer.MAX_VALUE).valid());
    }

    @Test
    void roleAssignmentProducesExactCountsIncludingScientistAndVigilante() {
        List<UUID> ids = List.of(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        Map<UUID, Role> roles = RoleAllocator.assign(ids, 2, 1, 1, 1, 1, new Random(42));
        assertEquals(8, roles.size());
        assertEquals(2, roles.values().stream().filter(r -> r == Role.KILLER).count());
        assertEquals(1, roles.values().stream().filter(r -> r == Role.DETECTIVE).count());
        assertEquals(1, roles.values().stream().filter(r -> r == Role.DOCTOR).count());
        assertEquals(1, roles.values().stream().filter(r -> r == Role.SCIENTIST).count());
        assertEquals(1, roles.values().stream().filter(r -> r == Role.VIGILANTE).count());
        assertEquals(2, roles.values().stream().filter(r -> r == Role.INNOCENT).count());
    }

    @Test
    void autoConfigTableSelectsExactTiersAndRejectsOutOfRange() {
        assertTrue(AutoConfigTable.select(5, AutoConfigTable.DEFAULT_TIERS).isEmpty());
        assertTrue(AutoConfigTable.select(31, AutoConfigTable.DEFAULT_TIERS).isEmpty());

        AutoConfigTable.Tier t1 = AutoConfigTable.select(6, AutoConfigTable.DEFAULT_TIERS).orElseThrow();
        assertEquals(1, t1.killers());
        assertEquals(1, t1.detectives());
        assertEquals(1, t1.doctors());
        assertEquals(1, t1.scientists());
        assertEquals(1, t1.detectiveReveals());
        assertEquals(2, t1.doctorShields());
        assertEquals(350, t1.borderStart());
        assertEquals(80, t1.borderEnd());
        assertEquals(80, t1.borderShrinkMinutes());
        assertEquals(10, t1.graceMinutes());
        assertEquals(7, t1.killerCooldownMinutes());
        assertEquals(5, t1.innocentCountdownMinutes());
        assertEquals(18, t1.meetingIntervalMinutes());
        assertEquals(150, t1.discussionSeconds());
        assertEquals(45, t1.voteSeconds());

        AutoConfigTable.Tier t2 = AutoConfigTable.select(12, AutoConfigTable.DEFAULT_TIERS).orElseThrow();
        assertEquals(2, t2.killers());
        assertEquals(1, t2.scientists());
        assertEquals(2, t2.detectiveReveals());
        assertEquals(450, t2.borderStart());
        assertEquals(90, t2.borderEnd());
        assertEquals(90, t2.borderShrinkMinutes());
        assertEquals(9, t2.killerCooldownMinutes());
        assertEquals(18, t2.meetingIntervalMinutes());
        assertEquals(180, t2.discussionSeconds());
        assertEquals(45, t2.voteSeconds());

        AutoConfigTable.Tier t3 = AutoConfigTable.select(15, AutoConfigTable.DEFAULT_TIERS).orElseThrow();
        assertEquals(3, t3.killers());
        assertEquals(550, t3.borderStart());
        assertEquals(100, t3.borderEnd());
        assertEquals(100, t3.borderShrinkMinutes());
        assertEquals(10, t3.killerCooldownMinutes());
        assertEquals(17, t3.meetingIntervalMinutes());
        assertEquals(210, t3.discussionSeconds());
        assertEquals(60, t3.voteSeconds());

        AutoConfigTable.Tier t4 = AutoConfigTable.select(20, AutoConfigTable.DEFAULT_TIERS).orElseThrow();
        assertEquals(4, t4.killers());
        assertEquals(2, t4.detectives());
        assertEquals(1, t4.doctors());
        assertEquals(700, t4.borderStart());
        assertEquals(110, t4.borderEnd());
        assertEquals(100, t4.borderShrinkMinutes());
        assertEquals(11, t4.killerCooldownMinutes());
        assertEquals(15, t4.meetingIntervalMinutes());
        assertEquals(210, t4.discussionSeconds());
        assertEquals(60, t4.voteSeconds());

        AutoConfigTable.Tier t5 = AutoConfigTable.select(30, AutoConfigTable.DEFAULT_TIERS).orElseThrow();
        assertEquals(5, t5.killers());
        assertEquals(2, t5.detectives());
        assertEquals(2, t5.doctors());
        assertEquals(1, t5.scientists());
        assertEquals(800, t5.borderStart());
        assertEquals(130, t5.borderEnd());
        assertEquals(110, t5.borderShrinkMinutes());
        assertEquals(11, t5.killerCooldownMinutes());
        assertEquals(14, t5.meetingIntervalMinutes());
        assertEquals(240, t5.discussionSeconds());
        assertEquals(60, t5.voteSeconds());
    }

    @Test
    void winCheckerCountsScientistAndVigilanteAsInnocents() {
        PlayerRecord k = new PlayerRecord(UUID.randomUUID(), "K", Role.KILLER, 0);
        PlayerRecord sci = new PlayerRecord(UUID.randomUUID(), "Sci", Role.SCIENTIST, 0);
        PlayerRecord vig = new PlayerRecord(UUID.randomUUID(), "Vig", Role.VIGILANTE, 0, 1);

        // 1 killer vs 2 innocent-team (scientist + vigilante) -> game continues
        assertTrue(WinChecker.check(List.of(k, sci, vig)).isEmpty());

        sci.markDead(true);
        // 1 killer vs 1 vigilante -> killers win (parity)
        assertEquals(Optional.of(WinResult.KILLERS_WIN), WinChecker.check(List.of(k, sci, vig)));

        k.markDead(true);
        assertEquals(Optional.of(WinResult.TOWN_WIN), WinChecker.check(List.of(k, sci, vig)));

        vig.markDead(true);
        assertEquals(Optional.of(WinResult.DRAW), WinChecker.check(List.of(k, sci, vig)));
    }

    @Test
    void vigilanteGetsConfigurableFreeInnocentKillsThenTriggersCountdown() {
        PlayerRecord vig = new PlayerRecord(UUID.randomUUID(), "V", Role.VIGILANTE, 0, 1);

        // Killing a killer never consumes free kill charge
        assertEquals(CombatRules.PenaltyAction.NONE, CombatRules.evaluateAttackerPenalty(vig, Role.KILLER));
        assertEquals(1, vig.getVigilanteFreeKillsLeft());

        // First innocent kill (or shield pop) consumes free charge -> no countdown
        assertEquals(CombatRules.PenaltyAction.NONE, CombatRules.evaluateAttackerPenalty(vig, Role.INNOCENT));
        assertEquals(0, vig.getVigilanteFreeKillsLeft());

        // Second innocent kill triggers normal countdown
        assertEquals(CombatRules.PenaltyAction.START_INNOCENT_COUNTDOWN, CombatRules.evaluateAttackerPenalty(vig, Role.SCIENTIST));
    }

    @Test
    void combatRulesBlockAllAttacksDuringGraceOrCooldownAndHaveNoKillerReminder() {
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

        assertTrue(CombatRules.isPlayerAttackBlocked(GamePhase.GRACE, killer, 1000L));
        assertTrue(CombatRules.isPlayerAttackBlocked(GamePhase.GRACE, innocent, 1000L));
        assertFalse(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, killer, 1000L));
        killer.startKillerCooldown(1000L, 5000L);
        assertTrue(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, killer, 3000L));
        assertFalse(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, killer, 6000L));
    }

    @Test
    void shieldOnDeadPlayerIsSilentDecoyAndNeverProtectsOrLeaksDeath() {
        UUID doc = UUID.randomUUID();
        UUID alive = UUID.randomUUID();
        UUID dead = UUID.randomUUID();
        UUID another = UUID.randomUUID();

        ShieldRules shields = new ShieldRules();
        shields.registerDoctor(doc, 2);

        // Placing on a dead player returns PLACED identically, occupies a decoy slot, does NOT protect
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc, dead, true, false));
        assertFalse(shields.isShielded(dead));
        assertFalse(shields.popShield(dead));
        assertTrue(shields.getActiveTargets(doc).contains(dead));
        assertEquals(2, shields.getRemainingCharges(doc));

        // Placing on an alive player works and uses slot 2
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc, alive, true, true));
        assertTrue(shields.isShielded(alive));
        assertEquals(ShieldRules.PlaceResult.NEED_MOVE_CHOICE, shields.placeShield(doc, another, true, true));

        // When alive protected player dies, shield becomes silent decoy so doctor cannot tell
        shields.onProtectedPlayerDied(alive);
        assertFalse(shields.isShielded(alive));
        assertTrue(shields.getActiveTargets(doc).contains(alive));
        assertEquals(2, shields.getRemainingCharges(doc));

        // Doctor can move decoy onto a living player, activating real protection again
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.moveShield(doc, dead, another, true, true));
        assertTrue(shields.isShielded(another));
        assertFalse(shields.getActiveTargets(doc).contains(dead));

        // Doctor dying clears both real and decoy shields
        Set<UUID> realLost = shields.onDoctorDied(doc);
        assertEquals(Set.of(another), realLost);
        assertFalse(shields.isShielded(another));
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

        ShieldRules shields = new ShieldRules();
        shields.registerDoctor(doc1, 2);
        shields.registerDoctor(doc2, 2);

        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc1, p1, true, true));
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc1, p2, true, true));
        assertEquals(ShieldRules.PlaceResult.ALREADY_SHIELDED, shields.placeShield(doc2, p1, true, true));
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc2, p3, true, true));
        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc2, p4, true, true));

        assertTrue(shields.popShield(p3));
        assertEquals(2, shields.getRemainingCharges(doc1));
        assertEquals(1, shields.getRemainingCharges(doc2));

        Set<UUID> cleared = shields.onDoctorDied(doc1);
        assertEquals(Set.of(p1, p2), cleared);
        assertTrue(shields.isShielded(p4));
    }

    @Test
    void disconnectPausesCountdownAndTracksCombatTag() {
        PlayerRecord p = new PlayerRecord(UUID.randomUUID(), "P", Role.INNOCENT, 0);
        p.startInnocentCountdown(1_000L, 300_000L);
        assertEquals(240_000L, p.getRemainingCountdownMs(61_000L));

        p.setDisconnected(true);
        p.pauseInnocentCountdown(61_000L);
        assertTrue(p.isCountdownPaused());
        assertEquals(240_000L, p.getRemainingCountdownMs(999_999L));

        p.setDisconnected(false);
        p.resumeInnocentCountdown(661_000L);
        assertFalse(p.isCountdownPaused());
        assertEquals(240_000L, p.getRemainingCountdownMs(661_000L));

        // Combat tag check
        p.tagInCombat(1_000L, 15_000L);
        assertTrue(p.isInCombat(15_999L));
        assertFalse(p.isInCombat(16_000L));
        p.markDead(false);
        assertFalse(p.isInCombat(10_000L));
        assertFalse(p.hasActiveCountdown());
    }

    @Test
    void voteTallyRecordsPublicVotesAndHandlesSkipAndTie() {
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        UUID v3 = UUID.randomUUID();
        List<UUID> all = List.of(v1, v2, v3);

        VoteTally tally = new VoteTally();
        tally.castVote(v1, v2);
        tally.castVote(v1, v3); // changed vote
        tally.castVote(v2, v3);

        VoteTally.TallyResult result = tally.tally(all, all);
        assertEquals(Optional.of(v3), result.electedTarget());
        assertEquals(1, result.skipCount());
        assertEquals(v3, result.votesByVoter().get(v1));
        assertEquals(v3, result.votesByVoter().get(v2));
        assertEquals(VoteTally.SKIP, result.votesByVoter().get(v3));

        tally.clear();
        tally.castVote(v1, v2);
        tally.castVote(v2, v3);
        VoteTally.TallyResult tieResult = tally.tally(all, all);
        assertTrue(tieResult.electedTarget().isEmpty());
        assertTrue(tieResult.tied());
    }
}
