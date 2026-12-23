package dev.riberii.mafia.core;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Changeable voting. Not voting counts as SKIP.
 * Supports both anonymous and public result views.
 */
public final class VoteTally {

    public static final UUID SKIP = new UUID(0L, 0L);

    public record TallyResult(
            Map<UUID, Integer> countsByTarget,
            int skipCount,
            Optional<UUID> electedTarget,
            boolean tied,
            Map<UUID, UUID> votesByVoter
    ) {}

    private final Map<UUID, UUID> votes = new HashMap<>();

    public void castVote(UUID voter, UUID targetOrSkip) {
        votes.put(voter, targetOrSkip == null ? SKIP : targetOrSkip);
    }

    public Optional<UUID> getVote(UUID voter) {
        return Optional.ofNullable(votes.get(voter));
    }

    public void clear() {
        votes.clear();
    }

    public int totalVotesCast() {
        return votes.size();
    }

    public TallyResult tally(Collection<UUID> eligibleVoters, Collection<UUID> validTargets) {
        Map<UUID, Integer> counts = new LinkedHashMap<>();
        Map<UUID, UUID> snapshot = new LinkedHashMap<>();
        int skipCount = 0;

        for (UUID voter : eligibleVoters) {
            UUID choice = votes.getOrDefault(voter, SKIP);
            if (SKIP.equals(choice) || !validTargets.contains(choice)) {
                skipCount++;
                snapshot.put(voter, SKIP);
            } else {
                counts.merge(choice, 1, Integer::sum);
                snapshot.put(voter, choice);
            }
        }

        int highest = skipCount;
        UUID leader = null;
        boolean tie = false;

        for (Map.Entry<UUID, Integer> entry : counts.entrySet()) {
            int c = entry.getValue();
            if (c > highest) {
                highest = c;
                leader = entry.getKey();
                tie = false;
            } else if (c == highest) {
                tie = true;
            }
        }

        Optional<UUID> elected = (!tie && leader != null) ? Optional.of(leader) : Optional.empty();
        return new TallyResult(
                Collections.unmodifiableMap(counts),
                skipCount,
                elected,
                tie,
                Collections.unmodifiableMap(snapshot)
        );
    }
}
