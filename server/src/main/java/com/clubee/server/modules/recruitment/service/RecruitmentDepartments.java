package com.clubee.server.modules.recruitment.service;

import com.clubee.server.modules.org.api.ClubDepartment;
import com.clubee.server.modules.org.api.DepartmentQuery;
import com.clubee.server.modules.recruitment.dto.RecruitmentConfiguration;
import com.clubee.server.modules.recruitment.dto.RecruitmentDepartment;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RecruitmentDepartments {
    static final String UNKNOWN = "Ban đã đóng";

    private final DepartmentQuery departments;

    Map<UUID, String> namesOf(UUID clubId) {
        return departments.findAll(clubId).stream().collect(Collectors.toMap(ClubDepartment::id, ClubDepartment::name));
    }

    List<RecruitmentDepartment> quotasOf(UUID clubId, RecruitmentConfiguration configuration) {
        var names = namesOf(clubId);
        return configuration.quotas().stream()
            .map(quota -> new RecruitmentDepartment(quota.departmentId(), names.getOrDefault(quota.departmentId(), UNKNOWN), quota.quota())).toList();
    }
}
