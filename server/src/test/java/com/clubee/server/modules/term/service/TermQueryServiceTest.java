package com.clubee.server.modules.term.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermPreparationContext;
import org.springframework.beans.factory.ObjectProvider;
import com.clubee.server.modules.term.dto.TermListItemResponse;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TermQueryServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();
	private static final UUID VIEWER_ID = UUID.randomUUID();
	@Mock private TermRepository termRepository;
	@Mock private MembershipQuery membershipQuery;
	@Mock private ObjectProvider<TermPreparationContext> contextProvider;
	@Mock private TermPreparationContext preparationContext;
	@Mock private ObjectProvider<com.clubee.server.modules.term.api.TermExtensionContext> extensionProvider;
	@Mock private com.clubee.server.modules.term.api.TermExtensionContext extensionContext;
	private TermQueryService service;

	@BeforeEach
	void setUp() {
		service = new TermQueryService(termRepository, membershipQuery, contextProvider, extensionProvider);
		org.mockito.Mockito.lenient().when(extensionProvider.getObject()).thenReturn(extensionContext);
	}

	@Test
	void sortsByStatusThenStartDateThenIdAndMapsStoredValues() {
		when(contextProvider.getObject()).thenReturn(preparationContext);
		member(MemberStatus.ACTIVE);
		Term closed = term(1, TermStatus.CLOSED, LocalDate.of(2030, 1, 1));
		Term running = term(2, TermStatus.RUNNING, LocalDate.of(2026, 1, 1));
		Term preparing = term(3, TermStatus.PREPARING, LocalDate.of(2025, 1, 1));
		Term handingOver = term(4, TermStatus.HANDING_OVER, LocalDate.of(2026, 2, 1));
		Term sameDate = term(5, TermStatus.CLOSED, closed.getStartOn());
		Term older = term(6, TermStatus.CLOSED, LocalDate.of(2024, 1, 1));
		when(termRepository.findByClubIdOrderByStartOnDesc(CLUB_ID))
			.thenReturn(List.of(sameDate, older, closed, running, handingOver, preparing));

		List<TermListItemResponse> result = service.list(CLUB_ID, VIEWER_ID);

		assertThat(result).extracting(TermListItemResponse::id)
			.containsExactly(preparing.getId(), handingOver.getId(), running.getId(), closed.getId(), sameDate.getId(), older.getId());
		assertThat(result.get(0)).isEqualTo(new TermListItemResponse(preparing.getId(), preparing.getName(),
			preparing.getStartOn(), preparing.getEndOn(), preparing.getStatus(), 7, List.of("VIEW_DETAILS")));
		assertThat(result.get(2).allowedActions()).containsExactly("VIEW_DETAILS");
		assertThat(result).filteredOn(item -> item.status() == TermStatus.HANDING_OVER || item.status() == TermStatus.CLOSED)
			.allSatisfy(item -> assertThat(item.allowedActions()).isEmpty());
	}

	@ParameterizedTest
	@EnumSource(value = MemberStatus.class, names = {"PROBATION", "ACTIVE", "ON_LEAVE"})
	void rosterMembersCanReadAnEmptyList(MemberStatus status) {
		member(status);
		when(termRepository.findByClubIdOrderByStartOnDesc(CLUB_ID)).thenReturn(List.of());
		assertThat(service.list(CLUB_ID, VIEWER_ID)).isEmpty();
	}

	@ParameterizedTest
	@EnumSource(value = MemberStatus.class, names = {"PENDING", "LEFT"})
	void nonRosterMembersCannotQueryTerms(MemberStatus status) {
		member(status);
		assertDenied(CLUB_ID);
	}

	@Test
	void missingMembershipCannotQueryTerms() {
		when(membershipQuery.findCurrent(CLUB_ID, VIEWER_ID)).thenReturn(Optional.empty());
		assertDenied(CLUB_ID);
	}

	@Test
	void membershipOfAnotherClubDoesNotGrantAccess() {
		UUID otherClub = UUID.randomUUID();
		when(membershipQuery.findCurrent(otherClub, VIEWER_ID)).thenReturn(Optional.empty());
		assertDenied(otherClub);
	}

	@Test
	void memberOfTwoClubsQueriesOnlyRequestedClub() {
		UUID otherClub = UUID.randomUUID();
		member(MemberStatus.ACTIVE);
		when(membershipQuery.findCurrent(otherClub, VIEWER_ID)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), otherClub, VIEWER_ID, MemberStatus.ACTIVE, LocalDate.now())));
		when(termRepository.findByClubIdOrderByStartOnDesc(CLUB_ID)).thenReturn(List.of(term(1, TermStatus.RUNNING, LocalDate.now())));
		when(termRepository.findByClubIdOrderByStartOnDesc(otherClub)).thenReturn(List.of());
		assertThat(service.list(CLUB_ID, VIEWER_ID)).hasSize(1);
		assertThat(service.list(otherClub, VIEWER_ID)).isEmpty();
		verify(termRepository).findByClubIdOrderByStartOnDesc(otherClub);
	}

	@Test
	void grantsEditOnlyForPreparingTermsWithSmallPermission() {
		member(MemberStatus.ACTIVE);
		when(contextProvider.getObject()).thenReturn(preparationContext);
		when(preparationContext.canManage(CLUB_ID, VIEWER_ID)).thenReturn(true);
		when(termRepository.findByClubIdOrderByStartOnDesc(CLUB_ID)).thenReturn(List.of(
			term(1, TermStatus.RUNNING, LocalDate.now()), term(2, TermStatus.PREPARING, LocalDate.now().plusYears(1))));
		var result = service.list(CLUB_ID, VIEWER_ID);
		assertThat(result.getFirst().allowedActions()).containsExactly("EDIT", "VIEW_DETAILS");
		assertThat(result.get(1).allowedActions()).containsExactly("VIEW_DETAILS");
	}

	@Test
	void grantsExtensionOnlyForRunningTermsWithTerm02() {
		member(MemberStatus.ACTIVE);
		when(extensionContext.canExtend(CLUB_ID, VIEWER_ID)).thenReturn(true);
		when(termRepository.findByClubIdOrderByStartOnDesc(CLUB_ID))
			.thenReturn(List.of(term(1, TermStatus.RUNNING, LocalDate.now())));
		assertThat(service.list(CLUB_ID, VIEWER_ID).getFirst().allowedActions()).containsExactly("VIEW_DETAILS", "EXTEND");
	}

	private void member(MemberStatus status) {
		when(membershipQuery.findCurrent(CLUB_ID, VIEWER_ID)).thenReturn(Optional.of(
			new MembershipView(UUID.randomUUID(), CLUB_ID, VIEWER_ID, status, LocalDate.of(2025, 1, 1))));
	}

	private void assertDenied(UUID clubId) {
		assertThatThrownBy(() -> service.list(clubId, VIEWER_ID)).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER));
		verifyNoInteractions(termRepository);
	}

	private static Term term(long id, TermStatus status, LocalDate startOn) {
		Term term = Term.of(CLUB_ID, "Nhiệm kỳ " + id, startOn, startOn.plusYears(1), status, VIEWER_ID);
		ReflectionTestUtils.setField(term, "id", new UUID(0, id));
		ReflectionTestUtils.setField(term, "version", 7L);
		return term;
	}

}
