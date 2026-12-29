package com.clubee.server.modules.finance.repository;

import com.clubee.server.modules.finance.entity.AdvanceLine;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface AdvanceLineRepository extends Repository<AdvanceLine, UUID> {

	AdvanceLine saveAndFlush(AdvanceLine line);

	Optional<AdvanceLine> findByIdAndAdvanceId(UUID id, UUID advanceId);

	List<AdvanceLine> findByAdvanceId(UUID advanceId);

}
