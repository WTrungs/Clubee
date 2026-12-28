package com.clubee.server.seed;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.clubee.server.modules.recruitment.api.RecruitmentProvisioning;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecruitmentSeederTest {

	@Mock private RecruitmentProvisioning recruitment;

	@Test
	void createsThreeRecruitmentPeriodsForGuitar() {
		SeedContext context = new SeedContext();
		UUID club = UUID.randomUUID();
		UUID department = UUID.randomUUID();
		UUID actor = UUID.randomUUID();
		context.putClub(SeedKeys.CLUB_GUITAR, club);
		context.putDepartment(SeedKeys.DEPT_EXTERNAL, department);
		context.putAccount(SeedKeys.EMAIL_ANH, actor);
		context.putAccount(SeedKeys.EMAIL_HA, UUID.randomUUID());
		context.putAccount(SeedKeys.EMAIL_HUY, UUID.randomUUID());
		new RecruitmentSeeder(recruitment, new SeedClock(Clock.fixed(Instant.parse("2026-01-15T00:00:00Z"), ZoneOffset.UTC)))
			.seed(context);
		verify(recruitment, times(3)).createIfMissing(eq(club), eq(actor), eq(department), any(), any(), any(), any());
	}

	@Test
	void skipsWhenClubOrDepartmentIsMissing() {
		new RecruitmentSeeder(recruitment, new SeedClock(Clock.systemUTC())).seed(new SeedContext());
		verifyNoInteractions(recruitment);
	}
}
