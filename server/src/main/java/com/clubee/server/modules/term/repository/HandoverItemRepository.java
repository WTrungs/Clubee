package com.clubee.server.modules.term.repository;

import com.clubee.server.modules.term.entity.HandoverItem;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface HandoverItemRepository extends Repository<HandoverItem, UUID> {
    HandoverItem save(HandoverItem item);
    void flush();
    List<HandoverItem> findByClubIdAndHandoverId(UUID clubId, UUID handoverId);
}
