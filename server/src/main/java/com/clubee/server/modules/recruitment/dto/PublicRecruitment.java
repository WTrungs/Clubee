package com.clubee.server.modules.recruitment.dto;

import com.clubee.server.modules.recruitment.entity.RecruitmentStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PublicRecruitment(UUID id, RecruitmentClubRef club, String name, String description, Instant opensAt, Instant closesAt,
        RecruitmentStatus status, List<RecruitmentDepartment> departments, List<RecruitmentRequest.Question> questions,
        boolean collectsStudentId, MyApplication myApplication, String applyBlocker) {
}
