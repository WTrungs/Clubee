package com.clubee.server.modules.asset.service;

import com.clubee.server.modules.asset.dto.AssetLoanResponse;
import com.clubee.server.modules.asset.dto.AssetPersonRef;
import com.clubee.server.modules.asset.dto.AssetRefResponse;
import com.clubee.server.modules.asset.dto.LoanBlockerResponse;
import com.clubee.server.modules.asset.dto.LoanPriorityResponse;
import com.clubee.server.modules.asset.dto.LoanProgramResponse;
import com.clubee.server.modules.asset.dto.ReturnedCountsDto;
import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import com.clubee.server.modules.asset.repository.AssetIncidentRepository;
import com.clubee.server.modules.asset.repository.LoanIncidentCount;
import com.clubee.server.modules.asset.service.LoanSchedule.PendingPlan;
import com.clubee.server.modules.org.api.Permission;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AssetLoanViews {

	private final AssetIncidentRepository incidentRepository;

	private final LoanSchedules schedules;

	private final AssetGuard guard;

	private final Clock clock;

	AssetLoanResponse one(AssetLoan loan, UUID viewerId, Set<Permission> rights) {
		return all(List.of(loan), viewerId, rights).getFirst();
	}

	List<AssetLoanResponse> all(List<AssetLoan> loans, UUID viewerId, Set<Permission> rights) {
		LocalDate today = LocalDate.now(clock);
		Map<UUID, AssetPersonRef> actors = guard.personRefsOf(loans.stream()
			.flatMap(loan -> Stream.of(loan.getDecidedBy(), loan.getReturnedBy()))
			.filter(Objects::nonNull)
			.collect(Collectors.toSet()));
		Map<UUID, Long> incidentCounts = rights.contains(Permission.AST_04) ? incidentCountsOf(loans) : Map.of();
		Map<UUID, LoanSchedule> scheduleByAsset = rights.contains(Permission.AST_02) ? schedules.ofIds(pendingAssetIds(loans)) : Map.of();
		return loans.stream()
			.map(loan -> toResponse(loan, actors, incidentCounts.getOrDefault(loan.getId(), 0L),
				loan.getStatus() == AssetLoanStatus.PENDING ? scheduleByAsset.get(loan.getAssetId()) : null,
				actionsOf(loan, viewerId, rights), today))
			.toList();
	}

	private Map<UUID, Long> incidentCountsOf(List<AssetLoan> loans) {
		if (loans.isEmpty()) {
			return Map.of();
		}
		return incidentRepository.countByLoanIds(loans.stream().map(AssetLoan::getId).toList()).stream()
			.collect(Collectors.toMap(LoanIncidentCount::loanId, LoanIncidentCount::count));
	}

	private static Set<UUID> pendingAssetIds(List<AssetLoan> loans) {
		return loans.stream()
			.filter(loan -> loan.getStatus() == AssetLoanStatus.PENDING)
			.map(AssetLoan::getAssetId)
			.collect(Collectors.toSet());
	}

	private static List<String> actionsOf(AssetLoan loan, UUID viewerId, Set<Permission> rights) {
		List<String> actions = new ArrayList<>();
		if (loan.getStatus() == AssetLoanStatus.PENDING) {
			if (rights.contains(Permission.AST_02)) {
				actions.addAll(List.of("APPROVE", "REJECT"));
			}
			if (loan.getBorrowerId().equals(viewerId)) {
				actions.add("WITHDRAW");
			}
		}
		else if (loan.getStatus() == AssetLoanStatus.ON_LOAN && rights.contains(Permission.AST_03)) {
			actions.add("RECEIVE_RETURN");
		}
		return List.copyOf(actions);
	}

	private static AssetLoanResponse toResponse(
			AssetLoan loan,
			Map<UUID, AssetPersonRef> actors,
			long incidentCount,
			LoanSchedule schedule,
			List<String> actions,
			LocalDate today) {
		return new AssetLoanResponse(
			loan.getId(),
			new AssetRefResponse(loan.getAssetId(), loan.getAssetName()),
			borrowerOf(loan),
			loan.getBorrowerDepartment(),
			programOf(loan),
			loan.getQuantity(),
			loan.getPurpose(),
			loan.getBorrowOn(),
			loan.getDueOn(),
			loan.getStatus().name(),
			loan.isOverdue(today),
			loan.isAwaitingPickup(today),
			loan.getRequestedAt(),
			loan.getDecidedBy() == null ? null : actors.get(loan.getDecidedBy()),
			loan.getDecidedAt(),
			loan.getRejectReason(),
			loan.getReturnedAt(),
			loan.getReturnedBy() == null ? null : actors.get(loan.getReturnedBy()),
			returnedOf(loan),
			loan.getReturnNote(),
			loan.getWithdrawnAt(),
			schedule == null ? null : priorityOf(schedule.pendingPlans().get(loan.getId())),
			schedule == null ? List.of() : blockersOf(schedule.approvalConflicts(loan)),
			incidentCount,
			actions.contains("APPROVE"),
			actions,
			loan.getVersion());
	}

	private static LoanPriorityResponse priorityOf(PendingPlan plan) {
		return plan == null
			? null
			: new LoanPriorityResponse(plan.rank(), plan.total(), plan.enough(), blockersOf(plan.blockers()));
	}

	private static List<LoanBlockerResponse> blockersOf(List<AssetLoan> loans) {
		return loans.stream()
			.map(loan -> new LoanBlockerResponse(loan.getId(), borrowerOf(loan), loan.getQuantity(),
				loan.getBorrowOn(), loan.getDueOn(), loan.getStatus().name(), programOf(loan)))
			.toList();
	}

	private static AssetPersonRef borrowerOf(AssetLoan loan) {
		return new AssetPersonRef(loan.getBorrowerId(), loan.getBorrowerName());
	}

	private static LoanProgramResponse programOf(AssetLoan loan) {
		return loan.getProgramId() == null
			? null
			: new LoanProgramResponse(loan.getProgramType(), loan.getProgramId(), loan.getProgramName());
	}

	private static ReturnedCountsDto returnedOf(AssetLoan loan) {
		return loan.getReturnedGood() == null
			? null
			: new ReturnedCountsDto(loan.getReturnedGood(), loan.getReturnedDamaged(), loan.getReturnedLost());
	}

}
