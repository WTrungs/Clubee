package com.clubee.server.modules.term.repository;

import com.clubee.server.modules.term.entity.Handover;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface HandoverRepository extends Repository<Handover, UUID> {
    Handover saveAndFlush(Handover handover);
    Optional<Handover> findByIdAndClubId(UUID id, UUID clubId);
    Optional<Handover> findByClubIdAndStatus(UUID clubId, String status);
    List<Handover> findByClubIdInAndStatus(Collection<UUID> clubIds, String status);
    List<Handover> findByClubIdOrderByCreatedAtDesc(UUID clubId);
}
