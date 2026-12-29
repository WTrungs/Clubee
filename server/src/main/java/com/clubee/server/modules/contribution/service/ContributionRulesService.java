package com.clubee.server.modules.contribution.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.modules.contribution.dto.ContributionRuleSetResponse;
import com.clubee.server.modules.contribution.dto.ContributionRulesResponse;
import com.clubee.server.modules.contribution.dto.ContributionRulesViewResponse;
import com.clubee.server.modules.contribution.dto.PersonRefResponse;
import com.clubee.server.modules.contribution.dto.UpdateContributionRulesRequest;
import com.clubee.server.modules.contribution.entity.ContributionRuleSet;
import com.clubee.server.modules.contribution.entity.ContributionRules;
import com.clubee.server.modules.contribution.repository.ContributionRuleSetRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ContributionRulesService {

	static final String EDIT = "EDIT";

	private final ContributionGate gate;

	private final ContributionRuleSetRepository ruleSetRepository;

	private final ContributionPeople people;

	private final Clock clock;

	@Transactional(readOnly = true)
	public ContributionRulesViewResponse view(UUID clubId, UUID accountId) {
		return viewOf(gate.enter(clubId, accountId));
	}

	@Transactional
	public ContributionRulesViewResponse update(UUID clubId, UUID accountId, UpdateContributionRulesRequest request) {
		ContributionViewer viewer = gate.enter(clubId, accountId);
		ContributionGate.require(viewer, Permission.KPI_01, "error.contribution.forbidden.rules");
		long saved = ruleSetRepository.countByClubId(clubId);
		if (request.version() == null || request.version() != saved) {
			throw versionConflict();
		}
		ContributionGate.requireActive(viewer);
		ContributionRules rules = RuleInputs.parse(request.rules());
		try {
			ruleSetRepository.saveAndFlush(ContributionRuleSet.of(clubId, Math.toIntExact(saved + 1), accountId,
				Instant.now(clock), rules));
		}
		catch (DataIntegrityViolationException ex) {
			throw versionConflict();
		}
		return viewOf(viewer);
	}

	private ContributionRulesViewResponse viewOf(ContributionViewer viewer) {
		List<ContributionRuleSet> sets = ruleSetRepository.findByClubIdOrderBySequenceDesc(viewer.clubId());
		Map<UUID, PersonRefResponse> authors = people.of(sets.stream().map(ContributionRuleSet::getCreatedBy).toList());
		List<ContributionRuleSetResponse> views = sets.stream()
			.map(set -> new ContributionRuleSetResponse(set.getId(), set.getEffectiveFrom(),
				authors.get(set.getCreatedBy()), ContributionRulesResponse.from(set.rules())))
			.toList();
		ContributionRuleSetResponse current = views.isEmpty() ? null : views.getFirst();
		List<String> actions = viewer.has(Permission.KPI_01) && !viewer.club().dissolved() ? List.of(EDIT) : List.of();
		return new ContributionRulesViewResponse(current == null ? ContributionRulesResponse.from(ContributionRules.ZERO)
			: current.rules(), current, views.isEmpty() ? List.of() : views.subList(1, views.size()), actions,
			sets.size());
	}

	private static BusinessException versionConflict() {
		return new BusinessException(ErrorCode.VERSION_CONFLICT).withDetail("error.contribution.version.rules");
	}

}
