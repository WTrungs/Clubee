package com.clubee.server.modules.asset.service;

import com.clubee.server.modules.account.api.PersonName;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import com.clubee.server.modules.asset.repository.AssetRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.term.api.*;
import com.clubee.server.modules.term.api.HandoverPayload.*;
import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class HandoverAssetSource implements HandoverSourceProvider {
    private final AssetRepository assets;
    private final AssetLoanRepository loans;

    @Override
    public Set<HandoverItemKind> kinds() { return Set.of(HandoverItemKind.ASSETS); }

    @Override
    @Transactional(readOnly = true)
    public List<HandoverSource> load(TermView from, LocalDate today, Instant now) {
        var rows = assets.findByClubId(from.clubId());
        var onLoan = loans.findFiltered(from.clubId(), null, AssetLoanStatus.ON_LOAN, null).stream()
            .sorted(Comparator.comparing((com.clubee.server.modules.asset.entity.AssetLoan loan) -> loan.getDueOn()).thenComparing(loan -> loan.getId())).toList();
        var assetIds = rows.stream().map(Asset::getId).collect(java.util.stream.Collectors.toSet());
        if (onLoan.stream().anyMatch(loan -> !assetIds.contains(loan.getAssetId()))) throw new BusinessException(ErrorCode.HANDOVER_DATA_INCONSISTENT);
        if (rows.isEmpty()) return List.of();
        var quantities = new Quantities(rows.stream().mapToInt(Asset::getGoodQty).sum(), rows.stream().mapToInt(Asset::getDamagedQty).sum(),
            rows.stream().mapToInt(Asset::getLostQty).sum(), rows.stream().mapToInt(Asset::getDisposedQty).sum());
        var lending = onLoan.stream().map(loan -> new LoanInfo(loan.getId(), loan.getAssetName(),
            new PersonName(loan.getBorrowerId(), loan.getBorrowerName()), loan.getQuantity(), loan.getDueOn(), loan.getDueOn().isBefore(today))).toList();
        var revisions = new ArrayList<HandoverSource.Revision>();
        rows.forEach(asset -> revisions.add(new HandoverSource.Revision(asset.getId().toString(), asset.getVersion(), "ASSET")));
        onLoan.forEach(loan -> revisions.add(new HandoverSource.Revision(loan.getId().toString(), loan.getVersion(), "LOAN")));
        return List.of(new HandoverSource(HandoverItemKind.ASSETS, from.clubId(), "Tài sản của CLB",
            new HandoverPayload(null, null, null, null, null, new AssetsInfo(rows.size(), quantities, lending)), revisions, ""));
    }
}
