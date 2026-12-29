package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.club.api.OpenActivitySource;
import com.clubee.server.modules.club.api.OpenActivityType;
import com.clubee.server.modules.club.api.OpenRecruitment;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class OpenRecruitmentSource implements OpenActivitySource {
    private final RecruitmentRepository recruitments;
    private final RecruitmentConfigurations configurations;
    private final RecruitmentDepartments departments;
    private final Clock clock;

    @Override
    public OpenActivityType type() {
        return OpenActivityType.RECRUITMENT;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OpenRecruitment> open(Collection<UUID> clubIds) {
        if (clubIds.isEmpty()) return List.of();
        return recruitments.findOpenIn(clubIds, Instant.now(clock)).stream()
            .map(row -> new OpenRecruitment(row.getId(), row.getClubId(), row.getName(), row.getClosesAt(),
                departments.quotasOf(row.getClubId(), configurations.of(row)).stream()
                    .map(department -> new OpenRecruitment.Department(department.id(), department.name(), department.quota())).toList()))
            .toList();
    }
}
