package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.club.dto.ClubSettingsResponse;
import com.clubee.server.modules.club.dto.UpdateClubSettingsRequest;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClubSettingsServiceTest {

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private ClubSettingsRepository settingsRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	private ClubSettingsService service;

	@BeforeEach
	void setUp() {
		service = new ClubSettingsService(settingsRepository, new ClubGuard(clubRepository, membershipQuery),
			new PersonRefs(accountDirectory), clubAccess, Validation.buildDefaultValidatorFactory().getValidator(),
			ClubFixtures.CLOCK);
		lenient().when(clubRepository.findById(CLUB_ID)).thenReturn(Optional.of(ClubFixtures.club()));
		lenient().when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID))
			.thenReturn(Optional.of(ClubFixtures.membership(MemberStatus.ACTIVE)));
		lenient().when(clubAccess.accessOf(CLUB_ID, ACCOUNT_ID)).thenReturn(ClubFixtures.BOARD);
		lenient().when(settingsRepository.findByClubId(CLUB_ID))
			.thenReturn(Optional.of(ClubSettings.defaults(CLUB_ID)));
		lenient().when(settingsRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
		lenient().when(accountDirectory.namesOf(any()))
			.thenReturn(Map.of(ACCOUNT_ID, new PersonName(ACCOUNT_ID, "Nguyễn An")));
	}

	@Test
	void getReturnsDefaultsWithoutEditor() {
		ClubSettingsResponse response = service.get(CLUB_ID, ACCOUNT_ID);

		assertThat(response.inviteLinkDays()).isEqualTo(7);
		assertThat(response.expenseReceiptThreshold()).isEqualTo(200_000);
		assertThat(response.updatedAt()).isNull();
		assertThat(response.updatedBy()).isNull();
	}

	@Test
	void getAndUpdateRequireConfigurePermission() {
		when(clubAccess.accessOf(CLUB_ID, ACCOUNT_ID)).thenReturn(AccessView.NONE);

		assertCode(() -> service.get(CLUB_ID, ACCOUNT_ID), ErrorCode.FORBIDDEN);
		assertCode(() -> service.update(CLUB_ID, ACCOUNT_ID, request("7", "09-01", "02-01", null, 0L)),
			ErrorCode.FORBIDDEN);
	}

	@Test
	void updateRecordsEditor() {
		ClubSettingsResponse response = service.update(CLUB_ID, ACCOUNT_ID,
			request("10", "09-01", "02-01", "06-15", 0L));

		assertThat(response.inviteLinkDays()).isEqualTo(10);
		assertThat(response.summerStart()).isEqualTo("06-15");
		assertThat(response.updatedAt()).isNotNull();
		assertThat(response.updatedBy().fullName()).isEqualTo("Nguyễn An");
	}

	@Test
	void unchangedValuesAreNotSaved() {
		ClubSettingsResponse response = service.update(CLUB_ID, ACCOUNT_ID,
			request("7", "09-01", "02-01", null, 0L));

		assertThat(response.updatedAt()).isNull();
		verify(settingsRepository, never()).saveAndFlush(any());
	}

	@Test
	void updateRejectsStaleVersionBeforeValues() {
		assertCode(() -> service.update(CLUB_ID, ACCOUNT_ID, request("99", "x", "y", null, 5L)),
			ErrorCode.VERSION_CONFLICT);
	}

	@ParameterizedTest
	@CsvSource(nullValues = "none", value = {
		"0, 09-01, 02-01, none, inviteLinkDays",
		"31, 09-01, 02-01, none, inviteLinkDays",
		"1.5, 09-01, 02-01, none, inviteLinkDays",
		"7, 02-29, 02-01, none, semester1Start",
		"7, 09-01, 13-01, none, semester2Start",
		"7, 09-01, 09-01, none, semester2Start",
		"7, 09-01, 02-01, 02-01, summerStart",
		"7, 09-01, 02-01, 10-01, summerStart"})
	void updateRejectsInvalidValues(String days, String first, String second, String summer, String field) {
		assertThatThrownBy(() -> service.update(CLUB_ID, ACCOUNT_ID, request(days, first, second, summer, 0L)))
			.isInstanceOfSatisfying(ConstraintViolationException.class,
				ex -> assertThat(ex.getConstraintViolations())
					.extracting(violation -> violation.getPropertyPath().toString())
					.containsOnly(field));
	}

	private static UpdateClubSettingsRequest request(String inviteLinkDays, String first, String second,
		String summer, Long version) {
		return new UpdateClubSettingsRequest(true, false, new BigDecimal(inviteLinkDays), number(24), number(48),
			number(15), number(30), number(48), number(1), number(5), number(200_000), number(14), first, second,
			summer, version);
	}

	private static BigDecimal number(int value) {
		return BigDecimal.valueOf(value);
	}

	private static void assertCode(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
	}

}
