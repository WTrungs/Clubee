package com.clubee.server.modules.term.service;

import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.modules.term.api.TermApi;
import com.clubee.server.modules.term.api.TermProvisioning;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.api.TermView;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TermService implements TermApi, TermProvisioning {

	private final TermRepository termRepository;
	private final ClubMutationLock clubMutationLock;

	TermService(TermRepository termRepository, ClubMutationLock clubMutationLock) {
		this.termRepository = termRepository;
		this.clubMutationLock = clubMutationLock;
	}

	@Override
	@Transactional
	public TermView startFirstTerm(UUID clubId, LocalDate startOn, UUID createdBy) {
		clubMutationLock.acquire(clubId);
		return toView(termRepository.saveAndFlush(Term.firstTerm(clubId, startOn, createdBy)));
	}

	@Override
	@Transactional
	public UUID configureRunningTerm(UUID clubId, String name, LocalDate startOn, LocalDate endOn) {
		clubMutationLock.acquire(clubId);
		Term current = termRepository.findByClubIdAndStatusIn(clubId, TermStatus.CURRENT)
			.orElseThrow(() -> new IllegalStateException("Club has no current term: " + clubId));
		if (Term.FIRST_TERM_NAME.equals(current.getName())) {
			current.updatePeriod(name, startOn, endOn);
			termRepository.saveAndFlush(current);
		}
		return current.getId();
	}

	@Override
	@Transactional
	public UUID createClosedTermIfMissing(UUID clubId, String name, LocalDate startOn, LocalDate endOn, UUID createdBy) {
		clubMutationLock.acquire(clubId);
		Optional<Term> existing = termRepository.findByClubIdOrderByStartOnDesc(clubId).stream()
			.filter(term -> term.getName().equals(name))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Term created = termRepository.saveAndFlush(Term.of(clubId, name, startOn, endOn, TermStatus.CLOSED, createdBy));
		return created.getId();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<TermView> findCurrent(UUID clubId) {
		return termRepository.findByClubIdAndStatusIn(clubId, TermStatus.CURRENT).map(TermService::toView);
	}

	@Override
	@Transactional(readOnly = true)
	public List<TermView> findCurrentIn(Collection<UUID> clubIds) {
		return clubIds.isEmpty() ? List.of() : termRepository.findByClubIdInAndStatusIn(clubIds, TermStatus.CURRENT)
			.stream().map(TermService::toView).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public boolean hasPreparing(UUID clubId) {
		return termRepository.findByClubIdAndStatusIn(clubId, List.of(TermStatus.PREPARING)).isPresent();
	}

	@Override
	@Transactional(readOnly = true)
	public List<TermView> listByClub(UUID clubId) {
		return termRepository.findByClubIdOrderByStartOnDesc(clubId).stream().map(TermService::toView).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<TermView> listByClubs(Collection<UUID> clubIds) {
		return clubIds.isEmpty() ? List.of()
			: termRepository.findByClubIdIn(clubIds).stream().map(TermService::toView).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<TermView> findById(UUID clubId, UUID termId) {
		return termRepository.findByIdAndClubId(termId, clubId).map(TermService::toView);
	}

	private static TermView toView(Term term) {
		return new TermView(term.getId(), term.getClubId(), term.getName(), term.getStartOn(), term.getEndOn(),
			term.getStatus());
	}

}
