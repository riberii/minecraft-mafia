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
    void all25AutoRowsExistAndPassRoleValidation() {
        assertEquals(25, AutoConfigTable.DEFAULT_TABLE.size());
        for (int count = 6; count <= 30; count++) {
            AutoConfigTable.Row row = AutoConfigTable.select(count, AutoConfigTable.DEFAULT_TABLE).orElseThrow();
            assertEquals(count, row.players());
            assertEquals(1, row.boss());
            assertEquals(row.impostors(), row.normalKillers() + row.boss() + row.sneaky());

            RoleAllocator.ValidationResult res = RoleAllocator.validate(
                    count,
                    row.impostors(),
                    row.boss(),
                    row.sneaky(),
                    row.detectives(),
                    row.doctors(),
                    row.scientists(),
                    AutoConfigTable.SHARED_VIGILANTE,
                    AutoConfigTable.MIN_AUTO_PLAYERS,
                    AutoConfigTable.MAX_AUTO_PLAYERS
            );
            assertTrue(res.valid(), "Auto row " + count + " failed validation: " + res.errorMessage());
        }
        assertTrue(AutoConfigTable.select(5, AutoConfigTable.DEFAULT_TABLE).isEmpty());
        assertTrue(AutoConfigTable.select(31, AutoConfigTable.DEFAULT_TABLE).isEmpty());
    }

    @Test
    void impostorSubtypeAllocationIncludesSingleBossAndRejectsInvalidCounts() {
        // Invalid: boss + sneaky exceeds total
        assertFalse(RoleAllocator.validate(10, 2, 1, 2, 1, 1, 0, 0, 1, 30).valid());
        // Invalid: boss > 1
        assertFalse(RoleAllocator.validate(10, 3, 2, 0, 1, 1, 0, 0, 1, 30).valid());

        // 1 impostor -> must be Mafia Boss
        List<UUID> small = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        Map<UUID, Role> smallAssigned = RoleAllocator.assign(small, 1, 1, 0, 1, 0, 0, 0, new Random(7));
        assertEquals(1, smallAssigned.values().stream().filter(r -> r == Role.MAFIA_BOSS).count());
        assertEquals(0, smallAssigned.values().stream().filter(r -> r == Role.KILLER).count());
        assertEquals(0, smallAssigned.values().stream().filter(r -> r == Role.SNEAKY_MURDERER).count());

        // 4 impostors (1 boss, 1 sneaky, 2 normal killers)
        List<UUID> big = List.of(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        Map<UUID, Role> assigned = RoleAllocator.assign(big, 4, 1, 1, 2, 1, 1, 0, new Random(42));
        assertEquals(1, assigned.values().stream().filter(r -> r == Role.MAFIA_BOSS).count());
        assertEquals(1, assigned.values().stream().filter(r -> r == Role.SNEAKY_MURDERER).count());
        assertEquals(2, assigned.values().stream().filter(r -> r == Role.KILLER).count());
        assertEquals(4, assigned.values().stream().filter(Role::isKiller).count());
        assertEquals(2, assigned.values().stream().filter(r -> r == Role.DETECTIVE).count());
        assertEquals(1, assigned.values().stream().filter(r -> r == Role.DOCTOR).count());
        assertEquals(1, assigned.values().stream().filter(r -> r == Role.SCIENTIST).count());
    }

    @Test
    void allThreeImpostorTypesCountAsKillersEverywhere() {
        for (Role impostor : List.of(Role.KILLER, Role.MAFIA_BOSS, Role.SNEAKY_MURDERER)) {
            assertTrue(impostor.isKiller());
            assertFalse(impostor.isInnocentTeam());
            assertEquals("killer", impostor.getTeamLabel());

            // Win check treats each subtype as a killer
            PlayerRecord k = new PlayerRecord(UUID.randomUUID(), "K", impostor, 0);
            PlayerRecord inn = new PlayerRecord(UUID.randomUUID(), "I", Role.INNOCENT, 0);
            assertEquals(Optional.of(WinResult.KILLERS_WIN), WinChecker.check(List.of(k, inn)));

            // Cooldown applies to all subtypes
            k.startKillerCooldown(1000L, 5000L);
            assertTrue(k.isOnKillerCooldown(2000L));
            assertTrue(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, k, 2000L));

            // Attacker penalty: killing an impostor triggers cooldown for impostors, NONE for innocents
            assertEquals(CombatRules.PenaltyAction.START_KILLER_COOLDOWN, CombatRules.evaluateAttackerPenalty(impostor, Role.INNOCENT));
            assertEquals(CombatRules.PenaltyAction.START_KILLER_COOLDOWN, CombatRules.evaluateAttackerPenalty(impostor, Role.MAFIA_BOSS));
            assertEquals(CombatRules.PenaltyAction.NONE, CombatRules.evaluateAttackerPenalty(Role.INNOCENT, impostor));

            // Vigilante never consumes a free kill charge when hitting any impostor subtype
            PlayerRecord vig = new PlayerRecord(UUID.randomUUID(), "V", Role.VIGILANTE, 0, 1);
            assertEquals(CombatRules.PenaltyAction.NONE, CombatRules.evaluateAttackerPenalty(vig, impostor));
            assertEquals(1, vig.getVigilanteFreeKillsLeft());
        }
    }

    @Test
    void zeroCooldownNeverBlocksAttacksOrTriggersCooldown() {
        PlayerRecord boss = new PlayerRecord(UUID.randomUUID(), "B", Role.MAFIA_BOSS, 0);
        boss.startKillerCooldown(10_000L, 0L);
        assertFalse(boss.isOnKillerCooldown(10_000L));
        assertFalse(CombatRules.isPlayerAttackBlocked(GamePhase.SURVIVAL, boss, 10_000L));
    }

    @Test
    void bossCompassSelectsNearestOtherLivingOnlineImpostorInSameWorldAndHandlesBrokenCase() {
        UUID boss = UUID.randomUUID();
        UUID far = UUID.randomUUID();
        UUID near = UUID.randomUUID();
        UUID dead = UUID.randomUUID();
        UUID offline = UUID.randomUUID();
        UUID otherWorld = UUID.randomUUID();
        UUID innocent = UUID.randomUUID();

        List<ImpostorRules.TargetCandidate> candidates = List.of(
                new ImpostorRules.TargetCandidate(boss, "game", 0, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(far, "game", 50, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(near, "game", 10, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(dead, "game", 1, 64, 0, false, true, true),
                new ImpostorRules.TargetCandidate(offline, "game", 2, 64, 0, true, false, true),
                new ImpostorRules.TargetCandidate(otherWorld, "game_nether", 1, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(innocent, "game", 1, 64, 0, true, true, false)
        );

        Optional<ImpostorRules.TargetCandidate> pick = ImpostorRules.selectNearestImpostor(boss, "game", 0, 64, 0, candidates);
        assertTrue(pick.isPresent());
        assertEquals(near, pick.get().uuid());

        // Broken compass when no other valid target exists
        List<ImpostorRules.TargetCandidate> onlyInvalid = List.of(
                new ImpostorRules.TargetCandidate(boss, "game", 0, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(dead, "game", 1, 64, 0, false, true, true),
                new ImpostorRules.TargetCandidate(offline, "game", 2, 64, 0, true, false, true),
                new ImpostorRules.TargetCandidate(otherWorld, "game_nether", 1, 64, 0, true, true, true)
        );
        assertTrue(ImpostorRules.selectNearestImpostor(boss, "game", 0, 64, 0, onlyInvalid).isEmpty());
    }

    @Test
    void lightsOutIsSingleUseAndOnlyAllowedInSurvivalWhenEnabled() {
        ImpostorRules.LightsOutState state = new ImpostorRules.LightsOutState();
        // Disabled or wrong phase or non-impostor -> does not consume
        assertFalse(state.tryConsume(GamePhase.DISCUSSION, 15, true));
        assertFalse(state.tryConsume(GamePhase.SURVIVAL, 0, true));
        assertFalse(state.tryConsume(GamePhase.SURVIVAL, 15, false));
        assertFalse(state.isUsed());

        // First valid use succeeds
        assertTrue(state.tryConsume(GamePhase.SURVIVAL, 15, true));
        assertTrue(state.isUsed());

        // Second use by another impostor is rejected
        assertFalse(state.tryConsume(GamePhase.SURVIVAL, 15, true));

        // Reset allows next game
        state.reset();
        assertFalse(state.isUsed());
    }

    @Test
    void killerDamageMultiplierAppliesOnlyToImpostorsAndClamps() {
        assertEquals(12.5, ImpostorRules.applyKillerDamageMultiplier(10.0, Role.KILLER, 1.25), 0.001);
        assertEquals(12.5, ImpostorRules.applyKillerDamageMultiplier(10.0, Role.MAFIA_BOSS, 1.25), 0.001);
        assertEquals(15.0, ImpostorRules.applyKillerDamageMultiplier(10.0, Role.SNEAKY_MURDERER, 1.5), 0.001);
        // Non-killers untouched
        assertEquals(10.0, ImpostorRules.applyKillerDamageMultiplier(10.0, Role.INNOCENT, 1.5), 0.001);
        assertEquals(10.0, ImpostorRules.applyKillerDamageMultiplier(10.0, Role.VIGILANTE, 1.5), 0.001);
        // Clamped to [1.0, 2.0]
        assertEquals(10.0, ImpostorRules.applyKillerDamageMultiplier(10.0, Role.KILLER, 0.5), 0.001);
        assertEquals(20.0, ImpostorRules.applyKillerDamageMultiplier(10.0, Role.KILLER, 5.0), 0.001);
    }

    @Test
    void autoRowCopyPreservesExactValuesForSettingsAuto() {
        AutoConfigTable.Row row12 = AutoConfigTable.select(12, AutoConfigTable.DEFAULT_TABLE).orElseThrow();
        assertEquals(12, row12.players());
        assertEquals(4, row12.impostors());
        assertEquals(1, row12.boss());
        assertEquals(1, row12.sneaky());
        assertEquals(2, row12.normalKillers());
        assertEquals(2, row12.detectives());
        assertEquals(1, row12.doctors());
        assertEquals(1, row12.scientists());
        assertEquals(2, row12.reveals());
        assertEquals(2, row12.shields());
        assertEquals(234, row12.borderStart());
        assertEquals(42, row12.borderEnd());
        assertEquals(26, row12.borderShrinkMinutes());
        assertEquals(4, row12.graceMinutes());
        assertEquals(7, row12.meetingIntervalMinutes());
        assertEquals(90, row12.discussionSeconds());
        assertEquals(30, row12.voteSeconds());

        // Simulating /mafia settings auto 12 followed by /mafia meeting 10
        int copiedMeeting = row12.meetingIntervalMinutes();
        int editedMeeting = 10;
        assertEquals(7, copiedMeeting);
        assertNotEquals(copiedMeeting, editedMeeting);
        assertEquals(0, AutoConfigTable.SHARED_KILLER_COOLDOWN_MINUTES);
        assertEquals(0, AutoConfigTable.SHARED_VIGILANTE);
        assertEquals(15, AutoConfigTable.SHARED_LIGHTS_OUT_SECONDS);
        assertEquals(20, AutoConfigTable.SHARED_SNEAKY_DURATION_SECONDS);
        assertEquals(180, AutoConfigTable.SHARED_SNEAKY_COOLDOWN_SECONDS);
        assertEquals(1.25, AutoConfigTable.SHARED_KILLER_DAMAGE_MULTIPLIER, 0.001);
    }

    @Test
    void shieldOnDeadPlayerIsSilentDecoyAndNeverProtectsOrLeaksDeath() {
        UUID doc = UUID.randomUUID();
        UUID alive = UUID.randomUUID();
        UUID dead = UUID.randomUUID();
        UUID another = UUID.randomUUID();

        ShieldRules shields = new ShieldRules();
        shields.registerDoctor(doc, 2);

        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc, dead, true, false));
        assertFalse(shields.isShielded(dead));
        assertFalse(shields.popShield(dead));
        assertTrue(shields.getActiveTargets(doc).contains(dead));

        assertEquals(ShieldRules.PlaceResult.PLACED, shields.placeShield(doc, alive, true, true));
        assertTrue(shields.isShielded(alive));
        assertEquals(ShieldRules.PlaceResult.NEED_MOVE_CHOICE, shields.placeShield(doc, another, true, true));

        shields.onProtectedPlayerDied(alive);
        assertFalse(shields.isShielded(alive));
        assertTrue(shields.getActiveTargets(doc).contains(alive));

        assertEquals(ShieldRules.PlaceResult.PLACED, shields.moveShield(doc, dead, another, true, true));
        assertTrue(shields.isShielded(another));

        Set<UUID> realLost = shields.onDoctorDied(doc);
        assertEquals(Set.of(another), realLost);
        assertEquals(0, shields.getRemainingCharges(doc));
    }

    @Test
    void voteTallyRecordsPublicVotesAndHandlesSkipAndTie() {
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        UUID v3 = UUID.randomUUID();
        List<UUID> all = List.of(v1, v2, v3);

        VoteTally tally = new VoteTally();
        tally.castVote(v1, v2);
        tally.castVote(v1, v3);
        tally.castVote(v2, v3);

        VoteTally.TallyResult result = tally.tally(all, all);
        assertEquals(Optional.of(v3), result.electedTarget());
        assertEquals(1, result.skipCount());
        assertEquals(v3, result.votesByVoter().get(v1));
        assertEquals(VoteTally.SKIP, result.votesByVoter().get(v3));

        tally.clear();
        tally.castVote(v1, v2);
        tally.castVote(v2, v3);
        assertTrue(tally.tally(all, all).tied());
    }

    @Test
    void sneakyInvisAndLightsOutTimersWorkAndClearOnDeath() {
        PlayerRecord sneaky = new PlayerRecord(UUID.randomUUID(), "S", Role.SNEAKY_MURDERER, 0);
        sneaky.startSneakyInvis(1_000L, 20_000L);
        assertTrue(sneaky.isSneakyInvisible(15_000L));
        assertEquals(6_000L, sneaky.getRemainingSneakyInvisMs(15_000L));
        sneaky.endSneakyInvis();
        assertFalse(sneaky.isSneakyInvisible(15_000L));

        PlayerRecord inn = new PlayerRecord(UUID.randomUUID(), "I", Role.INNOCENT, 0);
        inn.applyLightsOutBlindness(1_000L, 15_000L);
        assertTrue(inn.isLightsOutBlinded(10_000L));
        assertEquals(6_000L, inn.getRemainingLightsOutMs(10_000L));
        inn.clearLightsOutBlindness();
        assertFalse(inn.isLightsOutBlinded(10_000L));

        // Impostors are immune to Lights Out blindness
        sneaky.applyLightsOutBlindness(1_000L, 15_000L);
        assertFalse(sneaky.isLightsOutBlinded(5_000L));
    }
}
