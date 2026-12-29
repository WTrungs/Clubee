package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.Task;
import com.clubee.server.modules.task.entity.TaskStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface TaskStatisticsRepository extends Repository<Task, UUID> {

	@Query("""
		select new com.clubee.server.modules.task.repository.TaskCompletion(t.id, t.ownerId, t.dueAt, max(h.at))
		from Task t join TaskHistory h on h.taskId = t.id
		where t.clubId = :clubId and t.ownerId in :ownerIds and t.status = 'DONE' and h.toStatus = 'DONE'
		group by t.id, t.ownerId, t.dueAt
		having max(h.at) >= :start and max(h.at) < :end
		""")
	List<TaskCompletion> findCompletions(@Param("clubId") UUID clubId,
		@Param("ownerIds") Collection<UUID> ownerIds, @Param("start") Instant start, @Param("end") Instant end);

	@Query("""
		select new com.clubee.server.modules.task.repository.OpenTaskTotals(t.ownerId, count(t),
			count(case when t.dueAt < :now then 1 end))
		from Task t
		where t.clubId = :clubId and t.ownerId in :ownerIds and t.status in :open
		group by t.ownerId
		""")
	List<OpenTaskTotals> countOpen(@Param("clubId") UUID clubId, @Param("ownerIds") Collection<UUID> ownerIds,
		@Param("open") Collection<TaskStatus> open, @Param("now") Instant now);

	@Query("""
		select new com.clubee.server.modules.task.repository.SubcommitteeTaskCount(t.scopeId, t.ownerId, t.status,
			count(t), count(case when t.dueAt < :now then 1 end))
		from Task t
		where t.clubId = :clubId and t.scopeType = 'SUBCOMMITTEE' and t.scopeId in :subcommitteeIds
			and t.status <> 'CANCELLED'
		group by t.scopeId, t.ownerId, t.status
		""")
	List<SubcommitteeTaskCount> countBySubcommittee(@Param("clubId") UUID clubId,
		@Param("subcommitteeIds") Collection<UUID> subcommitteeIds, @Param("now") Instant now);

}
