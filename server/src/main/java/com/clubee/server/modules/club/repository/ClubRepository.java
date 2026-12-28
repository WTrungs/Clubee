package com.clubee.server.modules.club.repository;

import com.clubee.server.modules.club.entity.Club;
import com.clubee.server.modules.club.entity.ClubStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ClubRepository extends Repository<Club, UUID> {

	Club saveAndFlush(Club club);

	Optional<Club> findById(UUID id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from Club c where c.id = :id")
	Optional<Club> findByIdForUpdate(@Param("id") UUID id);

	List<Club> findByIdIn(Collection<UUID> ids);

	List<Club> findAll();

	List<Club> findByStatus(ClubStatus status);

	boolean existsByName(String name);

	Optional<Club> findByName(String name);

	@Query("""
		select c from Club c
		where c.status = :status
			and locate(:keyword, c.searchName) > 0
			and (:field = '' or c.field = :field)
		order by lower(c.name), c.id
		""")
	Page<Club> searchByStatus(@Param("status") ClubStatus status, @Param("keyword") String keyword,
		@Param("field") String field, Pageable pageable);

	@Query("""
		select c from Club c
		where (c.status <> :hidden or c.id in :ownIds)
			and locate(:keyword, c.searchDirectory) > 0
		order by lower(c.name), c.id
		""")
	Page<Club> searchDirectory(@Param("hidden") ClubStatus hidden, @Param("ownIds") Collection<UUID> ownIds,
		@Param("keyword") String keyword, Pageable pageable);

	@Query("select distinct c.field from Club c where c.status = :status")
	List<String> findFieldsByStatus(@Param("status") ClubStatus status);

	boolean existsByIdAndStatus(UUID id, ClubStatus status);

}
