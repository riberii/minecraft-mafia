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
            assertEquals(1, row.saboteur());
            assertEquals(row.impostors(), row.normalKillers() + row.boss() + row.saboteur() + row.sneaky());

            // Verify border formula: start = 300 + 25*(n-6), end = 60 + 3*(n-6), shrink = 15 + floor((n-6)/2)
            assertEquals(300 + 25 * (count - 6), row.borderStart(), 0.001);
            assertEquals(60 + 3 * (count - 6), row.borderEnd(), 0.001);
            assertEquals(15 + Math.floorDiv(count - 6, 2), row.borderShrinkMinutes());

            RoleAllocator.ValidationResult res = RoleAllocator.validate(
                    count,
                    row.impostors(),
                    row.boss(),
                    row.saboteur(),
                    row.sneaky(),
                    row.detectives(),
                    row.doctors(),
                    row.scientists(),
                    row.trackers(),
                    row.vigilantes(),
                    AutoConfigTable.MIN_AUTO_PLAYERS,
                    AutoConfigTable.MAX_AUTO_PLAYERS
            );
            assertTrue(res.valid(), "Auto row " + count + " failed validation: " + res.errorMessage());

            // Verify exact default tracker distribution: 0 (6-7), 1 (8-17), 2 (18-30)
            int expectedTrackers = count <= 7 ? 0 : (count <= 17 ? 1 : 2);
            assertEquals(expectedTrackers, row.trackers(), "Unexpected tracker count for " + count);

            // Verify exact default vigilante distribution: 0 (6-8), 1 (9-19), 2 (20-30)
            int expectedVigilantes = count <= 8 ? 0 : (count <= 19 ? 1 : 2);
            assertEquals(expectedVigilantes, row.vigilantes(), "Unexpected vigilante count for " + count);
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
        assertEquals(1, row12.saboteur());
        assertEquals(1, row12.sneaky());
        assertEquals(1, row12.normalKillers());
        assertEquals(2, row12.detectives());
        assertEquals(1, row12.doctors());
        assertEquals(1, row12.scientists());
        assertEquals(2, row12.reveals());
        assertEquals(2, row12.shields());
        assertEquals(450, row12.borderStart());
        assertEquals(78, row12.borderEnd());
        assertEquals(18, row12.borderShrinkMinutes());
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
        assertEquals(1, row12.trackers());
        assertEquals(1, row12.vigilantes());
        assertEquals(10, AutoConfigTable.SHARED_TRACKER_DURATION_SECONDS);
        assertEquals(90, AutoConfigTable.SHARED_TRACKER_COOLDOWN_SECONDS);
        assertEquals(3, AutoConfigTable.SHARED_FINAL_HUNT_MINUTES);
        assertEquals(60, AutoConfigTable.SHARED_SHOWDOWN_SECONDS);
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

    @Test
    void trackerRulesHandlePhaseBlockingCooldownInvisibleTargetAndExpiration() {
        TrackerRules rules = new TrackerRules();
        UUID target = UUID.randomUUID();
        long durMs = 10_000L;
        long cdMs = 90_000L;

        // Blocked during grace and meetings
        assertEquals(TrackerRules.StartResult.BLOCKED_PHASE,
                rules.tryStart(GamePhase.GRACE, target, true, true, false, 1_000L, durMs, cdMs));
        assertEquals(TrackerRules.StartResult.BLOCKED_PHASE,
                rules.tryStart(GamePhase.DISCUSSION, target, true, true, false, 1_000L, durMs, cdMs));
        assertEquals(TrackerRules.StartResult.BLOCKED_PHASE,
                rules.tryStart(GamePhase.VOTE, target, true, true, false, 1_000L, durMs, cdMs));
        assertFalse(rules.isOnCooldown(1_000L));

        // Invisible target at click -> SIGNAL_LOST and NO cooldown started
        assertEquals(TrackerRules.StartResult.SIGNAL_LOST,
                rules.tryStart(GamePhase.SURVIVAL, target, true, true, true, 1_000L, durMs, cdMs));
        assertFalse(rules.isOnCooldown(1_000L));
        assertFalse(rules.isTrackingActive());

        // Allowed during SURVIVAL, starts cooldown immediately
        assertEquals(TrackerRules.StartResult.STARTED,
                rules.tryStart(GamePhase.SURVIVAL, target, true, true, false, 1_000L, durMs, cdMs));
        assertTrue(rules.isTrackingActive());
        assertTrue(rules.isOnCooldown(2_000L));
        assertEquals(89_000L, rules.getRemainingCooldownMs(2_000L));

        // Cannot start again while on cooldown
        assertEquals(TrackerRules.StartResult.ON_COOLDOWN,
                rules.tryStart(GamePhase.SURVIVAL, target, true, true, false, 5_000L, durMs, cdMs));

        // Active tick + snapshot
        assertEquals(TrackerRules.TickResult.ACTIVE, rules.evaluateTick(true, true, false, 5_000L));
        rules.updateLastPosition(new TrackerRules.PositionSnapshot("Overworld", 10, 64, -20, 5_000L));
        assertTrue(rules.getLastPosition().isPresent());

        // Expire naturally -> EXPIRED_WITH_LAST_POS, caller reads snapshot then stops
        assertEquals(TrackerRules.TickResult.EXPIRED_WITH_LAST_POS, rules.evaluateTick(true, true, false, 11_000L));
        assertEquals(10, rules.getLastPosition().orElseThrow().x());
        rules.stop();
        assertFalse(rules.isTrackingActive());

        // Allowed during FINAL_HUNT and FINAL_SHOWDOWN after cooldown
        assertEquals(TrackerRules.StartResult.STARTED,
                rules.tryStart(GamePhase.FINAL_HUNT, target, true, true, false, 100_000L, durMs, cdMs));
        // Vanish mid-track -> TARGET_VANISHED, clears lastPosition so nothing from after vanishing is sent
        rules.updateLastPosition(new TrackerRules.PositionSnapshot("Overworld", 50, 70, 50, 101_000L));
        assertEquals(TrackerRules.TickResult.TARGET_VANISHED, rules.evaluateTick(true, true, true, 102_000L));
        assertFalse(rules.isTrackingActive());
        assertTrue(rules.getLastPosition().isEmpty());

        // Target dies mid-track -> TARGET_LOST
        assertEquals(TrackerRules.StartResult.STARTED,
                rules.tryStart(GamePhase.FINAL_SHOWDOWN, target, true, true, false, 200_000L, durMs, cdMs));
        assertEquals(TrackerRules.TickResult.TARGET_LOST, rules.evaluateTick(false, true, false, 201_000L));
        assertFalse(rules.isTrackingActive());
    }

    @Test
    void bossCompassCyclesTargetsAndFallsBackToNearestWhenTargetLost() {
        UUID boss = UUID.randomUUID();
        UUID t1 = UUID.randomUUID();
        UUID t2 = UUID.randomUUID();
        UUID t3 = UUID.randomUUID();
        ImpostorRules.BossCompassState state = new ImpostorRules.BossCompassState();

        // 0 targets
        assertEquals(ImpostorRules.CycleStatus.NO_TARGETS,
                state.cycleNext(boss, "world", 0, 64, 0, List.of()).status());

        // 1 target
        List<ImpostorRules.TargetCandidate> one = List.of(
                new ImpostorRules.TargetCandidate(t1, "world", 10, 64, 0, true, true, true)
        );
        ImpostorRules.CycleResult single = state.cycleNext(boss, "world", 0, 64, 0, one);
        assertEquals(ImpostorRules.CycleStatus.SINGLE_TARGET, single.status());
        assertEquals(t1, single.target().uuid());

        // 3 targets: t1 (10m), t2 (25m), t3 (40m)
        List<ImpostorRules.TargetCandidate> three = List.of(
                new ImpostorRules.TargetCandidate(t3, "world", 40, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(t1, "world", 10, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(t2, "world", 25, 64, 0, true, true, true)
        );

        // Default resolves to nearest (t1)
        assertEquals(t1, state.resolveCurrent(boss, "world", 0, 64, 0, three).orElseThrow().candidate().uuid());

        // Click 1 -> 2nd nearest (t2)
        ImpostorRules.CycleResult c1 = state.cycleNext(boss, "world", 0, 64, 0, three);
        assertEquals(ImpostorRules.CycleStatus.LOCKED_TARGET, c1.status());
        assertEquals(t2, c1.target().uuid());
        assertEquals(2, c1.indexOneBased());
        assertEquals(3, c1.totalTargets());

        // Locked target stays locked even if distances shift
        List<ImpostorRules.TargetCandidate> moved = List.of(
                new ImpostorRules.TargetCandidate(t3, "world", 5, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(t1, "world", 10, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(t2, "world", 60, 64, 0, true, true, true)
        );
        assertEquals(t2, state.resolveCurrent(boss, "world", 0, 64, 0, moved).orElseThrow().candidate().uuid());

        // Click 2 -> 3rd in original cycle order (t3)
        ImpostorRules.CycleResult c2 = state.cycleNext(boss, "world", 0, 64, 0, three);
        assertEquals(ImpostorRules.CycleStatus.LOCKED_TARGET, c2.status());
        assertEquals(t3, c2.target().uuid());
        assertEquals(3, c2.indexOneBased());

        // If locked target dies -> falls back to nearest (t1)
        List<ImpostorRules.TargetCandidate> withoutT3 = List.of(
                new ImpostorRules.TargetCandidate(t1, "world", 10, 64, 0, true, true, true),
                new ImpostorRules.TargetCandidate(t2, "world", 25, 64, 0, true, true, true)
        );
        assertEquals(t1, state.resolveCurrent(boss, "world", 0, 64, 0, withoutT3).orElseThrow().candidate().uuid());
        assertFalse(state.isLocked());

        // Full cycle wrap-around back to nearest
        assertEquals(t2, state.cycleNext(boss, "world", 0, 64, 0, three).target().uuid());
        assertEquals(t3, state.cycleNext(boss, "world", 0, 64, 0, three).target().uuid());
        ImpostorRules.CycleResult wrap = state.cycleNext(boss, "world", 0, 64, 0, three);
        assertEquals(ImpostorRules.CycleStatus.NEAREST_MODE, wrap.status());
        assertEquals(t1, wrap.target().uuid());
    }

    @Test
    void endgameTransitionsAndMeetingBlockingWorkProperly() {
        // Role items always blocked during meetings, allowed outside
        assertTrue(EndgameRules.isRoleItemBlocked(GamePhase.DISCUSSION));
        assertTrue(EndgameRules.isRoleItemBlocked(GamePhase.VOTE));
        assertTrue(EndgameRules.isRoleItemBlocked(GamePhase.TALLY));
        assertFalse(EndgameRules.isRoleItemBlocked(GamePhase.SURVIVAL));
        assertFalse(EndgameRules.isRoleItemBlocked(GamePhase.FINAL_HUNT));
        assertFalse(EndgameRules.isRoleItemBlocked(GamePhase.FINAL_SHOWDOWN));

        // Border finishes during survival -> START_FINAL_HUNT -> START_FINAL_SHOWDOWN -> 3s grace -> TOWN_WIN
        EndgameRules rules = new EndgameRules();
        assertEquals(EndgameRules.EndgameAction.START_FINAL_HUNT, rules.onBorderFinished(GamePhase.SURVIVAL));
        assertTrue(rules.areMeetingsDisabled());
        assertEquals(EndgameRules.EndgameAction.NONE, rules.onBorderFinished(GamePhase.FINAL_HUNT));

        assertEquals(EndgameRules.EndgameAction.NONE, rules.evaluateTick(GamePhase.FINAL_HUNT, 10_000L, 9_999L));
        assertEquals(EndgameRules.EndgameAction.START_FINAL_SHOWDOWN, rules.evaluateTick(GamePhase.FINAL_HUNT, 10_000L, 10_000L));

        rules.beginShowdownGrace(10_000L);
        assertTrue(rules.isShowdownGraceActive(12_999L));
        assertEquals(EndgameRules.EndgameAction.NONE, rules.evaluateTick(GamePhase.FINAL_SHOWDOWN, 73_000L, 12_999L));
        assertEquals(EndgameRules.EndgameAction.SHOWDOWN_GRACE_ENDED, rules.evaluateTick(GamePhase.FINAL_SHOWDOWN, 73_000L, 13_000L));
        assertFalse(rules.isShowdownGraceActive(13_000L));
        assertEquals(EndgameRules.EndgameAction.NONE, rules.evaluateTick(GamePhase.FINAL_SHOWDOWN, 73_000L, 72_999L));
        assertEquals(EndgameRules.EndgameAction.INNOCENTS_WIN_TIMEOUT, rules.evaluateTick(GamePhase.FINAL_SHOWDOWN, 73_000L, 73_000L));
        assertEquals(Optional.of(WinResult.TOWN_WIN), EndgameRules.timeoutResult());

        // Border finishes during meeting -> deferred until meeting ends
        EndgameRules deferred = new EndgameRules();
        assertEquals(EndgameRules.EndgameAction.NONE, deferred.onBorderFinished(GamePhase.DISCUSSION));
        assertTrue(deferred.isPendingFinalHuntAfterMeeting());
        assertEquals(EndgameRules.EndgameAction.START_FINAL_HUNT, deferred.onMeetingEnded());
        assertFalse(deferred.isPendingFinalHuntAfterMeeting());
    }

    @Test
    void saboteurAllocationValidationAndRoleProperties() {
        // Invalid: saboteur > 1
        assertFalse(RoleAllocator.validate(10, 3, 1, 2, 0, 1, 1, 0, 0, 0, 1, 30).valid());
        // Invalid: boss + saboteur + sneaky > total impostors
        assertFalse(RoleAllocator.validate(10, 2, 1, 1, 1, 1, 1, 0, 0, 0, 1, 30).valid());

        // Valid 6-player auto layout: 2 impostors -> 1 Boss + 1 Saboteur + 0 Sneaky + 0 Normal
        List<UUID> six = List.of(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()
        );
        Map<UUID, Role> assigned = RoleAllocator.assign(six, 2, 1, 1, 0, 1, 1, 0, 0, 0, new Random(1));
        assertEquals(1, assigned.values().stream().filter(r -> r == Role.MAFIA_BOSS).count());
        assertEquals(1, assigned.values().stream().filter(r -> r == Role.SABOTEUR).count());
        assertEquals(2, assigned.values().stream().filter(Role::isKiller).count());
        assertEquals("Saboteur", Role.SABOTEUR.getDisplayName());
        assertTrue(Role.SABOTEUR.isSaboteur());
        assertTrue(Role.SABOTEUR.isKiller());
        assertEquals("killer", Role.SABOTEUR.getTeamLabel());
    }

    @Test
    void supplyDropScatterChargeInvestigationAndHungerRulesWork() {
        // Supply Drops
        assertEquals(2, SupplyDropRules.computeDropCount(4));
        assertEquals(2, SupplyDropRules.computeDropCount(12));
        assertEquals(3, SupplyDropRules.computeDropCount(18));
        assertEquals(5, SupplyDropRules.computeDropCount(30));
        assertEquals(SupplyDropRules.ClaimState.TOO_CROWDED, SupplyDropRules.evaluateClaim(true, true, 2, 6_000L));
        assertEquals(SupplyDropRules.ClaimState.PROGRESSING, SupplyDropRules.evaluateClaim(true, true, 1, 3_000L));
        assertEquals(SupplyDropRules.ClaimState.CLAIMED, SupplyDropRules.evaluateClaim(true, true, 1, 5_000L));
        assertEquals(SupplyDropRules.ClaimState.NOT_CLAIMING, SupplyDropRules.evaluateClaim(false, true, 0, 5_000L));

        // Scatter Charge cooldowns, phase blocking, and target filtering
        ScatterChargeRules scatter = new ScatterChargeRules();
        UUID imp1 = UUID.randomUUID();
        UUID imp2 = UUID.randomUUID();
        assertEquals(ScatterChargeRules.UseResult.BLOCKED_GRACE, scatter.tryConsume(true, GamePhase.GRACE, imp1, 1_000L, 300));
        assertEquals(ScatterChargeRules.UseResult.BLOCKED_MEETING, scatter.tryConsume(true, GamePhase.VOTE, imp1, 1_000L, 300));
        assertEquals(ScatterChargeRules.UseResult.FEATURE_DISABLED, scatter.tryConsume(false, GamePhase.SURVIVAL, imp1, 1_000L, 300));
        assertEquals(ScatterChargeRules.UseResult.ALLOWED, scatter.tryConsume(true, GamePhase.SURVIVAL, imp1, 1_000L, 300));
        assertEquals(ScatterChargeRules.UseResult.PERSONAL_COOLDOWN, scatter.tryConsume(true, GamePhase.SURVIVAL, imp1, 60_000L, 300));
        // Team cooldown blocks imp2 within 30s
        assertEquals(ScatterChargeRules.UseResult.TEAM_COOLDOWN, scatter.tryConsume(true, GamePhase.SURVIVAL, imp2, 20_000L, 300));
        // After 30s, imp2 is allowed (including in FINAL_SHOWDOWN)
        assertEquals(ScatterChargeRules.UseResult.ALLOWED, scatter.tryConsume(true, GamePhase.FINAL_SHOWDOWN, imp2, 31_000L, 300));
        // Affects living non-impostors within 8 blocks only
        assertTrue(ScatterChargeRules.shouldAffectTarget(Role.INNOCENT, true, 7.9));
        assertFalse(ScatterChargeRules.shouldAffectTarget(Role.INNOCENT, true, 8.1));
        assertFalse(ScatterChargeRules.shouldAffectTarget(Role.SABOTEUR, true, 2.0));
        assertFalse(ScatterChargeRules.shouldAffectTarget(Role.DETECTIVE, false, 2.0));

        // Investigation rules
        assertEquals(1, InvestigationRules.initialReveals(true, 3));
        assertEquals(3, InvestigationRules.initialReveals(false, 3));
        InvestigationRules inv = new InvestigationRules();
        UUID target = UUID.randomUUID();
        inv.start(target, 1_000L);
        assertEquals(InvestigationRules.TickStatus.IN_PROGRESS, inv.evaluate(GamePhase.SURVIVAL, true, 8.0, true, 5_000L));
        assertEquals(InvestigationRules.TickStatus.COMPLETE, inv.evaluate(GamePhase.SURVIVAL, true, 9.5, true, 11_000L));
        inv.start(target, 20_000L);
        assertEquals(InvestigationRules.TickStatus.CANCELLED_RANGE, inv.evaluate(GamePhase.SURVIVAL, true, 10.5, true, 22_000L));
        inv.start(target, 30_000L);
        assertEquals(InvestigationRules.TickStatus.CANCELLED_LOS, inv.evaluate(GamePhase.SURVIVAL, true, 5.0, false, 32_000L));
        inv.start(target, 40_000L);
        assertEquals(InvestigationRules.TickStatus.CANCELLED_MEETING, inv.evaluate(GamePhase.DISCUSSION, true, 5.0, true, 42_000L));

        // Detective reveal earning capped at max
        PlayerRecord det = new PlayerRecord(UUID.randomUUID(), "Det", Role.DETECTIVE, 1);
        assertTrue(det.grantDetectiveReveal(2));
        assertEquals(2, det.getDetectiveRevealsLeft());
        assertFalse(det.grantDetectiveReveal(2));

        // Hunger rules
        assertFalse(HungerRules.isHungerFrozen(GamePhase.GRACE, true));
        assertFalse(HungerRules.isHungerFrozen(GamePhase.SURVIVAL, true));
        assertFalse(HungerRules.isHungerFrozen(GamePhase.FINAL_SHOWDOWN, true));
        assertTrue(HungerRules.isHungerFrozen(GamePhase.DISCUSSION, true));
        assertTrue(HungerRules.isHungerFrozen(GamePhase.VOTE, true));
        assertFalse(HungerRules.isHungerFrozen(GamePhase.DISCUSSION, false));
        assertTrue(HungerRules.shouldOverridePeaceful("PEACEFUL"));
        assertFalse(HungerRules.shouldOverridePeaceful("NORMAL"));
        assertEquals(5.0f, HungerRules.START_SATURATION, 0.001f);
    }
}
