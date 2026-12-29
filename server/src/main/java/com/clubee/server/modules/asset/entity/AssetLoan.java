package com.clubee.server.modules.asset.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "asset_loan")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AssetLoan extends BaseEntity {

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "asset_id", nullable = false, updatable = false)
	private UUID assetId;

	@Column(name = "asset_name", nullable = false, updatable = false, length = 120)
	private String assetName;

	@Column(name = "borrower_id", nullable = false, updatable = false)
	private UUID borrowerId;

	@Column(name = "borrower_name", nullable = false, updatable = false, length = 100)
	private String borrowerName;

	@Column(name = "borrower_department", updatable = false, length = 100)
	private String borrowerDepartment;

	@Column(name = "quantity", nullable = false, updatable = false)
	private int quantity;

	@Column(name = "purpose", nullable = false, updatable = false, length = 500)
	private String purpose;

	@Column(name = "borrow_on", nullable = false, updatable = false)
	private LocalDate borrowOn;

	@Column(name = "due_on", nullable = false, updatable = false)
	private LocalDate dueOn;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private AssetLoanStatus status;

	@Column(name = "requested_at", nullable = false, updatable = false)
	private Instant requestedAt;

	@Column(name = "decided_by")
	private UUID decidedBy;

	@Column(name = "decided_at")
	private Instant decidedAt;

	@Column(name = "reject_reason", length = 500)
	private String rejectReason;

	@Column(name = "returned_at")
	private Instant returnedAt;

	@Column(name = "returned_by")
	private UUID returnedBy;

	@Column(name = "returned_good")
	private Integer returnedGood;

	@Column(name = "returned_damaged")
	private Integer returnedDamaged;

	@Column(name = "returned_lost")
	private Integer returnedLost;

	@Column(name = "return_note", length = 500)
	private String returnNote;

	@Enumerated(EnumType.STRING)
	@Column(name = "program_type", updatable = false, length = 20)
	private LoanProgramType programType;

	@Column(name = "program_id", updatable = false)
	private UUID programId;

	@Column(name = "program_name", updatable = false, length = 200)
	private String programName;

	@Column(name = "withdrawn_at")
	private Instant withdrawnAt;

	@Column(name = "overdue_notified_at")
	private Instant overdueNotifiedAt;

	public static AssetLoan request(
			UUID clubId,
			UUID assetId,
			String assetName,
			UUID borrowerId,
			String borrowerName,
			int quantity,
			String purpose,
			LocalDate borrowOn,
			LocalDate dueOn,
			Instant requestedAt) {
		AssetLoan loan = new AssetLoan();
		loan.clubId = clubId;
		loan.assetId = assetId;
		loan.assetName = assetName;
		loan.borrowerId = borrowerId;
		loan.borrowerName = borrowerName;
		loan.quantity = quantity;
		loan.purpose = purpose;
		loan.borrowOn = borrowOn;
		loan.dueOn = dueOn;
		loan.status = AssetLoanStatus.PENDING;
		loan.requestedAt = requestedAt;
		return loan;
	}

	public AssetLoan fromDepartment(String departmentName) {
		this.borrowerDepartment = departmentName;
		return this;
	}

	public AssetLoan forProgram(LoanProgramType type, UUID id, String name) {
		this.programType = type;
		this.programId = id;
		this.programName = name;
		return this;
	}

	public void approve(UUID actorId, Instant at) {
		this.status = AssetLoanStatus.ON_LOAN;
		this.decidedBy = actorId;
		this.decidedAt = at;
	}

	public void reject(UUID actorId, Instant at, String reason) {
		this.status = AssetLoanStatus.REJECTED;
		this.decidedBy = actorId;
		this.decidedAt = at;
		this.rejectReason = reason;
	}

	public void markReturned(UUID actorId, Instant at, int good, int damaged, int lost, String note) {
		this.status = AssetLoanStatus.RETURNED;
		this.returnedBy = actorId;
		this.returnedAt = at;
		this.returnedGood = good;
		this.returnedDamaged = damaged;
		this.returnedLost = lost;
		this.returnNote = note;
	}

	public void withdraw(Instant at) {
		this.status = AssetLoanStatus.WITHDRAWN;
		this.withdrawnAt = at;
	}

	public boolean isOverdue(LocalDate today) {
		return status == AssetLoanStatus.ON_LOAN && dueOn.isBefore(today);
	}

	public boolean isAwaitingPickup(LocalDate today) {
		return status == AssetLoanStatus.ON_LOAN && borrowOn.isAfter(today);
	}

}
