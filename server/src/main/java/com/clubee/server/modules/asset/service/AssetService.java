package com.clubee.server.modules.asset.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.asset.dto.AssetDetailResponse;
import com.clubee.server.modules.asset.dto.AssetHistoryEntryResponse;
import com.clubee.server.modules.asset.dto.AssetPersonRef;
import com.clubee.server.modules.asset.dto.AssetQuantitiesDto;
import com.clubee.server.modules.asset.dto.AssetSummaryResponse;
import com.clubee.server.modules.asset.dto.CreateAssetRequest;
import com.clubee.server.modules.asset.dto.UpdateAssetRequest;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetCategory;
import com.clubee.server.modules.asset.entity.AssetHistory;
import com.clubee.server.modules.asset.entity.AssetHistoryKind;
import com.clubee.server.modules.asset.entity.AssetSearchText;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AssetService {

	private static final int NAME_MIN = 2;

	private static final int NAME_MAX = 120;

	private static final int LOCATION_MAX = 120;

	private static final int NOTE_MAX = 500;

	private static final int QUANTITY_MAX = 9_999;

	private static final long VALUE_MAX = 1_000_000_000L;

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private final AssetRepository assetRepository;

	private final AssetHistoryRepository historyRepository;

	private final LoanSchedules schedules;

	private final AssetGuard guard;

	private final Clock clock;

	@Transactional(readOnly = true)
	public PageResponse<AssetSummaryResponse> list(
			UUID clubId,
			UUID accountId,
			String categoryParam,
			String keyword,
			int page,
			int size) {
		guard.requireRosterMember(clubId, accountId);
		AssetCategory category = parseCategory(categoryParam);
		String normalized = AssetSearchText.normalize(keyword);
		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		Page<Asset> result = assetRepository.search(clubId, category, normalized, PageRequest.of(safePage, safeSize));

		Map<UUID, LoanSchedule> scheduleByAsset = schedules.ofAll(result.getContent());
		Set<UUID> custodianIds = new HashSet<>();
		for (Asset asset : result.getContent()) {
			if (asset.getCustodianId() != null) {
				custodianIds.add(asset.getCustodianId());
			}
		}
		Map<UUID, AssetPersonRef> people = guard.personRefsOf(custodianIds);
		Set<Permission> rights = guard.rightsOf(clubId, accountId);
		boolean activeMember = guard.isActiveMember(clubId, accountId);

		Page<AssetSummaryResponse> mapped = result.map(asset -> {
			AssetPersonRef custodian = asset.getCustodianId() == null ? null : people.get(asset.getCustodianId());
			return toSummary(asset, scheduleByAsset.get(asset.getId()), custodian, rights, activeMember);
		});
		return PageResponse.from(mapped);
	}

	@Transactional(readOnly = true)
	public AssetDetailResponse get(UUID clubId, UUID assetId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Asset asset = assetRepository.findByIdAndClubId(assetId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
		return toDetail(asset, clubId, accountId);
	}

	@Transactional
	public AssetDetailResponse create(UUID clubId, UUID accountId, CreateAssetRequest request) {
		guard.requireRosterMember(clubId, accountId);
		guard.require(Permission.AST_01, clubId, accountId);
		ParsedAsset parsed = validateAsset(
			clubId,
			request.name(),
			request.category(),
			request.unitValue(),
			request.location(),
			request.custodianId(),
			request.note(),
			request.quantities());
		if (!parsed.fieldErrors().isEmpty()) {
			throw validationException(parsed.fieldErrors());
		}

		Asset asset = assetRepository.save(Asset.create(
			clubId,
			request.name(),
			parsed.category(),
			request.unitValue(),
			request.location(),
			request.custodianId(),
			request.note(),
			parsed.good(),
			parsed.damaged(),
			parsed.lost(),
			parsed.disposed(),
			accountId));

		Instant now = Instant.now(clock);
		String actorName = guard.fullNameOf(accountId);
		historyRepository.save(AssetHistory.record(
			asset.getId(),
			clubId,
			accountId,
			actorName,
			AssetHistoryKind.CREATED,
			"Nhập tài sản, " + asset.totalQuantity() + " chiếc",
			null,
			now));

		return toDetail(asset, clubId, accountId);
	}

	@Transactional
	public AssetDetailResponse update(UUID clubId, UUID assetId, UUID accountId, UpdateAssetRequest request) {
		guard.requireRosterMember(clubId, accountId);
		Asset asset = assetRepository.findByIdAndClubIdForUpdate(assetId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
		guard.require(Permission.AST_01, clubId, accountId);
		AssetGuard.requireVersion(request.version(), asset.getVersion(), "error.asset.version.asset");

		ParsedAsset parsed = validateAsset(
			clubId,
			request.name(),
			request.category(),
			request.unitValue(),
			request.location(),
			request.custodianId(),
			request.note(),
			request.quantities());

		int committed = schedules.of(asset).committed();
		if (parsed.fieldErrors().isEmpty() && parsed.good() < committed) {
			throw new BusinessException(ErrorCode.QUANTITY_BELOW_ON_LOAN, committed);
		}

		boolean quantitiesChanged = asset.getGoodQty() != parsed.good()
			|| asset.getDamagedQty() != parsed.damaged()
			|| asset.getLostQty() != parsed.lost()
			|| asset.getDisposedQty() != parsed.disposed();
		String changeNote = request.changeNote();
		Map<String, String> errors = new HashMap<>(parsed.fieldErrors());
		if (quantitiesChanged
				&& (changeNote == null || changeNote.length() < REASON_MIN || changeNote.length() > REASON_MAX)) {
			errors.put("changeNote", "validation.asset.changeNote.size");
		}
		if (!errors.isEmpty()) {
			throw validationException(errors);
		}

		Instant now = Instant.now(clock);
		String actorName = guard.fullNameOf(accountId);

		if (quantitiesChanged) {
			String summary = quantityChangeSummary(
				asset.getGoodQty(), asset.getDamagedQty(), asset.getLostQty(), asset.getDisposedQty(),
				parsed.good(), parsed.damaged(), parsed.lost(), parsed.disposed());
			historyRepository.save(AssetHistory.record(
				asset.getId(), clubId, accountId, actorName,
				AssetHistoryKind.CONDITION, summary, changeNote, now));
		}

		if (!Objects.equals(asset.getCustodianId(), request.custodianId())) {
			Set<UUID> ids = new HashSet<>();
			if (asset.getCustodianId() != null) {
				ids.add(asset.getCustodianId());
			}
			if (request.custodianId() != null) {
				ids.add(request.custodianId());
			}
			Map<UUID, AssetPersonRef> refs = guard.personRefsOf(ids);
			String fromLabel = custodianLabel(asset.getCustodianId(), refs);
			String toLabel = custodianLabel(request.custodianId(), refs);
			historyRepository.save(AssetHistory.record(
				asset.getId(), clubId, accountId, actorName,
				AssetHistoryKind.CUSTODIAN, "Người giữ: " + fromLabel + " → " + toLabel, null, now));
		}

		boolean edited = !Objects.equals(asset.getName(), request.name())
			|| asset.getCategory() != parsed.category()
			|| !Objects.equals(asset.getUnitValue(), request.unitValue())
			|| !Objects.equals(asset.getLocation(), request.location())
			|| !Objects.equals(asset.getNote(), request.note());
		if (edited) {
			historyRepository.save(AssetHistory.record(
				asset.getId(), clubId, accountId, actorName,
				AssetHistoryKind.EDITED, "Sửa thông tin tài sản", null, now));
		}

		asset.update(
			request.name(),
			parsed.category(),
			request.unitValue(),
			request.location(),
			request.custodianId(),
			request.note(),
			parsed.good(),
			parsed.damaged(),
			parsed.lost(),
			parsed.disposed());
		asset = assetRepository.save(asset);

		return toDetail(asset, clubId, accountId);
	}

	private AssetDetailResponse toDetail(Asset asset, UUID clubId, UUID accountId) {
		Set<Permission> rights = guard.rightsOf(clubId, accountId);
		boolean activeMember = guard.isActiveMember(clubId, accountId);
		AssetPersonRef custodian = asset.getCustodianId() == null
			? null
			: guard.personRefsOf(Set.of(asset.getCustodianId())).get(asset.getCustodianId());
		AssetSummaryResponse summary = toSummary(asset, schedules.of(asset), custodian, rights, activeMember);

		boolean manages = rights.contains(Permission.AST_01);
		Long unitValue = manages ? asset.getUnitValue() : null;
		Long totalValue = manages && asset.getUnitValue() != null
			? asset.getUnitValue() * asset.heldQuantity()
			: null;
		List<AssetHistoryEntryResponse> history = manages
			? historyRepository.findByAssetIdOrderByOccurredAtDescIdDesc(asset.getId()).stream()
				.map(entry -> new AssetHistoryEntryResponse(
					entry.getOccurredAt(),
					new AssetPersonRef(entry.getActorId(), entry.getActorName()),
					entry.getKind().name(),
					entry.getSummary(),
					entry.getNote()))
				.toList()
			: List.of();

		return new AssetDetailResponse(
			summary.id(),
			summary.name(),
			summary.category(),
			summary.quantities(),
			summary.total(),
			summary.onLoan(),
			summary.available(),
			summary.location(),
			summary.custodian(),
			summary.allowedActions(),
			unitValue,
			totalValue,
			asset.getNote(),
			asset.getCreatedAt(),
			asset.getUpdatedAt(),
			history,
			asset.getVersion());
	}

	private AssetSummaryResponse toSummary(
			Asset asset,
			LoanSchedule schedule,
			AssetPersonRef custodian,
			Set<Permission> rights,
			boolean activeMember) {
		List<String> actions = new ArrayList<>();
		if (rights.contains(Permission.AST_01)) {
			actions.add("EDIT");
		}
		if (activeMember && asset.getGoodQty() > 0) {
			actions.add("REQUEST_LOAN");
		}
		if (rights.contains(Permission.AST_04) && schedule.incidentRoom() > 0) {
			actions.add("RECORD_INCIDENT");
		}
		return new AssetSummaryResponse(
			asset.getId(),
			asset.getName(),
			asset.getCategory().name(),
			new AssetQuantitiesDto(asset.getGoodQty(), asset.getDamagedQty(), asset.getLostQty(), asset.getDisposedQty()),
			asset.totalQuantity(),
			schedule.onLoan(),
			schedule.available(),
			asset.getLocation(),
			custodian,
			List.copyOf(actions));
	}

	private ParsedAsset validateAsset(
			UUID clubId,
			String name,
			String categoryRaw,
			Long unitValue,
			String location,
			UUID custodianId,
			String note,
			AssetQuantitiesDto quantities) {
		Map<String, String> errors = new HashMap<>();
		if (name.length() < NAME_MIN || name.length() > NAME_MAX) {
			errors.put("name", "validation.asset.name.size");
		}
		AssetCategory category = parseCategory(categoryRaw);
		if (category == null) {
			errors.put("category", "validation.asset.category.required");
		}
		if (location.isEmpty() || location.length() > LOCATION_MAX) {
			errors.put("location", "validation.asset.location.size");
		}
		if (note.length() > NOTE_MAX) {
			errors.put("note", "validation.asset.note.size");
		}
		if (unitValue != null && (unitValue < 0 || unitValue > VALUE_MAX)) {
			errors.put("unitValue", "validation.asset.unitValue.range");
		}
		int good = validateCount(quantities == null ? null : quantities.good(), "quantities.good", errors);
		int damaged = validateCount(quantities == null ? null : quantities.damaged(), "quantities.damaged", errors);
		int lost = validateCount(quantities == null ? null : quantities.lost(), "quantities.lost", errors);
		int disposed = validateCount(quantities == null ? null : quantities.disposed(), "quantities.disposed", errors);
		if (custodianId != null && !guard.isActiveMember(clubId, custodianId)) {
			errors.put("custodianId", "validation.asset.custodian.invalid");
		}
		if (errors.isEmpty() && (good + damaged + lost + disposed) == 0) {
			errors.put("quantities.good", "validation.asset.quantity.totalPositive");
		}
		return new ParsedAsset(category, good, damaged, lost, disposed, errors);
	}

	private static int validateCount(Integer value, String field, Map<String, String> errors) {
		if (value == null || value < 0 || value > QUANTITY_MAX) {
			errors.put(field, "validation.asset.quantity.range");
			return 0;
		}
		return value;
	}

	private static AssetCategory parseCategory(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return AssetCategory.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static BusinessException validationException(Map<String, String> fieldErrors) {
		BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.asset.validation");
		fieldErrors.forEach(ex::withFieldError);
		return ex;
	}

	private static String custodianLabel(UUID custodianId, Map<UUID, AssetPersonRef> refs) {
		if (custodianId == null) {
			return "cất ở kho";
		}
		AssetPersonRef ref = refs.get(custodianId);
		return ref == null ? "" : ref.fullName();
	}

	private static String quantityChangeSummary(
			int oldGood, int oldDamaged, int oldLost, int oldDisposed,
			int newGood, int newDamaged, int newLost, int newDisposed) {
		List<String> parts = new ArrayList<>();
		if (oldGood != newGood) {
			parts.add("Tốt " + oldGood + " → " + newGood);
		}
		if (oldDamaged != newDamaged) {
			parts.add("Hỏng " + oldDamaged + " → " + newDamaged);
		}
		if (oldLost != newLost) {
			parts.add("Mất " + oldLost + " → " + newLost);
		}
		if (oldDisposed != newDisposed) {
			parts.add("Đã thanh lý " + oldDisposed + " → " + newDisposed);
		}
		return String.join(", ", parts);
	}

	private record ParsedAsset(
			AssetCategory category,
			int good,
			int damaged,
			int lost,
			int disposed,
			Map<String, String> fieldErrors) {
	}

}
