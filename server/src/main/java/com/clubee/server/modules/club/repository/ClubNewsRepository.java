package com.clubee.server.modules.club.repository;

import com.clubee.server.modules.club.entity.ClubNews;
import com.clubee.server.modules.club.entity.NewsStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface ClubNewsRepository extends Repository<ClubNews, UUID> {

	ClubNews saveAndFlush(ClubNews news);

	boolean existsByClubIdAndTitle(UUID clubId, String title);

	Optional<ClubNews> findByIdAndClubId(UUID id, UUID clubId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select n from ClubNews n where n.id = :id and n.clubId = :clubId")
	Optional<ClubNews> findByIdAndClubIdForUpdate(@Param("id") UUID id, @Param("clubId") UUID clubId);

	@Query("""
		select n from ClubNews n
		where n.clubId = :clubId
			and n.status in :statuses
			and locate(:keyword, n.searchTitle) > 0
		order by coalesce(n.publishedAt, n.updatedAt) desc, n.id desc
		""")
	Page<ClubNews> search(@Param("clubId") UUID clubId, @Param("statuses") Collection<NewsStatus> statuses,
		@Param("keyword") String keyword, Pageable pageable);

}
