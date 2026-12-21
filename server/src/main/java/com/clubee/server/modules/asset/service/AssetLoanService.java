package com.clubee.server.modules.asset.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.dto.AssetPersonRef;
import com.clubee.server.modules.asset.dto.AssetRefResponse;
import com.clubee.server.modules.asset.dto.CreateLoanRequest;
import com.clubee.server.modules.asset.dto.LoanDecisionRequest;
import com.clubee.server.modules.asset.dto.ReturnIncidentInput;
import com.clubee.server.modules.asset.dto.ReturnLoanRequest;
import com.clubee.server.modules.asset.dto.ReturnedCountsDto;
import com.clubee.server.modules.asset.entity.Asset;
import com.clubee.server.modules.asset.entity.AssetHistory;
import com.clubee.server.modules.asset.entity.AssetHistoryKind;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import com.clubee.server.modules.asset.entity.IncidentKind;
import com.clubee.server.modules.asset.entity.IncidentResolution;
import com.clubee.server.modules.asset.repository.AssetHistoryRepository;
import com.clubee.server.modules.asset.repository.AssetLoanRepository;
import com.clubee.server.modules.asset.repository.AssetRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AssetLoanService {

	private static final int QUANTITY_MAX = 9_999;

	private static final int LOAN_MAX_DAYS = 90;

	private static final int REASON_MIN = 5;

	private static final int REASON_MAX = 500;

	private final AssetRepository assetRepository;

	private final AssetLoanRepository loanRepository;

	private final AssetHistoryRepository historyRepository;

	private final AssetIncidentService incidentService;

	private final AssetGuard guard;

	private final Clock clock;

	@Transactional
	public AssetLoanResponse requestLoan(UUID clubId, UUID assetId, UUID accountId, CreateLoanRequest request) {
		guard.requireRosterMember(clubId, accountId);
		Asset asset = assetRepository.findByIdAndClubId(assetId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
		guard.requireActiveMember(clubId, accountId, "error.asset.forbidden.borrow");

		LocalDate today = LocalDate.now(clock);
		Map<String, String> errors = new LinkedHashMap<>();
		Integer quantity = request.quantity();
		if (quantity == null || quantity < 1 || quantity > QUANTITY_MAX) {
			errors.put("quantity", "validation.asset.loan.quantity.min");
		}
		if (request.purpose().length() < REASON_MIN || request.purpose().length() > REASON_MAX) {
			errors.put("purpose", "validation.asset.loan.purpose.size");
		}
		LocalDate borrowOn = request.borrowOn();
		if (borrowOn == null || borrowOn.isBefore(today)) {
			errors.put("borrowOn", "validation.asset.loan.borrowOn.invalid");
		}
		LocalDate dueOn = request.dueOn();
		if (dueOn == null
				|| (borrowOn != null && (dueOn.isBefore(borrowOn) || dueOn.isAfter(borrowOn.plusDays(LOAN_MAX_DAYS))))) {
			errors.put("dueOn", "validation.asset.loan.dueOn.invalid");
		}

		int available = Math.max(0, asset.getGoodQty() - loanRepository.sumOnLoanByAssetId(asset.getId()));
		if (!errors.containsKey("quantity") && quantity > available) {
			throw notEnoughAvailable(available);
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.asset.loan.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}

		String borrowerName = guard.fullNameOf(accountId);
		Instant now = Instant.now(clock);
		AssetLoan saved = loanRepository.save(AssetLoan.request(
			clubId, asset.getId(), asset.getName(), accountId, borrowerName,
			quantity, request.purpose(), borrowOn, dueOn, now));
		boolean manages = guard.managesAssets(clubId, accountId);
		return toResponse(saved, Map.of(), manages, today);
	}

	@Transactional(readOnly = true)
	public PageResponse<AssetLoanResponse> list(
			UUID clubId,
			UUID accountId,
			boolean mineOnly,
			String statusParam,
			boolean overdueOnly,
			UUID assetId,
			int page,
			int size) {
		guard.requireRosterMember(clubId, accountId);
		boolean manages = guard.managesAssets(clubId, accountId);
		UUID borrowerFilter = (mineOnly || !manages) ? accountId : null;
		AssetLoanStatus status = parseStatus(statusParam);
		LocalDate today = LocalDate.now(clock);

		List<AssetLoan> filtered = loanRepository.findFiltered(clubId, borrowerFilter, status, assetId).stream()
			.filter(loan -> !overdueOnly || loan.isOverdue(today))
			.sorted(Comparator
				.comparingInt((AssetLoan loan) -> sortRank(loan, today))
				.thenComparing(AssetLoan::getRequestedAt, Comparator.reverseOrder())
				.thenComparing(AssetLoan::getId))
			.toList();

		int safePage = Math.max(0, page);
		int safeSize = Math.clamp(size, 1, 100);
		int totalElements = filtered.size();
		int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
		int from = Math.min(safePage * safeSize, totalElements);
		int to = Math.min(from + safeSize, totalElements);
		List<AssetLoan> slice = filtered.subList(from, to);

		Map<UUID, AssetPersonRef> actors = loadActors(slice);
		List<AssetLoanResponse> content = slice.stream()
			.map(loan -> toResponse(loan, actors, manages, today))
			.toList();
		return new PageResponse<>(content, safePage, safeSize, totalElements, totalPages);
	}

	@Transactional(readOnly = true)
	public AssetLoanResponse get(UUID clubId, UUID loanId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		boolean manages = guard.managesAssets(clubId, accountId);
		AssetLoan loan = loanRepository.findByIdAndClubId(loanId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.LOAN_NOT_FOUND));
		if (!manages && !loan.getBorrowerId().equals(accountId)) {
			throw new BusinessException(ErrorCode.LOAN_NOT_FOUND);
		}
		LocalDate today = LocalDate.now(clock);
		return toResponse(loan, loadActors(List.of(loan)), manages, today);
	}

	@Transactional
	public AssetLoanResponse approve(UUID clubId, UUID loanId, UUID accountId, LoanDecisionRequest request) {
		AssetLoan loan = requireManagedLoan(clubId, loanId, accountId, request.version());
		if (loan.getStatus() != AssetLoanStatus.PENDING) {
			throw new BusinessException(ErrorCode.LOAN_NOT_PENDING);
		}
		if (!guard.isActiveMember(clubId, loan.getBorrowerId())) {
			throw new BusinessException(ErrorCode.BORROWER_NOT_MEMBER);
		}
		Asset asset = assetRepository.findByIdAndClubIdForUpdate(loan.getAssetId(), clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
		int available = Math.max(0, asset.getGoodQty() - loanRepository.sumOnLoanByAssetId(asset.getId()));
		if (loan.getQuantity() > available) {
			throw notEnoughAvailable(available);
		}

		Instant now = Instant.now(clock);
		loan.approve(accountId, now);
		loan = loanRepository.save(loan);

		String actorName = guard.fullNameOf(accountId);
		historyRepository.save(AssetHistory.record(
			asset.getId(), clubId, accountId, actorName,
			AssetHistoryKind.LOAN_OUT,
			"Cho " + loan.getBorrowerName() + " mượn " + loan.getQuantity() + " chiếc",
			null,
			now));

		return toResponse(loan, loadActors(List.of(loan)), true, LocalDate.now(clock));
	}

	@Transactional
	public AssetLoanResponse reject(UUID clubId, UUID loanId, UUID accountId, LoanDecisionRequest request) {
		AssetLoan loan = requireManagedLoan(clubId, loanId, accountId, request.version());
		if (loan.getStatus() != AssetLoanStatus.PENDING) {
			throw new BusinessException(ErrorCode.LOAN_NOT_PENDING);
		}
		if (request.reason().length() < REASON_MIN || request.reason().length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.asset.loan.reasonInvalid")
				.withFieldError("reason", "validation.asset.reason.size");
		}

		loan.reject(accountId, Instant.now(clock), request.reason());
		loan = loanRepository.save(loan);
		return toResponse(loan, loadActors(List.of(loan)), true, LocalDate.now(clock));
	}

	@Transactional
	public AssetLoanResponse receiveReturn(UUID clubId, UUID loanId, UUID accountId, ReturnLoanRequest request) {
		AssetLoan loan = requireManagedLoan(clubId, loanId, accountId, request.version());
		if (loan.getStatus() != AssetLoanStatus.ON_LOAN) {
			throw new BusinessException(ErrorCode.LOAN_NOT_ON_LOAN);
		}
		Integer good = request.good();
		Integer damaged = request.damaged();
		Integer lost = request.lost();
		if (!isValidCount(good) || !isValidCount(damaged) || !isValidCount(lost)
				|| (good + damaged + lost) != loan.getQuantity()) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.asset.loan.returnMismatch")
				.withFieldError("good", "validation.asset.return.totalMismatch");
		}
		int broken = damaged + lost;
		String note = request.note();
		if (note.length() > REASON_MAX || (broken > 0 && note.length() < REASON_MIN)) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.asset.loan.returnNoteMissing")
				.withFieldError("note", "validation.asset.return.note.size");
		}

		IncidentResolution resolution = null;
		String resolutionNote = null;
		List<UUID> photoIds = List.of();
		if (broken > 0) {
			ReturnIncidentInput incident = request.incident();
			Map<String, String> incidentErrors = new LinkedHashMap<>();
			if (incident == null) {
				incidentErrors.put("incident.resolution", "validation.asset.incident.resolution.required");
			}
			else {
				resolution = incidentService.validateIncidentExtras(
					clubId, accountId, incident.resolution(), incident.resolutionNote(), incident.photoIds(), "incident.", incidentErrors);
				resolutionNote = incident.resolutionNote() == null || incident.resolutionNote().isEmpty()
					? null
					: incident.resolutionNote();
				photoIds = incident.photoIds() == null ? List.of() : incident.photoIds();
			}
			if (!incidentErrors.isEmpty()) {
				BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.asset.incident.validation");
				incidentErrors.forEach(ex::withFieldError);
				throw ex;
			}
		}

		Asset asset = assetRepository.findByIdAndClubIdForUpdate(loan.getAssetId(), clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
		Instant now = Instant.now(clock);
		String normalizedNote = note.isEmpty() ? null : note;
		loan.markReturned(accountId, now, good, damaged, lost, normalizedNote);
		loan = loanRepository.save(loan);

		if (broken > 0) {
			asset.recordDamageOrLoss(damaged, lost);
			assetRepository.save(asset);
		}

		String actorName = guard.fullNameOf(accountId);
		List<String> parts = new ArrayList<>();
		parts.add("Tốt " + good);
		if (damaged > 0) {
			parts.add("Hỏng " + damaged);
		}
		if (lost > 0) {
			parts.add("Mất " + lost);
		}
		historyRepository.save(AssetHistory.record(
			asset.getId(), clubId, accountId, actorName,
			AssetHistoryKind.RETURN,
			loan.getBorrowerName() + " trả " + loan.getQuantity() + " chiếc: " + String.join(", ", parts),
			normalizedNote,
			now));

		boolean photosAttached = false;
		if (damaged > 0) {
			incidentService.recordIncident(
				asset, loan, IncidentKind.DAMAGED, damaged, note, resolution, resolutionNote,
				photoIds, null, accountId, actorName, now);
			photosAttached = true;
		}
		if (lost > 0) {
			incidentService.recordIncident(
				asset, loan, IncidentKind.LOST, lost, note, resolution, resolutionNote,
				photosAttached ? List.of() : photoIds, null, accountId, actorName, now);
		}

		return toResponse(loan, loadActors(List.of(loan)), true, LocalDate.now(clock));
	}

	private AssetLoan requireManagedLoan(UUID clubId, UUID loanId, UUID accountId, Long version) {
		guard.requireRosterMember(clubId, accountId);
		AssetLoan loan = loanRepository.findByIdAndClubId(loanId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.LOAN_NOT_FOUND));
		guard.requireAssetManager(clubId, accountId);
		AssetGuard.requireVersion(version, loan.getVersion(), "error.asset.version.loan");
		return loan;
	}

	private Map<UUID, AssetPersonRef> loadActors(List<AssetLoan> loans) {
		Set<UUID> ids = new HashSet<>();
		for (AssetLoan loan : loans) {
			if (loan.getDecidedBy() != null) {
				ids.add(loan.getDecidedBy());
			}
			if (loan.getReturnedBy() != null) {
				ids.add(loan.getReturnedBy());
			}
		}
		return guard.personRefsOf(ids);
	}

	private static AssetLoanResponse toResponse(
			AssetLoan loan,
			Map<UUID, AssetPersonRef> actors,
			boolean manages,
			LocalDate today) {
		List<String> actions = List.of();
		if (manages) {
			if (loan.getStatus() == AssetLoanStatus.PENDING) {
				actions = List.of("APPROVE", "REJECT");
			}
			else if (loan.getStatus() == AssetLoanStatus.ON_LOAN) {
				actions = List.of("RECEIVE_RETURN");
			}
		}
		ReturnedCountsDto returned = loan.getReturnedGood() == null
			? null
			: new ReturnedCountsDto(loan.getReturnedGood(), loan.getReturnedDamaged(), loan.getReturnedLost());
		return new AssetLoanResponse(
			loan.getId(),
			new AssetRefResponse(loan.getAssetId(), loan.getAssetName()),
			new AssetPersonRef(loan.getBorrowerId(), loan.getBorrowerName()),
			loan.getQuantity(),
			loan.getPurpose(),
			loan.getBorrowOn(),
			loan.getDueOn(),
			loan.getStatus().name(),
			loan.isOverdue(today),
			loan.getRequestedAt(),
			loan.getDecidedBy() == null ? null : actors.get(loan.getDecidedBy()),
			loan.getDecidedAt(),
			loan.getRejectReason(),
			loan.getReturnedAt(),
			loan.getReturnedBy() == null ? null : actors.get(loan.getReturnedBy()),
			returned,
			loan.getReturnNote(),
			actions,
			loan.getVersion());
	}

	private static int sortRank(AssetLoan loan, LocalDate today) {
		if (loan.getStatus() == AssetLoanStatus.PENDING) {
			return 0;
		}
		if (loan.isOverdue(today)) {
			return 1;
		}
		return loan.getStatus() == AssetLoanStatus.ON_LOAN ? 2 : 3;
	}

	private static AssetLoanStatus parseStatus(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			return AssetLoanStatus.valueOf(raw.strip());
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static boolean isValidCount(Integer value) {
		return value != null && value >= 0 && value <= QUANTITY_MAX;
	}

	private static BusinessException notEnoughAvailable(int available) {
		if (available == 0) {
			return new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE).withDetail("error.asset.notEnoughZero");
		}
		return new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE, available);
	}

}
