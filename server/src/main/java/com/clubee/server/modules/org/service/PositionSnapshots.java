package com.clubee.server.modules.org.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.account.api.AccountDirectory;
import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.org.api.ClubScopeQuery;
import com.clubee.server.modules.org.api.EventRoleHolderQuery;
import com.clubee.server.modules.org.dto.PositionResponse;
import com.clubee.server.modules.org.dto.PositionSnapshot;
import com.clubee.server.modules.org.entity.ClubRole;
import com.clubee.server.modules.org.entity.PositionAssignment;
import com.clubee.server.modules.org.entity.ScopeType;
import com.clubee.server.modules.org.repository.DepartmentRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class PositionSnapshots {
	private final AccountDirectory accounts;
	private final ClubScopeQuery clubs;
	private final DepartmentRepository departments;
	private final EventRoleHolderQuery events;
	private final com.clubee.server.modules.org.api.RecruitmentRoleSource recruitment;
	private final JsonMapper json;

	PersonName person(UUID id) {
		return accounts.namesOf(List.of(id)).getOrDefault(id, new PersonName(id, "Không xác định tên tại thời điểm ghi nhận"));
	}

	PositionSnapshot current(PositionAssignment position, ClubRole role) {
		String name;
		if (position.getScopeType() == ScopeType.CLUB) name = clubs.nameOf(position.getClubId()).orElse("CLB");
		else if (position.getScopeType() == ScopeType.DEPARTMENT) name = departments.findByClubIdAndIdIn(position.getClubId(), List.of(position.getScopeId())).stream()
			.map(department -> department.getName()).findFirst().orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
        else if (position.getScopeType() == ScopeType.RECRUITMENT) name = recruitment.findScope(position.getClubId(), position.getScopeId())
            .map(scope -> scope.name()).orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
		else name = events.findScope(position.getClubId(), position.getScopeType().name(), position.getScopeId())
			.map(scope -> scope.name()).orElseThrow(() -> new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT));
		return new PositionSnapshot(new PositionResponse.RoleRef(role.getId(), role.getName(), role.getColor(), role.getLevel(), role.getTemplateKey()),
			new PositionResponse.Scope(position.getScopeType(), position.getScopeId(), name), person(position.getAccountId()), person(position.getAssignedBy()));
	}

	void capture(PositionAssignment position, ClubRole role) {
		position.captureSnapshot(json.writeValueAsString(current(position, role)));
	}

	PositionSnapshot historical(PositionAssignment position) {
		if (position.getAssignmentSnapshot() == null) throw new BusinessException(ErrorCode.ORG_DATA_INCONSISTENT);
		return json.readValue(position.getAssignmentSnapshot(), PositionSnapshot.class);
	}
}
