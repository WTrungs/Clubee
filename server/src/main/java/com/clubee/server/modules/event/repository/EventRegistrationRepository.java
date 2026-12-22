package com.clubee.server.modules.event.repository;

import com.clubee.server.modules.event.entity.EventRegistration;
import com.clubee.server.modules.event.entity.EventRegistrationStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface EventRegistrationRepository extends Repository<EventRegistration, UUID> {

	EventRegistration save(EventRegistration registration);

	Optional<EventRegistration> findByIdAndEventIdAndClubId(UUID id, UUID eventId, UUID clubId);

	Optional<EventRegistration> findByGuestCode(String guestCode);

	@Query("""
		SELECT r FROM EventRegistration r
		WHERE r.eventId = :eventId AND r.accountId = :accountId AND r.status <> 'CANCELLED'
		""")
	Optional<EventRegistration> findActiveMember(@Param("eventId") UUID eventId, @Param("accountId") UUID accountId);

	@Query("""
		SELECT r FROM EventRegistration r
		WHERE r.eventId = :eventId AND r.status <> 'CANCELLED'
		ORDER BY r.registeredAt ASC, r.id ASC
		""")
	List<EventRegistration> findActiveByEventId(@Param("eventId") UUID eventId);

	@Query("""
		SELECT r FROM EventRegistration r
		WHERE r.eventId IN :eventIds AND r.status <> 'CANCELLED'
		""")
	List<EventRegistration> findActiveByEventIds(@Param("eventIds") Collection<UUID> eventIds);

	List<EventRegistration> findByEventIdAndStatusOrderByRegisteredAtAscIdAsc(
		UUID eventId, EventRegistrationStatus status);

	@Query("""
		SELECT DISTINCT r.eventId FROM EventRegistration r
		WHERE r.status = 'RECONFIRM_PENDING'
		  AND r.reconfirmDeadline IS NOT NULL
		  AND r.reconfirmDeadline <= :now
		""")
	List<UUID> findExpiredReconfirmEventIds(@Param("now") Instant now);

	@Query("""
		SELECT r FROM EventRegistration r
		WHERE r.eventId = :eventId
		  AND r.status = 'RECONFIRM_PENDING'
		  AND r.reconfirmDeadline IS NOT NULL
		  AND r.reconfirmDeadline <= :now
		ORDER BY r.registeredAt ASC, r.id ASC
		""")
	List<EventRegistration> findExpiredReconfirmByEventId(@Param("eventId") UUID eventId, @Param("now") Instant now);

	@Query("""
		SELECT r FROM EventRegistration r
		WHERE r.accountId = :accountId AND r.status <> 'CANCELLED'
		""")
	List<EventRegistration> findActiveByAccountId(@Param("accountId") UUID accountId);

}
