package com.clubee.server.modules.roster.repository;

import com.clubee.server.modules.roster.entity.MemberInvitation;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface MemberInvitationRepository extends Repository<MemberInvitation, UUID> {

	MemberInvitation saveAndFlush(MemberInvitation invitation);

	@Modifying
	@Query("update MemberInvitation i set i.useCount = i.useCount + 1 where i.id = :id")
	void countUse(@Param("id") UUID id);

	Optional<MemberInvitation> findByIdAndClubId(UUID id, UUID clubId);

	Optional<MemberInvitation> findByToken(String token);

	List<MemberInvitation> findByIdIn(Collection<UUID> ids);

	List<MemberInvitation> findByClubIdOrderByCreatedAtDescIdDesc(UUID clubId);

	List<MemberInvitation> findByClubIdAndEmail(UUID clubId, String email);

}
