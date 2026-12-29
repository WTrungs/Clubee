package com.clubee.server.modules.term.repository;

import com.clubee.server.modules.term.api.TermStatus;
import com.clubee.server.modules.term.entity.Term;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TermRepository extends Repository<Term, UUID> {

	Term saveAndFlush(Term term);

	void flush();

	Optional<Term> findByClubIdAndStatusIn(UUID clubId, Collection<TermStatus> statuses);

	Optional<Term> findByClubIdAndId(UUID clubId, UUID id);

	List<Term> findByClubIdOrderByStartOnDesc(UUID clubId);

	List<Term> findByClubIdInAndStatusIn(Collection<UUID> clubIds, Collection<TermStatus> statuses);

	List<Term> findByClubIdIn(Collection<UUID> clubIds);

	Optional<Term> findByIdAndClubId(UUID id, UUID clubId);

}
