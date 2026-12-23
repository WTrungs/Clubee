package com.clubee.server.modules.audit.repository;

import com.clubee.server.modules.audit.entity.AuditLog;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends Repository<AuditLog, UUID>, JpaSpecificationExecutor<AuditLog> {

	AuditLog save(AuditLog log);

	List<AuditLog> findByClubIdAndActionInOrderByOccurredAtDescSeqDesc(UUID clubId, java.util.Collection<String> actions);

	@Query(nativeQuery = true, value = """
		select distinct on (actor_id) actor_id as "actorId", actor_name as "actorName" from audit_log
		where club_id = :clubId order by actor_id, occurred_at desc, seq desc
		""")
	List<ActorRow> findActors(@Param("clubId") UUID clubId);

}
