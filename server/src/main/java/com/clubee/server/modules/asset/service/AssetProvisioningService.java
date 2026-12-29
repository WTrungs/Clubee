package com.clubee.server.modules.asset.service;

import com.clubee.server.modules.asset.api.AssetProvisioning;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetCategory;
import com.clubee.server.modules.asset.entity.AssetHistory;
import com.clubee.server.modules.asset.entity.AssetHistoryKind;
import com.clubee.server.modules.asset.entity.AssetIncident;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import com.clubee.server.modules.asset.entity.IncidentKind;
import com.clubee.server.modules.asset.entity.IncidentResolution;
import com.clubee.server.modules.asset.entity.LoanProgramType;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AssetProvisioningService implements AssetProvisioning {

	private final AssetRepository assetRepository;

	private final AssetHistoryRepository historyRepository;

	private final AssetLoanRepository loanRepository;

	private final AssetIncidentRepository incidentRepository;

	private final AssetGuard guard;

	@Override
	@Transactional
	public UUID createAssetIfMissing(SeedAsset spec) {
		Optional<Asset> existing = assetRepository.search(spec.clubId(), null, "", Pageable.unpaged()).stream()
			.filter(a -> a.getName().equalsIgnoreCase(spec.name()))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		Asset asset = assetRepository.save(Asset.create(
			spec.clubId(),
			spec.name(),
			AssetCategory.valueOf(spec.category()),
			spec.unitValue(),
			spec.location(),
			spec.custodianId(),
			spec.note(),
			spec.goodQty(),
			spec.damagedQty(),
			spec.lostQty(),
			spec.disposedQty(),
			spec.createdBy()));
		historyRepository.save(AssetHistory.record(
			asset.getId(), spec.clubId(), spec.createdBy(), spec.createdByName(), AssetHistoryKind.CREATED,
			"Tạo tài sản " + spec.name() + " (" + asset.totalQuantity() + " chiếc).", spec.note(), spec.createdAt()));
		return asset.getId();
	}

	@Override
	@Transactional
	public UUID addLoanIfMissing(SeedLoan spec) {
		Optional<AssetLoan> existing = loanRepository
			.findFiltered(spec.clubId(), spec.borrowerId(), null, spec.assetId()).stream()
			.filter(l -> l.getPurpose().equalsIgnoreCase(spec.purpose()))
			.findFirst();
		if (existing.isPresent()) {
			return existing.get().getId();
		}
		AssetLoan loan = AssetLoan.request(
			spec.clubId(), spec.assetId(), spec.assetName(), spec.borrowerId(), spec.borrowerName(),
			spec.quantity(), spec.purpose(), spec.borrowOn(), spec.dueOn(), spec.requestedAt())
			.fromDepartment(guard.departmentNamesOf(spec.clubId(), Set.of(spec.borrowerId())).get(spec.borrowerId()));
		if (spec.programType() != null && spec.programId() != null) {
			loan.forProgram(LoanProgramType.valueOf(spec.programType()), spec.programId(), spec.programName());
		}
		AssetLoanStatus target = AssetLoanStatus.valueOf(spec.status());
		switch (target) {
			case ON_LOAN -> loan.approve(spec.decidedBy(), spec.decidedAt());
			case RETURNED -> {
				loan.approve(spec.decidedBy(), spec.decidedAt());
				loan.markReturned(spec.returnedBy(), spec.returnedAt(),
					spec.returnedGood() != null ? spec.returnedGood() : spec.quantity(),
					spec.returnedDamaged() != null ? spec.returnedDamaged() : 0,
					spec.returnedLost() != null ? spec.returnedLost() : 0,
					spec.returnNote());
			}
			case REJECTED -> loan.reject(spec.decidedBy(), spec.decidedAt(), spec.rejectReason());
			case WITHDRAWN -> loan.withdraw(spec.withdrawnAt());
			case PENDING -> {
			}
		}
		return loanRepository.saveAndFlush(loan).getId();
	}

	@Override
	@Transactional
	public void addIncidentIfMissing(SeedIncident spec) {
		boolean exists = incidentRepository.findByClub(spec.clubId(), spec.assetId(), Pageable.unpaged()).stream()
			.anyMatch(i -> i.getDescription().equalsIgnoreCase(spec.description()));
		if (exists) {
			return;
		}
		incidentRepository.save(AssetIncident.record(
			spec.clubId(),
			spec.assetId(),
			spec.assetName(),
			spec.loanId(),
			spec.borrowerId(),
			spec.borrowerName(),
			IncidentKind.valueOf(spec.kind()),
			spec.quantity(),
			spec.description(),
			IncidentResolution.valueOf(spec.resolution()),
			spec.resolutionNote(),
			spec.reportedBy(),
			spec.reportedByName(),
			spec.reportedAt()));
		historyRepository.save(AssetHistory.record(
			spec.assetId(), spec.clubId(), spec.reportedBy(), spec.reportedByName(), AssetHistoryKind.INCIDENT,
			"Ghi nhận sự cố " + spec.kind() + " (" + spec.quantity() + " chiếc).", spec.description(),
			spec.reportedAt()));
	}

}
