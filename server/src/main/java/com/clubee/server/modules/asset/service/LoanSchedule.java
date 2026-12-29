package com.clubee.server.modules.asset.service;

import com.clubee.server.modules.asset.entity.AssetLoan;
import com.clubee.server.modules.asset.entity.AssetLoanStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

final class LoanSchedule {

	static final Comparator<AssetLoan> PRIORITY = Comparator
		.comparing((AssetLoan loan) -> loan.getProgramId() == null)
		.thenComparing(AssetLoan::getBorrowOn)
		.thenComparing(AssetLoan::getRequestedAt)
		.thenComparing(AssetLoan::getId);

	private final int good;

	private final List<AssetLoan> held;

	private final List<AssetLoan> pending;

	private final LocalDate today;

	LoanSchedule(int good, Collection<AssetLoan> loans, LocalDate today) {
		this.good = good;
		this.held = loans.stream().filter(loan -> loan.getStatus() == AssetLoanStatus.ON_LOAN).toList();
		this.pending = loans.stream()
			.filter(loan -> loan.getStatus() == AssetLoanStatus.PENDING)
			.sorted(PRIORITY)
			.toList();
		this.today = today;
	}

	int onLoan() {
		return quantityOf(held.stream().filter(loan -> !loan.getBorrowOn().isAfter(today)));
	}

	int available() {
		return availableBetween(today, today);
	}

	int availableBetween(LocalDate from, LocalDate to) {
		return freeBetween(held, from, to);
	}

	int committed() {
		LocalDate last = held.stream()
			.map(AssetLoan::getDueOn)
			.filter(day -> day.isAfter(today))
			.max(Comparator.naturalOrder())
			.orElse(today);
		return peakUsage(held, today, last);
	}

	int incidentRoom() {
		return Math.max(0, good - committed());
	}

	Map<UUID, PendingPlan> pendingPlans() {
		return plan(held, pending);
	}

	List<AssetLoan> approvalConflicts(AssetLoan target) {
		Map<UUID, PendingPlan> before = pendingPlans();
		PendingPlan own = before.get(target.getId());
		if (own == null) {
			return List.of();
		}
		List<AssetLoan> others = pending.stream().filter(loan -> !loan.getId().equals(target.getId())).toList();
		Map<UUID, PendingPlan> after = plan(Stream.concat(held.stream(), Stream.of(target)).toList(), others);
		return others.stream()
			.filter(loan -> before.get(loan.getId()).rank() < own.rank())
			.filter(loan -> before.get(loan.getId()).enough() && !after.get(loan.getId()).enough())
			.toList();
	}

	private Map<UUID, PendingPlan> plan(List<AssetLoan> holding, List<AssetLoan> queue) {
		List<AssetLoan> taken = new ArrayList<>(holding);
		Map<UUID, PendingPlan> plans = new HashMap<>();
		for (AssetLoan loan : queue) {
			LocalDate from = loan.getBorrowOn();
			LocalDate to = loan.getDueOn();
			boolean enough = loan.getQuantity() <= freeBetween(taken, from, to);
			List<AssetLoan> blockers = enough
				? List.of()
				: taken.stream().filter(other -> overlaps(other, from, to)).toList();
			plans.put(loan.getId(), new PendingPlan(plans.size() + 1, queue.size(), enough, blockers));
			if (enough) {
				taken.add(loan);
			}
		}
		return plans;
	}

	private int freeBetween(List<AssetLoan> loans, LocalDate from, LocalDate to) {
		return Math.max(0, good - peakUsage(loans, from, to));
	}

	private int peakUsage(List<AssetLoan> loans, LocalDate from, LocalDate to) {
		Stream<LocalDate> laterStarts = loans.stream()
			.map(AssetLoan::getBorrowOn)
			.filter(day -> day.isAfter(from) && !day.isAfter(to));
		return Stream.concat(Stream.of(from), laterStarts)
			.distinct()
			.mapToInt(day -> quantityOf(loans.stream().filter(loan -> overlaps(loan, day, day))))
			.max()
			.orElse(0);
	}

	private boolean overlaps(AssetLoan loan, LocalDate from, LocalDate to) {
		boolean keptPastDue = loan.getDueOn().isBefore(today);
		return !loan.getBorrowOn().isAfter(to) && (keptPastDue || !loan.getDueOn().isBefore(from));
	}

	private static int quantityOf(Stream<AssetLoan> loans) {
		return loans.mapToInt(AssetLoan::getQuantity).sum();
	}

	record PendingPlan(int rank, int total, boolean enough, List<AssetLoan> blockers) {
	}

}
