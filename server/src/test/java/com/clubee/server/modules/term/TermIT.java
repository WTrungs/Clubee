package com.clubee.server.modules.term;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfig.class)
class TermIT {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

	@Autowired
	private TermApi termApi;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void firstTermIsCurrent() {
		UUID clubId = UUID.randomUUID();

		TermView term = termApi.startFirstTerm(clubId, TODAY, UUID.randomUUID());

		assertThat(termApi.findCurrent(clubId)).contains(term);
		assertThat(termApi.findCurrent(UUID.randomUUID())).isEmpty();
		assertThat(termApi.findById(clubId, term.id())).contains(term);
		assertThat(termApi.findById(UUID.randomUUID(), term.id())).isEmpty();
	}

	@Test
	void clubHasAtMostOneCurrentTerm() {
		UUID clubId = UUID.randomUUID();
		TermView first = termApi.startFirstTerm(clubId, TODAY, UUID.randomUUID());

		assertThatThrownBy(() -> termApi.startFirstTerm(clubId, TODAY, UUID.randomUUID()))
			.isInstanceOf(DataIntegrityViolationException.class);

		jdbcTemplate.update("UPDATE term SET status = 'HANDING_OVER' WHERE id = ?", first.id());

		assertThat(termApi.findCurrent(clubId)).map(TermView::status).contains(TermStatus.HANDING_OVER);
		assertThatThrownBy(() -> termApi.startFirstTerm(clubId, TODAY, UUID.randomUUID()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void closedTermIsNotCurrent() {
		UUID clubId = UUID.randomUUID();
		TermView first = termApi.startFirstTerm(clubId, TODAY, UUID.randomUUID());
		jdbcTemplate.update("UPDATE term SET status = 'CLOSED' WHERE id = ?", first.id());

		assertThat(termApi.findCurrent(clubId)).isEmpty();
		assertThat(termApi.findById(clubId, first.id())).map(TermView::status).contains(TermStatus.CLOSED);

		TermView next = termApi.startFirstTerm(clubId, TODAY, UUID.randomUUID());

		assertThat(termApi.findCurrent(clubId)).map(TermView::id).contains(next.id());
	}

	@Test
	void constraintsRejectBadDatesAndStatus() {
		TermView term = termApi.startFirstTerm(UUID.randomUUID(), TODAY, UUID.randomUUID());

		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE term SET end_on = start_on WHERE id = ?", term.id()))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThatThrownBy(() -> jdbcTemplate.update("UPDATE term SET status = 'ARCHIVED' WHERE id = ?", term.id()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

}
