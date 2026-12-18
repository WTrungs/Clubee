package com.clubee.server.modules.asset.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.asset.dto.AssetIncidentResponse;
import com.clubee.server.modules.asset.dto.AssetPersonRef;
import com.clubee.server.modules.asset.dto.AssetRefResponse;
import com.clubee.server.modules.asset.dto.CreateIncidentRequest;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetHistory;
import com.clubee.server.modules.asset.entity.AssetHistoryKind;
import com.clubee.server.modules.asset.entity.AssetIncident;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.IncidentKind;
import com.clubee.server.modules.asset.entity.IncidentResolution;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetIncidentRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AssetIncidentService {

	private static final int QUANTITY_MAX = 9_999;

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private final AssetRepository assetRepository;

	private final AssetLoanRepository loanRepository;

	private final AssetHistoryRepository historyRepository;

	private final AssetIncidentRepository incidentRepository;

	private final AssetGuard guard;

	private final Clock clock;

	@Transactional
	public AssetIncidentResponse create(UUID clubId, UUID assetId, UUID accountId, CreateIncidentRequest request) {
		guard.requireRosterMember(clubId, accountId);
		Asset asset = assetRepository.findByIdAndClubIdForUpdate(assetId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
		guard.requireAssetManager(clubId, accountId);

		Map<String, String> errors = new LinkedHashMap<>();
		IncidentKind kind = parseKind(request.kind());
		if (kind == null) {
			errors.put("kind", "validation.asset.incident.kind.required");
		}
		Integer quantity = request.quantity();
		if (quantity == null || quantity < 1 || quantity > QUANTITY_MAX) {
			errors.put("quantity", "validation.asset.incident.quantity.min");
		}
		if (request.description().length() < REASON_MIN || request.description().length() > REASON_MAX) {
			errors.put("description", "validation.asset.incident.description.size");
		}
		IncidentResolution resolution = validateIncidentExtras(
			request.resolution(), request.resolutionNote(), request.photoIds(), "", errors);

		int available = Math.max(0, asset.getGoodQty() - loanRepository.sumOnLoanByAssetId(asset.getId()));
		if (!errors.containsKey("quantity") && quantity > available) {
			if (available == 0) {
				throw new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE).withDetail("error.asset.notEnoughIncidentZero");
			}
			throw new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE, available)
				.withDetail("error.asset.notEnoughIncident");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.asset.incident.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		Instant now = Instant.now(clock);
		int damagedDelta = kind == IncidentKind.DAMAGED ? quantity : 0;
		int lostDelta = kind == IncidentKind.LOST ? quantity : 0;
		asset.recordDamageOrLoss(damagedDelta, lostDelta);
		assetRepository.save(asset);

		String actorName = guard.fullNameOf(accountId);
		String resolutionNote = request.resolutionNote() == null || request.resolutionNote().isEmpty()
			? null
			: request.resolutionNote();
		AssetIncident saved = recordIncident(
			asset, null, kind, quantity, request.description(), resolution, resolutionNote, accountId, actorName, now);
		return toResponse(saved);
	}

	@Transactional(readOnly = true)
	public PageResponse<AssetIncidentResponse> list(
			UUID clubId, UUID accountId, UUID assetId, int page, int size) {
		guard.requireRosterMember(clubId, accountId);
		guard.requireAssetManager(clubId, accountId);
		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		Page<AssetIncident> result = incidentRepository.findByClub(clubId, assetId, PageRequest.of(safePage, safeSize));
		return PageResponse.from(result.map(AssetIncidentService::toResponse));
	}

	IncidentResolution validateIncidentExtras(
			String resolutionRaw,
			String resolutionNote,
			List<UUID> photoIds,
			String fieldPrefix,
			Map<String, String> errors) {
		IncidentResolution resolution = parseResolution(resolutionRaw);
		if (resolution == null) {
			errors.put(fieldPrefix + "resolution", "validation.asset.incident.resolution.required");
		}
		if (resolutionNote != null && resolutionNote.length() > REASON_MAX) {
			errors.put(fieldPrefix + "resolutionNote", "validation.asset.incident.resolutionNote.size");
		}
		if (photoIds != null && !photoIds.isEmpty()) {
			errors.put(fieldPrefix + "photoIds", "validation.asset.incident.photos.unsupported");
		}
		return resolution;
	}

	AssetIncident recordIncident(
			Asset asset,
			AssetLoan loan,
			IncidentKind kind,
			int quantity,
			String description,
			IncidentResolution resolution,
			String resolutionNote,
			UUID actorId,
			String actorName,
			Instant at) {
		AssetIncident incident = incidentRepository.save(AssetIncident.record(
			asset.getClubId(),
			asset.getId(),
			asset.getName(),
			loan == null ? null : loan.getId(),
			loan == null ? null : loan.getBorrowerId(),
			loan == null ? null : loan.getBorrowerName(),
			kind,
			quantity,
			description,
			resolution,
			resolutionNote,
			actorId,
			actorName,
			at));
		String whose = loan == null ? "" : " khi " + loan.getBorrowerName() + " mượn";
		String kindLabel = kind == IncidentKind.DAMAGED ? "Hỏng" : "Mất";
		String summary = kindLabel + " " + quantity + " chiếc" + whose + ". Hướng xử lý: " + resolution.label();
		historyRepository.save(AssetHistory.record(
			asset.getId(), asset.getClubId(), actorId, actorName,
			AssetHistoryKind.INCIDENT, summary, description, at));
		return incident;
	}

	private static AssetIncidentResponse toResponse(AssetIncident incident) {
		AssetPersonRef borrower = incident.getBorrowerId() == null
			? null
			: new AssetPersonRef(incident.getBorrowerId(), incident.getBorrowerName());
		return new AssetIncidentResponse(
			incident.getId(),
			new AssetRefResponse(incident.getAssetId(), incident.getAssetName()),
			incident.getLoanId(),
			borrower,
			incident.getKind().name(),
			incident.getQuantity(),
			incident.getDescription(),
			List.of(),
			incident.getResolution().name(),
			incident.getResolutionNote(),
			new AssetPersonRef(incident.getReportedBy(), incident.getReportedByName()),
			incident.getReportedAt());
	}

	private static IncidentKind parseKind(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return IncidentKind.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static IncidentResolution parseResolution(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return IncidentResolution.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

}
