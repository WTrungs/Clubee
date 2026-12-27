package com.clubee.server.modules.term;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.clubee.server.TestcontainersConfig;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MemberStatus;
import com.clubee.server.modules.member.entity.Membership;
import com.clubee.server.modules.member.repository.MembershipRepository;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.dto.TermListItemResponse;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import com.clubee.server.modules.term.service.TermQueryService;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfig.class)
class TermListIT {

	private static final LocalDate START = LocalDate.of(2026, 1, 1);
	@Autowired private TermQueryService service;
	@Autowired private TermRepository termRepository;
	@Autowired private MembershipRepository membershipRepository;

	@Test
	void listsPersistedTermsInContractOrderAndKeepsClubScope() {
		UUID clubId = UUID.randomUUID();
		UUID otherClubId = UUID.randomUUID();
		UUID viewerId = UUID.randomUUID();
		membershipRepository.saveAndFlush(Membership.founder(clubId, viewerId, START));
		membershipRepository.saveAndFlush(Membership.founder(otherClubId, viewerId, START));
		Term closed = save(clubId, viewerId, "Closed", TermStatus.CLOSED, START.minusYears(1));
		Term current = save(clubId, viewerId, "Current", TermStatus.HANDING_OVER, START);
		Term next = save(clubId, viewerId, "Next", TermStatus.PREPARING, START.plusYears(1));
		Term other = save(otherClubId, viewerId, "Other club", TermStatus.RUNNING, START);

		assertThat(service.list(clubId, viewerId)).extracting(TermListItemResponse::id)
			.containsExactly(next.getId(), current.getId(), closed.getId());
		assertThat(service.list(otherClubId, viewerId)).extracting(TermListItemResponse::id)
			.containsExactly(other.getId());
		assertThat(service.list(clubId, viewerId).getFirst().allowedActions()).containsExactly("VIEW_DETAILS");
		assertThat(service.list(clubId, viewerId).subList(1, 3))
			.allSatisfy(item -> assertThat(item.allowedActions()).isEmpty());
	}

	@Test
	void returnsEmptyListForAuthorizedClubWithoutTerms() {
		UUID clubId = UUID.randomUUID();
		UUID viewerId = UUID.randomUUID();
		membershipRepository.saveAndFlush(Membership.of(clubId, viewerId, MemberStatus.ON_LEAVE, START, null, null));
		assertThat(service.list(clubId, viewerId)).isEmpty();
	}

	@Test
	void membershipOfOneClubCannotReadAnotherClub() {
		UUID clubId = UUID.randomUUID();
		UUID otherClubId = UUID.randomUUID();
		UUID viewerId = UUID.randomUUID();
		membershipRepository.saveAndFlush(Membership.founder(clubId, viewerId, START));
		save(otherClubId, UUID.randomUUID(), "Private term", TermStatus.RUNNING, START);
		assertThatThrownBy(() -> service.list(otherClubId, viewerId)).isInstanceOfSatisfying(BusinessException.class,
			error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOT_A_MEMBER));
	}

	private Term save(UUID clubId, UUID creatorId, String name, TermStatus status, LocalDate startOn) {
		return termRepository.saveAndFlush(Term.of(clubId, name, startOn, startOn.plusYears(1), status, creatorId));
	}

}
