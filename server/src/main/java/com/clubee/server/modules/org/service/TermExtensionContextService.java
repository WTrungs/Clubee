package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.org.api.ClubPermissionQuery;
import com.clubee.server.modules.org.api.ClubPermissionResult;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.PositionAssignmentRepository;
import com.clubee.server.modules.org.repository.ClubRoleRepository;
import com.clubee.server.modules.term.api.TermExtensionContext;
import com.clubee.server.modules.term.api.TermView;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class TermExtensionContextService implements TermExtensionContext {
	private final ClubPermissionQuery permissions;
	private final PositionAssignmentRepository positions;
	private final ClubRoleRepository roles;

	@Override
	@Transactional(readOnly = true)
	public boolean canExtend(UUID clubId, UUID accountId) {
		var result = permissions.permissionsOf(clubId, accountId);
		return result.status() == ClubPermissionResult.Status.RESOLVED && result.roleIdsByPermission().containsKey("TERM-02");
	}

	@Override
	@Transactional(readOnly = true)
	public int count(TermView term) {
		return selected(term).size();
	}

	@Override
	@Transactional(propagation = Propagation.MANDATORY)
	public List<MovedPosition> extend(TermView term, LocalDate endOn) {
		return selected(term).stream().map(position -> {
			var role = roles.findByClubIdAndIdIn(term.clubId(), List.of(position.getClubRoleId())).stream().findFirst()
				.orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
			position.extendWithTerm(term.endOn(), endOn);
			positions.saveAndFlush(position);
			return new MovedPosition(position.getId(), position.getAccountId(), role.getName());
		}).toList();
	}

	private List<PositionAssignment> selected(TermView term) {
		var stored = positions.findByClubId(term.clubId());
		for (var position : stored) {
			if (!position.getRole().isStanding()) continue;
			boolean missingTerm = position.getTermId() == null && (position.getEndOn() == null
				|| !position.getEndOn().isBefore(term.startOn())) && !position.getStartOn().isAfter(term.endOn());
			if (missingTerm || term.id().equals(position.getTermId()) && (!StandingPositionPeriod.consistent(position, term)
				|| position.getScopeType() != ScopeType.CLUB && position.getScopeType() != ScopeType.DEPARTMENT)) {
				throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
			}
		}
		return stored.stream().filter(position -> position.getRole().isStanding() && term.id().equals(position.getTermId())
			&& position.getRevokedAt() == null && position.getRevokedOn() == null && term.endOn().equals(position.getEndOn()))
			.sorted(Comparator.comparing(PositionAssignment::getId)).toList();
	}
}
