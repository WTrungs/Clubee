package com.clubee.server.modules.recruitment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.org.api.OrgProvisioning;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed;
import com.clubee.server.modules.recruitment.repository.InterviewBookingRepository;
import com.clubee.server.modules.recruitment.repository.InterviewSlotRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentApplicationRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentJudgeRepository;
import com.clubee.server.modules.recruitment.repository.RecruitmentRepository;
import com.clubee.server.modules.recruitment.repository.RoundResultRepository;
import com.clubee.server.modules.recruitment.repository.ScorecardRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecruitmentProvisioningServiceTest {

	@Mock private RecruitmentRepository recruitments;
	@Mock private RecruitmentJudgeRepository judges;
	@Mock private RecruitmentApplicationRepository applications;
	@Mock private RoundResultRepository results;
	@Mock private InterviewSlotRepository slots;
	@Mock private InterviewBookingRepository bookings;
	@Mock private ScorecardRepository scorecards;
	@Mock private RecruitmentConfigurations configurations;
	@Mock private RecruitmentDepartments departments;
	@Mock private OrgProvisioning org;
	@Mock private AccountDirectory accounts;

	@Test
	void leavesAnExistingRecruitmentUnchanged() {
		UUID club = UUID.randomUUID();
		Instant start = Instant.parse("2026-01-01T00:00:00Z");
		Instant end = Instant.parse("2026-01-10T00:00:00Z");
		RecruitmentSeed seed = new RecruitmentSeed(club, UUID.randomUUID(), start, "Đợt mẫu", "", start, end,
			List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null);
		when(recruitments.existsByClubIdAndName(club, seed.name())).thenReturn(true);
		var service = new RecruitmentProvisioningService(recruitments, judges, applications, results, slots, bookings,
			scorecards, configurations, departments, org, accounts);

		assertThat(service.createIfMissing(seed)).isFalse();
		verify(recruitments, never()).saveAndFlush(any());
		verifyNoInteractions(judges, applications, results, slots, bookings, scorecards, configurations, departments, org, accounts);
	}
}
