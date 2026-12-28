package com.clubee.server.modules.member.repository;

import com.clubee.server.modules.member.entity.DepartmentStint;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface DepartmentStintRepository extends Repository<DepartmentStint, UUID> {

	DepartmentStint saveAndFlush(DepartmentStint stint);

	Optional<DepartmentStint> findByMembershipIdAndToOnIsNull(UUID membershipId);

	List<DepartmentStint> findByMembershipIdOrderByOpenedAtDescCreatedAtDesc(UUID membershipId);

	List<DepartmentStint> findByClubIdOrderByOpenedAtDescCreatedAtDesc(UUID clubId);

}
