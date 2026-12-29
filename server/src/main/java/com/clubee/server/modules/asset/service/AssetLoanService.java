package com.clubee.server.modules.asset.service;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.clubee.server.common.response.PageResponse;
import com.clubee.server.common.response.Pages;
import com.clubee.server.common.security.ClubMutationLock;
import com.clubee.server.common.text.DateText;
import com.clubee.server.modules.asset.dto.ApproveLoanRequest;
import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.dto.CreateLoanRequest;
import com.clubee.server.modules.asset.dto.LoanDecisionRequest;
import com.clubee.server.modules.asset.dto.LoanProgramOptionResponse;
import com.clubee.server.modules.asset.dto.ReturnIncidentInput;
import com.clubee.server.modules.asset.dto.ReturnLoanRequest;
import com.clubee.server.modules.asset.dto.WithdrawLoanRequest;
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
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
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

	private static final int PAGE_SIZE = 20;

	private final AssetRepository assetRepository;

	private final AssetLoanRepository loanRepository;

	private final AssetHistoryRepository historyRepository;

	private final AssetIncidentService incidentService;

	private final LoanPrograms programs;

	private final LoanSchedules schedules;

	private final AssetLoanViews views;

	private final AssetGuard guard;

	private final AssetNotices notices;

	private final ClubMutationLock locks;

	private final Clock clock;

	@Transactional
	public AssetLoanResponse requestLoan(UUID clubId, UUID assetId, UUID accountId, CreateLoanRequest request) {
		locks.acquire(clubId);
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
		Optional<LoanProgramOptionResponse> program = programs
			.find(clubId, request.programType(), request.programId());
		if (program.isEmpty() && !request.programId().isEmpty()) {
			errors.put("programId", "validation.asset.loan.programId.unavailable");
		}
		if (!errors.isEmpty()) {
			BusinessException ex = new BusinessException(ErrorCode.VALIDATION).withDetail("error.asset.loan.validation");
			errors.forEach(ex::withFieldError);
			throw ex;
		}
		if (quantity > asset.getGoodQty()) {
			throw notEnoughGood(asset.getGoodQty());
		}
		int available = schedules.of(asset).availableBetween(borrowOn, dueOn);
		if (quantity > available) {
			throw notEnoughInRange(available, borrowOn, dueOn);
		}

		String borrowerName = guard.fullNameOf(accountId);
		Instant now = Instant.now(clock);
		AssetLoan loan = AssetLoan.request(
			clubId, asset.getId(), asset.getName(), accountId, borrowerName,
			quantity, request.purpose(), borrowOn, dueOn, now)
			.fromDepartment(guard.departmentNamesOf(clubId, Set.of(accountId)).get(accountId));
		program.ifPresent(option -> loan.forProgram(option.type(), option.id(), option.name()));
		AssetLoan saved = loanRepository.saveAndFlush(loan);
		notices.requested(saved);
		return views.one(saved, accountId, guard.rightsOf(clubId, accountId));
	}

	@Transactional(readOnly = true)
	public PageResponse<AssetLoanResponse> list(
			UUID clubId,
			UUID accountId,
			boolean mineOnly,
			String statusParam,
			boolean overdueOnly,
			UUID assetId,
			String kind,
			int page,
			int size) {
		guard.requireRosterMember(clubId, accountId);
		Set<Permission> rights = guard.rightsOf(clubId, accountId);
		UUID borrowerFilter = mineOnly || !rights.contains(Permission.AST_05) ? accountId : null;
		AssetLoanStatus status = parseStatus(statusParam);
		LocalDate today = LocalDate.now(clock);

		List<AssetLoan> filtered = loanRepository.findFiltered(clubId, borrowerFilter, status, assetId).stream()
			.filter(loan -> !overdueOnly || loan.isOverdue(today))
			.filter(loan -> isOfKind(loan, kind))
			.sorted(listOrder(today))
			.toList();
		PageResponse<AssetLoan> slice = Pages.slice(filtered, page, size, PAGE_SIZE, Function.identity());
		return new PageResponse<>(views.all(slice.content(), accountId, rights), slice.page(), slice.size(),
			slice.totalElements(), slice.totalPages());
	}

	@Transactional(readOnly = true)
	public AssetLoanResponse get(UUID clubId, UUID loanId, UUID accountId) {
		guard.requireRosterMember(clubId, accountId);
		Set<Permission> rights = guard.rightsOf(clubId, accountId);
		AssetLoan loan = loanRepository.findByIdAndClubId(loanId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.LOAN_NOT_FOUND));
		if (!rights.contains(Permission.AST_05) && !loan.getBorrowerId().equals(accountId)) {
			throw new BusinessException(ErrorCode.LOAN_NOT_FOUND);
		}
		return views.one(loan, accountId, rights);
	}

	@Transactional
	public AssetLoanResponse approve(UUID clubId, UUID loanId, UUID accountId, ApproveLoanRequest request) {
		locks.acquire(clubId);
		AssetLoan loan = requireManagedLoan(Permission.AST_02, clubId, loanId, accountId, request.version());
		requirePending(loan);
		if (!guard.isActiveMember(clubId, loan.getBorrowerId())) {
			throw new BusinessException(ErrorCode.BORROWER_NOT_MEMBER);
		}
		Asset asset = assetRepository.findByIdAndClubIdForUpdate(loan.getAssetId(), clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.ASSET_NOT_FOUND));
		LoanSchedule schedule = schedules.of(asset);
		int available = schedule.availableBetween(loan.getBorrowOn(), loan.getDueOn());
		if (loan.getQuantity() > available) {
			throw notEnoughInRange(available, loan.getBorrowOn(), loan.getDueOn());
		}
		List<AssetLoan> conflicts = schedule.approvalConflicts(loan);
		if (!conflicts.isEmpty() && !request.acknowledgeConflicts()) {
			throw new BusinessException(ErrorCode.PRIORITY_CONFLICT,
				conflicts.stream().map(AssetLoan::getBorrowerName).collect(Collectors.joining(", ")));
		}

		Instant now = Instant.now(clock);
		loan.approve(accountId, now);
		loan = loanRepository.saveAndFlush(loan);

		String actorName = guard.fullNameOf(accountId);
		historyRepository.save(AssetHistory.record(
			asset.getId(), clubId, accountId, actorName,
			AssetHistoryKind.LOAN_OUT,
			loanOutSummary(loan, LocalDate.now(clock)),
			null,
			now));
		notices.approved(loan, LocalDate.now(clock));

		return views.one(loan, accountId, guard.rightsOf(clubId, accountId));
	}

	@Transactional
	public AssetLoanResponse withdraw(UUID clubId, UUID loanId, UUID accountId, WithdrawLoanRequest request) {
		locks.acquire(clubId);
		guard.requireRosterMember(clubId, accountId);
		AssetLoan loan = loanRepository.findByIdAndClubId(loanId, clubId)
			.filter(found -> found.getBorrowerId().equals(accountId))
			.orElseThrow(() -> new BusinessException(ErrorCode.LOAN_NOT_FOUND));
		AssetGuard.requireVersion(request.version(), loan.getVersion(), "error.asset.version.loan");
		requirePending(loan);
		loan.withdraw(Instant.now(clock));
		return views.one(loanRepository.saveAndFlush(loan), accountId, guard.rightsOf(clubId, accountId));
	}

	@Transactional
	public AssetLoanResponse reject(UUID clubId, UUID loanId, UUID accountId, LoanDecisionRequest request) {
		locks.acquire(clubId);
		AssetLoan loan = requireManagedLoan(Permission.AST_02, clubId, loanId, accountId, request.version());
		requirePending(loan);
		if (request.reason().length() < REASON_MIN || request.reason().length() > REASON_MAX) {
			throw new BusinessException(ErrorCode.VALIDATION)
				.withDetail("error.asset.loan.reasonInvalid")
				.withFieldError("reason", "validation.asset.reason.size");
		}

		loan.reject(accountId, Instant.now(clock), request.reason());
		loan = loanRepository.saveAndFlush(loan);
		notices.rejected(loan);
		return views.one(loan, accountId, guard.rightsOf(clubId, accountId));
	}

	@Transactional
	public AssetLoanResponse receiveReturn(UUID clubId, UUID loanId, UUID accountId, ReturnLoanRequest request) {
		AssetLoan loan = requireManagedLoan(Permission.AST_03, clubId, loanId, accountId, request.version());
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
		loan = loanRepository.saveAndFlush(loan);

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
		notices.returned(loan);

		return views.one(loan, accountId, guard.rightsOf(clubId, accountId));
	}

	private AssetLoan requireManagedLoan(Permission permission, UUID clubId, UUID loanId, UUID accountId, Long version) {
		guard.requireRosterMember(clubId, accountId);
		AssetLoan loan = loanRepository.findByIdAndClubId(loanId, clubId)
			.orElseThrow(() -> new BusinessException(ErrorCode.LOAN_NOT_FOUND));
		guard.require(permission, clubId, accountId);
		AssetGuard.requireVersion(version, loan.getVersion(), "error.asset.version.loan");
		return loan;
	}

	private static void requirePending(AssetLoan loan) {
		if (loan.getStatus() != AssetLoanStatus.PENDING) {
			throw new BusinessException(ErrorCode.LOAN_NOT_PENDING);
		}
	}

	private static String loanOutSummary(AssetLoan loan, LocalDate today) {
		String what = loan.getBorrowerName() + " mượn " + loan.getQuantity() + " chiếc";
		return loan.isAwaitingPickup(today)
			? "Duyệt cho " + what + " từ " + DateText.date(loan.getBorrowOn())
			: "Cho " + what;
	}

	private static boolean isOfKind(AssetLoan loan, String kind) {
		boolean forProgram = loan.getProgramId() != null;
		return switch (kind == null ? "" : kind) {
			case "PROGRAM" -> forProgram;
			case "PERSONAL" -> !forProgram;
			default -> true;
		};
	}

	private static Comparator<AssetLoan> listOrder(LocalDate today) {
		return Comparator
			.comparingInt((AssetLoan loan) -> sortRank(loan, today))
			.thenComparing((left, right) -> left.getStatus() == AssetLoanStatus.PENDING
				? LoanSchedule.PRIORITY.compare(left, right)
				: right.getRequestedAt().compareTo(left.getRequestedAt()))
			.thenComparing(AssetLoan::getId);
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

	private static BusinessException notEnoughGood(int good) {
		BusinessException exception = new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE);
		return good == 0
			? exception.withDetail("error.asset.goodEmpty")
			: exception.withDetail("error.asset.goodShort", good);
	}

	private static BusinessException notEnoughInRange(int available, LocalDate from, LocalDate to) {
		BusinessException exception = new BusinessException(ErrorCode.NOT_ENOUGH_AVAILABLE);
		return available == 0
			? exception.withDetail("error.asset.rangeEmpty", DateText.date(from), DateText.date(to))
			: exception.withDetail("error.asset.rangeShort", DateText.date(from), DateText.date(to), available);
	}

}
