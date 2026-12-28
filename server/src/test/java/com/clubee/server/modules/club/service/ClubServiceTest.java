package com.clubee.server.modules.club.service;

import static com.clubee.server.modules.club.service.ClubFixtures.ACCOUNT_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.BOARD;
import static com.clubee.server.modules.club.service.ClubFixtures.CLUB_ID;
import static com.clubee.server.modules.club.service.ClubFixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.club.api.ClubEventQuery;
import com.clubee.server.modules.club.api.ClubStatusChanged;
import com.clubee.server.modules.club.api.GeneralFundQuery;
import com.clubee.server.modules.club.dto.ClubDetailResponse;
import com.clubee.server.modules.club.dto.ClubTransitionRequest;
import com.clubee.server.modules.club.dto.CreateClubRequest;
import com.clubee.server.modules.club.dto.UpdateClubRequest;
import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubSettings;
import com.clubee.server.modules.club.entity.ClubStatus;
import com.clubee.server.modules.club.entity.ClubStatusChange;
import com.clubee.server.modules.club.repository.ClubRepository;
import com.clubee.server.modules.club.repository.ClubSettingsRepository;
import com.clubee.server.modules.club.repository.ClubStatusChangeRepository;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipProvisioning;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.org.api.AccessView;
import com.clubee.server.modules.org.api.ClubAccess;
import com.clubee.server.modules.org.api.StandingPositions;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ClubServiceTest {

	@Mock
	private ClubRepository clubRepository;

	@Mock
	private ClubSettingsRepository settingsRepository;

	@Mock
	private ClubStatusChangeRepository statusChangeRepository;

	@Mock
	private MembershipQuery membershipQuery;

	@Mock
	private MembershipProvisioning membershipProvisioning;

	@Mock
	private TermApi termApi;

	@Mock
	private ClubAccess clubAccess;

	@Mock
	private AccountDirectory accountDirectory;

	@Mock
	private ClubEventQuery clubEvents;

	@Mock
	private ApplicationEventPublisher eventPublisher;

	@Mock
	private StandingPositions standingPositions;

	@Mock
	private GeneralFundQuery generalFunds;

	private static final UUID GENERAL_FUND_ID = UUID.randomUUID();

	private ClubService service;

	private final Club club = ClubFixtures.club();

	@BeforeEach
	void setUp() {
		service = new ClubService(clubRepository, settingsRepository, statusChangeRepository,
			new ClubGuard(clubRepository, membershipQuery), new PersonRefs(accountDirectory), membershipQuery,
			membershipProvisioning, termApi, clubAccess, standingPositions, List.of(), clubEvents, generalFunds, eventPublisher,
			Validation.buildDefaultValidatorFactory().getValidator(), ClubFixtures.CLOCK);
		lenient().when(clubRepository.findById(CLUB_ID)).thenReturn(Optional.of(club));
		lenient().when(standingPositions.authorityOf(any(), any(), any())).thenReturn(OptionalInt.empty());
		lenient().when(generalFunds.generalFundOf(CLUB_ID)).thenReturn(GENERAL_FUND_ID);
		lenient().when(clubRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
		lenient().when(termApi.findCurrent(CLUB_ID)).thenReturn(Optional.empty());
		lenient().when(statusChangeRepository.findFirstByClubIdOrderByCreatedAtDesc(CLUB_ID))
			.thenReturn(Optional.empty());
		memberIs(MemberStatus.ACTIVE);
		accessIs(BOARD);
	}

	@Test
	void createSetsUpFounderTermAndPosition() {
		TermView term = new TermView(UUID.randomUUID(), CLUB_ID, "Nhiệm kỳ đầu tiên", TODAY,
			TODAY.plusYears(1).minusDays(1), TermStatus.RUNNING);
		when(clubRepository.saveAndFlush(any())).thenAnswer(call -> {
			Club saved = call.getArgument(0);
			ReflectionTestUtils.setField(saved, "id", CLUB_ID);
			return saved;
		});
		when(termApi.startFirstTerm(CLUB_ID, TODAY, ACCOUNT_ID)).thenReturn(term);
		when(termApi.findCurrent(CLUB_ID)).thenReturn(Optional.of(term));

		ClubDetailResponse response = service.create(ACCOUNT_ID,
			new CreateClubRequest("  CLB Cờ vua  ", "CV", "Thể thao", "Chơi cờ mỗi tuần một buổi."));

		assertThat(response.name()).isEqualTo("CLB Cờ vua");
		assertThat(response.status()).isEqualTo("ACTIVE");
		assertThat(response.foundedOn()).isEqualTo(TODAY);
		assertThat(response.currentTermName()).isEqualTo("Nhiệm kỳ đầu tiên");
		verify(settingsRepository).saveAndFlush(any(ClubSettings.class));
		verify(membershipProvisioning).addFounder(CLUB_ID, ACCOUNT_ID, TODAY);
		verify(clubAccess).assignFounder(CLUB_ID, ACCOUNT_ID, term.startOn(), term.endOn());
	}

	@Test
	void getRejectsUnknownClubOutsiderAndPendingMember() {
		UUID unknown = UUID.randomUUID();
		assertCode(() -> service.get(unknown, ACCOUNT_ID), ErrorCode.CLUB_NOT_FOUND);

		memberIs(MemberStatus.PENDING);
		assertCode(() -> service.get(CLUB_ID, ACCOUNT_ID), ErrorCode.MEMBERSHIP_PENDING);

		when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID)).thenReturn(Optional.empty());
		assertCode(() -> service.get(CLUB_ID, ACCOUNT_ID), ErrorCode.NOT_A_MEMBER);
	}

	@Test
	void detailCarriesTheGeneralFundOfTheClub() {
		ClubDetailResponse response = service.get(CLUB_ID, ACCOUNT_ID);

		assertThat(response.generalFundId()).isEqualTo(GENERAL_FUND_ID.toString());
		assertThat(response.viewerRole()).isEqualTo("MEMBER");
	}

	@Test
	void eventGuestSeesOnlyThePublicProfile() {
		when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID)).thenReturn(Optional.empty());
		when(clubEvents.isGuest(CLUB_ID, ACCOUNT_ID)).thenReturn(true);

		ClubDetailResponse response = service.get(CLUB_ID, ACCOUNT_ID);

		assertThat(response.viewerRole()).isEqualTo("EVENT_GUEST");
		assertThat(response.name()).isEqualTo(club.getName());
		assertThat(response.rules()).isEmpty();
		assertThat(response.memberCount()).isZero();
		assertThat(response.currentTerm()).isNull();
		assertThat(response.myPositionTitles()).isEmpty();
		assertThat(response.allowedActions()).isEmpty();
		assertThat(response.generalFundId()).isEmpty();
		assertThat(response.lastStatusChange()).isNull();
	}

	@Test
	void detailShowsImagesToMembersInEveryStatus() {
		UUID logoId = UUID.randomUUID();
		club.changeLogo(logoId);
		club.changeStatus(ClubStatus.DISSOLVED);

		ClubDetailResponse response = service.get(CLUB_ID, ACCOUNT_ID);

		assertThat(response.logoUrl()).isEqualTo("/api/v1/public/clubs/" + CLUB_ID + "/logo?v=" + logoId);
		assertThat(response.coverUrl()).isNull();
	}

	@Test
	void updateChangesProfile() {
		ClubDetailResponse response = service.update(CLUB_ID, ACCOUNT_ID, update("CLB Nhạc cụ", "0912 345.678", 3L));

		assertThat(response.name()).isEqualTo("CLB Nhạc cụ");
		assertThat(response.contactPhone()).isEqualTo("0912345678");
		assertThat(club.getSearchName()).isEqualTo("clb nhac cu mc");
	}

	@Test
	void updateChecksPermissionThenVersionThenValues() {
		accessIs(AccessView.NONE);
		assertCode(() -> service.update(CLUB_ID, ACCOUNT_ID, update("A", "1", 1L)), ErrorCode.FORBIDDEN);

		accessIs(BOARD);
		assertCode(() -> service.update(CLUB_ID, ACCOUNT_ID, update("A", "1", 1L)), ErrorCode.VERSION_CONFLICT);
		assertCode(() -> service.update(CLUB_ID, ACCOUNT_ID, update("A", "1", null)), ErrorCode.VERSION_CONFLICT);
		assertThatThrownBy(() -> service.update(CLUB_ID, ACCOUNT_ID, update("A", "1", 3L)))
			.isInstanceOf(ConstraintViolationException.class);
		verify(clubRepository, never()).saveAndFlush(any());
	}

	@Test
	void dissolvedClubRejectsWritesBeforeCheckingPermission() {
		club.changeStatus(ClubStatus.DISSOLVED);
		accessIs(AccessView.NONE);

		assertCode(() -> service.update(CLUB_ID, ACCOUNT_ID, update("CLB Nhạc", null, 3L)), ErrorCode.CLUB_DISSOLVED);
		assertCode(() -> service.transition(CLUB_ID, ACCOUNT_ID, transition("DISSOLVE")), ErrorCode.CLUB_DISSOLVED);
	}

	@ParameterizedTest
	@CsvSource({
		"ACTIVE, SUSPEND, SUSPENDED",
		"ACTIVE, DISSOLVE, DISSOLVED",
		"SUSPENDED, REACTIVATE, ACTIVE",
		"SUSPENDED, DISSOLVE, DISSOLVED"})
	void validTransitionsRecordHistory(ClubStatus from, String action, ClubStatus to) {
		club.changeStatus(from);
		ArgumentCaptor<ClubStatusChange> change = ArgumentCaptor.forClass(ClubStatusChange.class);

		ClubDetailResponse response = service.transition(CLUB_ID, ACCOUNT_ID, transition(action));

		assertThat(response.status()).isEqualTo(to.name());
		verify(statusChangeRepository).saveAndFlush(change.capture());
		assertThat(change.getValue().getFromStatus()).isEqualTo(from);
		assertThat(change.getValue().getToStatus()).isEqualTo(to);
		verify(eventPublisher).publishEvent(
			new ClubStatusChanged(CLUB_ID, club.getName(), from.name(), to.name(), "Lý do đủ dài", ACCOUNT_ID));
	}

	@Test
	void dissolveWaitsForEveryEventBeforeCheckingTheReason() {
		lenient().when(clubEvents.unclosedEventNames(CLUB_ID)).thenReturn(List.of("Đêm nhạc", "Giải cờ"));
		accessIs(AccessView.NONE);
		assertCode(() -> service.transition(CLUB_ID, ACCOUNT_ID, new ClubTransitionRequest("DISSOLVE", "", 2L)),
			ErrorCode.FORBIDDEN);
		accessIs(BOARD);
		assertCode(() -> service.transition(CLUB_ID, ACCOUNT_ID, new ClubTransitionRequest("DISSOLVE", "", 2L)),
			ErrorCode.VERSION_CONFLICT);

		assertThatThrownBy(() -> service.transition(CLUB_ID, ACCOUNT_ID, new ClubTransitionRequest("DISSOLVE", "", 3L)))
			.isInstanceOfSatisfying(BusinessException.class, error -> {
				assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CLUB_HAS_OPEN_EVENTS);
				assertThat(error.getDetailKey()).isEqualTo("error.club.openEvents");
				assertThat(error.getDetailArgs()).containsExactly("2", "Đêm nhạc, Giải cờ");
			});

		assertThat(club.getStatus()).isEqualTo(ClubStatus.ACTIVE);
		verify(clubRepository, never()).saveAndFlush(any());
		verifyNoInteractions(statusChangeRepository, eventPublisher);
	}

	@Test
	void suspendAndReactivateIgnoreEvents() {
		service.transition(CLUB_ID, ACCOUNT_ID, transition("SUSPEND"));
		service.transition(CLUB_ID, ACCOUNT_ID, transition("REACTIVATE"));

		verifyNoInteractions(clubEvents);
	}

	@ParameterizedTest
	@CsvSource({"ACTIVE, REACTIVATE", "SUSPENDED, SUSPEND"})
	void invalidTransitionsAreRejected(ClubStatus from, String action) {
		club.changeStatus(from);

		assertCode(() -> service.transition(CLUB_ID, ACCOUNT_ID, transition(action)), ErrorCode.INVALID_TRANSITION);
	}

	@Test
	void transitionRequiresBoardAndValidInput() {
		accessIs(AccessView.NONE);
		assertCode(() -> service.transition(CLUB_ID, ACCOUNT_ID, transition("SUSPEND")), ErrorCode.FORBIDDEN);

		accessIs(BOARD);
		assertThatThrownBy(() -> service.transition(CLUB_ID, ACCOUNT_ID, new ClubTransitionRequest("XOA", "  ab ", 3L)))
			.isInstanceOfSatisfying(ConstraintViolationException.class,
				ex -> assertThat(ex.getConstraintViolations())
					.extracting(violation -> violation.getPropertyPath().toString())
					.containsExactlyInAnyOrder("action", "reason"));
		verify(statusChangeRepository, never()).saveAndFlush(any());
		verifyNoInteractions(eventPublisher);
	}

	private void memberIs(MemberStatus status) {
		lenient().when(membershipQuery.findCurrent(CLUB_ID, ACCOUNT_ID))
			.thenReturn(Optional.of(ClubFixtures.membership(status)));
	}

	private void accessIs(AccessView access) {
		lenient().when(clubAccess.accessOf(CLUB_ID, ACCOUNT_ID)).thenReturn(access);
	}

	private static UpdateClubRequest update(String name, String phone, Long version) {
		return new UpdateClubRequest(name, "MC", "Nghệ thuật", "Sinh hoạt âm nhạc hằng tuần.", null, phone, null, "",
			false, version);
	}

	private static ClubTransitionRequest transition(String action) {
		return new ClubTransitionRequest(action, "Lý do đủ dài", 3L);
	}

	private static void assertCode(Runnable call, ErrorCode code) {
		assertThatThrownBy(call::run).isInstanceOfSatisfying(BusinessException.class,
			ex -> assertThat(ex.getErrorCode()).isEqualTo(code));
	}

}
