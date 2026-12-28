package com.clubee.server.modules.term.repository;

import com.clubee.server.common.persistence.ClubCount;
import com.clubee.server.modules.term.entity.HandoverItem;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface HandoverItemRepository extends Repository<HandoverItem, UUID> {
    HandoverItem save(HandoverItem item);
    void flush();
    List<HandoverItem> findByClubIdAndHandoverId(UUID clubId, UUID handoverId);

    @Query("""
        select new com.clubee.server.common.persistence.ClubCount(i.clubId, count(i)) from HandoverItem i
        where i.handoverId in :handoverIds and i.status = 'PENDING' group by i.clubId
        """)
    List<ClubCount> countPendingByClub(@Param("handoverIds") Collection<UUID> handoverIds);
}
