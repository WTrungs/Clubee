package com.clubee.server.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.clubee.server.modules.recruitment.api.RecruitmentProvisioning;
import com.clubee.server.modules.recruitment.api.RecruitmentSeed;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecruitmentSeederTest {

	@Mock private RecruitmentProvisioning recruitment;

	@Test
	void createsFourRecruitmentPeriodsAcrossThreeClubs() {
		SeedContext context = new SeedContext();
		UUID guitar = UUID.randomUUID();
		UUID english = UUID.randomUUID();
		UUID volunteer = UUID.randomUUID();
		context.putClub(SeedKeys.CLUB_GUITAR, guitar);
		context.putClub(SeedKeys.CLUB_ENGLISH, english);
		context.putClub(SeedKeys.CLUB_VOLUNTEER, volunteer);
		for (String key : List.of(SeedKeys.DEPT_EN_CONTENT, SeedKeys.DEPT_LOGISTICS, SeedKeys.DEPT_MEDIA,
			SeedKeys.DEPT_MUSIC, SeedKeys.DEPT_VOL_FIELD)) {
			context.putDepartment(key, UUID.randomUUID());
		}
		for (String email : List.of(SeedKeys.EMAIL_ANH, SeedKeys.EMAIL_DAT, SeedKeys.EMAIL_HA, SeedKeys.EMAIL_KHOA,
			SeedKeys.EMAIL_KIET, SeedKeys.EMAIL_LINH, SeedKeys.EMAIL_MAI, SeedKeys.EMAIL_NAM, SeedKeys.EMAIL_NGOC,
			SeedKeys.EMAIL_SON, SeedKeys.EMAIL_TAM, SeedKeys.EMAIL_THAO, SeedKeys.EMAIL_TRAM, SeedKeys.EMAIL_TU,
			SeedKeys.EMAIL_VY)) {
			context.putAccount(email, UUID.randomUUID());
		}
		new RecruitmentSeeder(recruitment, new SeedClock(Clock.fixed(Instant.parse("2026-01-15T00:00:00Z"), ZoneOffset.UTC)))
			.seed(context);

		ArgumentCaptor<RecruitmentSeed> seeds = ArgumentCaptor.forClass(RecruitmentSeed.class);
		verify(recruitment, times(4)).createIfMissing(seeds.capture());
		assertThat(seeds.getAllValues()).extracting(RecruitmentSeed::clubId)
			.containsExactlyInAnyOrder(guitar, guitar, english, volunteer);
		assertThat(seeds.getAllValues()).extracting(seed -> seed.applications().size())
			.containsExactlyInAnyOrder(1, 2, 4, 5);
	}

	@Test
	void skipsWhenNoClubsAreAvailable() {
		new RecruitmentSeeder(recruitment, new SeedClock(Clock.systemUTC())).seed(new SeedContext());
		verifyNoInteractions(recruitment);
	}
}
