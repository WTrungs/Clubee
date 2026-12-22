package com.clubee.server.modules.task.repository;

import com.clubee.server.modules.task.entity.Task;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Lock;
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

	List<Task> findByOwnerId(UUID ownerId);

	List<Task> findByIdIn(Collection<UUID> ids);

}
