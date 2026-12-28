package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.org.api.ClubStanding;
import com.clubee.server.modules.org.api.Permission;
import com.clubee.server.modules.recruitment.api.ApplicationAttentionQuery;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ApplicationAttentionService implements ApplicationAttentionQuery {
    private final RecruitmentRepository recruitments;
    private final RecruitmentApplicationRepository applications;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Integer> countFor(Collection<ClubStanding> runningClubs) {
        Map<UUID, Set<Permission>> grants = runningClubs.stream().filter(standing -> standing.has(Permission.REC_04))
            .collect(Collectors.toMap(ClubStanding::clubId, ClubStanding::permissions));
        List<Recruitment> undecided = grants.isEmpty() ? List.of() : recruitments.findByClubIdInAndClosedAtIsNullAndFinalizedAtIsNull(grants.keySet());
        if (undecided.isEmpty()) return Map.of();
        var tallies = ApplicationTally.of(applications.countByStatus(undecided.stream().map(Recruitment::getId).toList()));
        var now = Instant.now(clock);
        return undecided.stream().collect(Collectors.groupingBy(Recruitment::getClubId, Collectors.summingInt(row -> Math.toIntExact(
            RecruitmentViews.actionCount(row.statusAt(now), grants.get(row.getClubId()), tallies.getOrDefault(row.getId(), ApplicationTally.EMPTY))))));
    }
}
