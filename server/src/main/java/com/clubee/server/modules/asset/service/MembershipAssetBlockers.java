package com.clubee.server.modules.asset.service;

import com.clubee.server.modules.member.api.MembershipBlockerSource;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
class MembershipAssetBlockers implements MembershipBlockerSource {
    private final AssetLoanRepository loans;

    @Override
    public List<Blocker> resignBlockers(UUID clubId, UUID accountId) {
        return loans.findFiltered(clubId, accountId, AssetLoanStatus.ON_LOAN, null).stream()
            .map(loan -> new Blocker("ASSET_LOAN", loan.getId(), clubId, loan.getAssetName())).toList();
    }
}
