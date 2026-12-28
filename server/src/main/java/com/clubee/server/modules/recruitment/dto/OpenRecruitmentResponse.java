package com.clubee.server.modules.recruitment.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OpenRecruitmentResponse(UUID id, RecruitmentClubRef club, String name, Instant closesAt, List<RecruitmentDepartment> departments) {
}
