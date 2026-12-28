package com.clubee.server.modules.recruitment.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.org.api.RecruitmentPositionRecorder;
import com.clubee.server.modules.recruitment.entity.Recruitment;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class RecruitmentProvisioningServiceTest {

	@Mock private RecruitmentRepository recruitments;
	@Mock private RecruitmentJudgeRepository judges;
	@Mock private RecruitmentPositionRecorder positions;
	@Mock private JsonMapper json;
	@Mock private ClubMutationLock locks;

	@Test
	void leavesAnExistingRecruitmentUnchanged() {
		UUID club = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		Instant start = Instant.parse("2026-01-01T00:00:00Z");
		Instant end = Instant.parse("2026-01-10T00:00:00Z");
		var existing = Recruitment.create(club, actor, "Đợt mẫu", "Nội dung đã sửa", start, end, "{}");
		when(recruitments.findByClubIdOrderByOpensAtDesc(club)).thenReturn(List.of(existing));
		new RecruitmentProvisioningService(recruitments, judges, positions, json, locks).createIfMissing(
			club, actor, UUID.randomUUID(), "Đợt mẫu", start, end, List.of(UUID.randomUUID()));
		verify(recruitments, never()).saveAndFlush(any());
		verifyNoInteractions(judges, positions, json);
	}
}
