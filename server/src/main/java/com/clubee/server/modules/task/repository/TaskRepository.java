package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskScopeType;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface TaskRepository extends Repository<Task, UUID> {

	Task save(Task task);

	Optional<Task> findByIdAndClubId(UUID id, UUID clubId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT t FROM Task t WHERE t.id = :id AND t.clubId = :clubId")
	Optional<Task> findByIdAndClubIdForUpdate(@Param("id") UUID id, @Param("clubId") UUID clubId);

	List<Task> findByClubId(UUID clubId);

	@Query("""
		SELECT t FROM Task t
		WHERE t.clubId = :clubId AND (t.ownerId = :accountId OR t.assignerId = :accountId)
			AND t.status IN ('ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW')
		ORDER BY t.dueAt ASC, t.id ASC
		""")
	List<Task> findOpenInClub(@Param("clubId") UUID clubId, @Param("accountId") UUID accountId);

	@Query("""
		SELECT t FROM Task t
		WHERE t.scopeType = 'SUBCOMMITTEE' AND t.scopeId IN :subcommitteeIds
			AND (t.ownerId = :accountId OR t.assignerId = :accountId)
			AND t.status IN ('ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW')
		ORDER BY t.dueAt ASC, t.id ASC
		""")
	List<Task> findOpenInSubcommittees(@Param("subcommitteeIds") Collection<UUID> subcommitteeIds,
		@Param("accountId") UUID accountId);

	@Query("""
		SELECT t FROM Task t
		WHERE t.clubId = :clubId AND t.scopeType = :scopeType AND t.scopeId IN :scopeIds
			AND t.status IN ('ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW')
		""")
	List<Task> findOpenInScopes(@Param("clubId") UUID clubId, @Param("scopeType") TaskScopeType scopeType,
		@Param("scopeIds") Collection<UUID> scopeIds);

	List<Task> findByOwnerId(UUID ownerId);

	@Query("""
		SELECT t FROM Task t
		WHERE (t.ownerId = :accountId AND t.status = 'ASSIGNED')
			OR (t.assignerId = :accountId AND t.status = 'PENDING_REVIEW')
		""")
	List<Task> findAwaiting(@Param("accountId") UUID accountId);

	List<Task> findByIdIn(Collection<UUID> ids);

	@Query("""
		SELECT t FROM Task t
		WHERE t.status IN ('ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW')
			AND t.dueAt >= :now
			AND t.dueAt < :dueBefore
			AND (t.remindedFor IS NULL OR t.remindedFor <> t.dueAt)
		ORDER BY t.dueAt ASC, t.id ASC
		""")
	List<Task> findNotReminded(@Param("now") Instant now, @Param("dueBefore") Instant dueBefore);

	@Query("""
		SELECT t FROM Task t
		WHERE t.status IN ('ASSIGNED', 'IN_PROGRESS', 'PENDING_REVIEW')
			AND t.dueAt < :now
			AND (t.overdueHandledFor IS NULL OR t.overdueHandledFor <> t.dueAt)
		ORDER BY t.dueAt ASC, t.id ASC
		""")
	List<Task> findOverdueNotHandled(@Param("now") Instant now);

	@Modifying
	@Query("""
		UPDATE Task t SET t.remindedFor = t.dueAt
		WHERE t.id = :id AND (t.remindedFor IS NULL OR t.remindedFor <> t.dueAt)
		""")
	int markReminded(@Param("id") UUID id);

	@Modifying
	@Query("""
		UPDATE Task t SET t.overdueHandledFor = t.dueAt
		WHERE t.id = :id AND (t.overdueHandledFor IS NULL OR t.overdueHandledFor <> t.dueAt)
		""")
	int markOverdueHandled(@Param("id") UUID id);

}
