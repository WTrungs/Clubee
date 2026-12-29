package com.clubee.server.modules.term.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.member.api.MembershipQuery;
import com.clubee.server.modules.member.api.MembershipView;
import com.clubee.server.modules.term.dto.TermListItemResponse;
import com.clubee.server.modules.term.api.TermPreparationContext;
import com.clubee.server.modules.term.api.TermExtensionContext;
import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.entity.Term;
import com.clubee.server.modules.term.repository.TermRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TermQueryService {

	private final TermRepository termRepository;
	private final MembershipQuery membershipQuery;
	private final ObjectProvider<TermPreparationContext> preparationContext;
	private final ObjectProvider<TermExtensionContext> extensionContext;

	@Transactional(readOnly = true)
	public TermStatus status(UUID clubId, UUID termId, UUID viewerId) {
		membershipQuery.findCurrent(clubId, viewerId).filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		return termRepository.findByIdAndClubId(termId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.TERM_NOT_FOUND)).getStatus();
	}

	@Transactional(readOnly = true)
	public List<TermListItemResponse> list(UUID clubId, UUID viewerId) {
		membershipQuery.findCurrent(clubId, viewerId).filter(MembershipView::canAccessClub)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_A_MEMBER));
		return termRepository.findByClubIdOrderByStartOnDesc(clubId).stream()
			.sorted(Comparator.comparingInt(TermQueryService::statusOrder)
				.thenComparing(Term::getStartOn, Comparator.reverseOrder())
				.thenComparing(term -> term.getId().toString()))
			.map(term -> {
				var actions = term.getStatus() != TermStatus.PREPARING ? List.<String>of()
					: preparationContext.getObject().canManage(clubId, viewerId) ? List.of("EDIT", "VIEW_DETAILS")
					: List.of("VIEW_DETAILS");
				if (term.getStatus() == TermStatus.RUNNING) {
					actions = extensionContext.getObject().canExtend(clubId, viewerId)
						? List.of("VIEW_DETAILS", "EXTEND") : List.of("VIEW_DETAILS");
				}
				return new TermListItemResponse(term.getId(), term.getName(), term.getStartOn(), term.getEndOn(),
					term.getStatus(), term.getVersion(), actions);
			}).toList();
	}

	private static int statusOrder(Term term) {
		return switch (term.getStatus()) {
			case PREPARING -> 0;
			case RUNNING, HANDING_OVER -> 1;
			case CLOSED -> 2;
		};
	}

}
