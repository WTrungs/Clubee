package com.clubee.server.modules.term.service;

import com.clubee.server.modules.member.api.MembershipBlockerSource;
import com.clubee.server.modules.term.repository.HandoverRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MembershipHandoverBlockers implements MembershipBlockerSource {
    private final HandoverRepository handovers;

    @Override
    public List<LeaveBlocker> leaveBlockers(UUID clubId, UUID accountId) {
        return resignBlockers(clubId, accountId).isEmpty() ? List.of()
            : List.of(new LeaveBlocker("HANDOVER_APPOINTEE", "Có tên trong kết quả bầu của nhiệm kỳ mới."));
    }

    @Override
    public List<Blocker> resignBlockers(UUID clubId, UUID accountId) {
        return handovers.findByClubIdAndStatus(clubId, "OPEN")
            .filter(handover -> handover.getAppointments().stream().anyMatch(row -> row.userId().equals(accountId)))
            .map(handover -> List.of(new Blocker("APPOINTMENT", handover.getId(), clubId, "Kết quả bầu của nhiệm kỳ mới")))
            .orElse(List.of());
    }
}
