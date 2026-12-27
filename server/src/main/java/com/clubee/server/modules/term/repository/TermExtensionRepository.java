package com.clubee.server.modules.term.repository;

import com.clubee.server.modules.term.entity.TermExtension;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface TermExtensionRepository extends Repository<TermExtension, UUID> {
	TermExtension saveAndFlush(TermExtension extension);
	List<TermExtension> findByTermIdOrderByToEndOnAsc(UUID termId);
}
