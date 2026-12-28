package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.EventStaff;
import com.clubee.server.modules.event.entity.EventStaffKind;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface EventStaffRepository extends Repository<EventStaff, UUID> {

	EventStaff save(EventStaff staff);

	EventStaff saveAndFlush(EventStaff staff);

	List<EventStaff> findByEventIdAndLeftAtIsNull(UUID eventId);

	List<EventStaff> findByEventIdAndAccountIdAndLeftAtIsNull(UUID eventId, UUID accountId);

	List<EventStaff> findByEventIdInAndLeftAtIsNull(Collection<UUID> eventIds);

	List<EventStaff> findBySubcommitteeIdAndLeftAtIsNull(UUID subcommitteeId);

	boolean existsByEventIdAndAccountIdAndLeftAtIsNull(UUID eventId, UUID accountId);

	Optional<EventStaff> findBySubcommitteeIdAndAccountIdAndLeftAtIsNull(UUID subcommitteeId, UUID accountId);

	List<EventStaff> findByAccountIdAndLeftAtIsNull(UUID accountId);

	List<EventStaff> findByAccountIdAndKind(UUID accountId, EventStaffKind kind);

	List<EventStaff> findByEventIdInAndAccountIdAndLeftAtIsNull(Collection<UUID> eventIds, UUID accountId);

	@Query("""
		SELECT DISTINCT e.clubId FROM EventStaff s JOIN Event e ON e.id = s.eventId
		WHERE s.accountId = :accountId AND s.sourceClubId = :homeClubId AND s.leftAt IS NULL
		""")
	List<UUID> findHostClubIds(@Param("homeClubId") UUID homeClubId, @Param("accountId") UUID accountId);

	List<EventStaff> findByEventIdAndSourceClubIdAndLeftAtIsNull(UUID eventId, UUID sourceClubId);

	long countBySubcommitteeIdAndLeftAtIsNull(UUID subcommitteeId);

}
