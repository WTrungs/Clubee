package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.recruitment.entity.ApplicationStatus;
import com.clubee.server.modules.recruitment.repository.ApplicationCount;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

record ApplicationTally(Map<ApplicationStatus, Long> byStatus) {
    static final ApplicationTally EMPTY = new ApplicationTally(Map.of());

    static Map<UUID, ApplicationTally> of(List<ApplicationCount> counts) {
        return counts.stream().collect(Collectors.groupingBy(ApplicationCount::recruitmentId,
            Collectors.collectingAndThen(Collectors.toMap(ApplicationCount::status, ApplicationCount::total), ApplicationTally::new)));
    }

    long live() {
        return byStatus.entrySet().stream().filter(entry -> entry.getKey() != ApplicationStatus.WITHDRAWN).mapToLong(Map.Entry::getValue).sum();
    }

    long submitted() {
        return byStatus.getOrDefault(ApplicationStatus.SUBMITTED, 0L);
    }

    boolean hasAny() {
        return !byStatus.isEmpty();
    }
}
