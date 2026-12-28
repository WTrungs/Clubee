package com.clubee.server.modules.recruitment.repository;

import com.clubee.server.modules.recruitment.entity.RoundResult;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface RoundResultRepository extends Repository<RoundResult, UUID> {
    RoundResult saveAndFlush(RoundResult result);
    List<RoundResult> findByApplicationIdIn(Collection<UUID> applicationIds);
}
