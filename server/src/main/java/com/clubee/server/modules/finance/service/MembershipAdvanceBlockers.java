package com.clubee.server.modules.finance.service;

import com.clubee.server.modules.member.api.MembershipBlockerSource;
import com.clubee.server.modules.finance.entity.AdvanceStatus;
import com.clubee.server.modules.finance.repository.AdvanceRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MembershipAdvanceBlockers implements MembershipBlockerSource {
    private final AdvanceRepository advances;

    @Override
    public List<Blocker> resignBlockers(UUID clubId, UUID accountId) {
        return advances.findByClubIdAndRequesterIdAndStatusIn(clubId, accountId, AdvanceStatus.OPEN).stream()
            .map(advance -> new Blocker("ADVANCE", advance.getId(), clubId, advance.getPurpose())).toList();
    }
}
