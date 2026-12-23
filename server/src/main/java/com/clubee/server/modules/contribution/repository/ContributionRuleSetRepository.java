package com.clubee.server.modules.contribution.repository;

import com.clubee.server.modules.contribution.entity.ContributionRuleSet;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ContributionRuleSetRepository extends Repository<ContributionRuleSet, UUID> {

	ContributionRuleSet saveAndFlush(ContributionRuleSet ruleSet);

	List<ContributionRuleSet> findByClubIdOrderBySequenceDesc(UUID clubId);

	long countByClubId(UUID clubId);

	Optional<ContributionRuleSet> findFirstByClubIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescSequenceDesc(
		UUID clubId, Instant at);

}
