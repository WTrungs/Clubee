package com.clubee.server.modules.term.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.term.api.TermView;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TermServiceTest {

	private static final UUID CLUB_ID = UUID.randomUUID();

	private static final UUID CREATOR_ID = UUID.randomUUID();

	@Mock
	private TermRepository termRepository;
	@Mock private ClubMutationLock clubMutationLock;

	private TermService service;

	@BeforeEach
	void setUp() {
		service = new TermService(termRepository, clubMutationLock);
	}

	@Test
	void startFirstTermSavesRunningTerm() {
		when(termRepository.saveAndFlush(any())).thenAnswer(invocation -> withId(invocation.getArgument(0)));

		TermView view = service.startFirstTerm(CLUB_ID, LocalDate.of(2026, 12, 7), CREATOR_ID);
		var order = org.mockito.Mockito.inOrder(clubMutationLock, termRepository);
		order.verify(clubMutationLock).acquire(CLUB_ID);
		order.verify(termRepository).saveAndFlush(any());

		ArgumentCaptor<Term> saved = ArgumentCaptor.forClass(Term.class);
		verify(termRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getClubId()).isEqualTo(CLUB_ID);
		assertThat(saved.getValue().getCreatedBy()).isEqualTo(CREATOR_ID);
		assertThat(view.id()).isNotNull();
		assertThat(view.name()).isEqualTo("Nhiệm kỳ đầu tiên");
		assertThat(view.status()).isEqualTo(TermStatus.RUNNING);
		assertThat(view.startOn()).isEqualTo(LocalDate.of(2026, 12, 7));
		assertThat(view.endOn()).isEqualTo(LocalDate.of(2027, 12, 6));
	}

	@ParameterizedTest
	@CsvSource({
		"2026-12-07, 2027-12-06",
		"2026-01-01, 2026-12-31",
		"2027-03-01, 2028-02-29",
		"2028-02-29, 2029-02-28",
		"2028-03-01, 2029-02-28"
	})
	void firstTermEndsOneDayBeforeSameDateNextYear(LocalDate startOn, LocalDate endOn) {
		assertThat(Term.firstTerm(CLUB_ID, startOn, CREATOR_ID).getEndOn()).isEqualTo(endOn);
	}

	@Test
	void findCurrentLooksForRunningOrHandingOver() {
		Term term = withId(Term.firstTerm(CLUB_ID, LocalDate.of(2026, 12, 7), CREATOR_ID));
		when(termRepository.findByClubIdAndStatusIn(CLUB_ID, TermStatus.CURRENT)).thenReturn(Optional.of(term));

		assertThat(service.findCurrent(CLUB_ID)).map(TermView::id).contains(term.getId());
		assertThat(TermStatus.CURRENT).containsExactlyInAnyOrder(TermStatus.RUNNING, TermStatus.HANDING_OVER);
	}

	private static Term withId(Term term) {
		ReflectionTestUtils.setField(term, "id", UUID.randomUUID());
		return term;
	}

}
