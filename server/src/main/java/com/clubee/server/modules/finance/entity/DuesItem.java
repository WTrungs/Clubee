package com.clubee.server.modules.finance.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "dues_item")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DuesItem extends BaseEntity {

	@Column(name = "campaign_id", nullable = false, updatable = false)
	private UUID campaignId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "membership_id", nullable = false, updatable = false)
	private UUID membershipId;

	@Column(name = "account_id", nullable = false, updatable = false)
	private UUID accountId;

	@Column(name = "member_name", nullable = false, updatable = false, length = 100)
	private String memberName;

	@Column(name = "department_name", updatable = false, length = 100)
	private String departmentName;

	@Column(name = "amount_due", nullable = false)
	private long amountDue;

	@Column(name = "paid_amount", nullable = false)
	private long paidAmount;

	@Enumerated(EnumType.STRING)
	@Column(name = "exemption_kind", length = 10)
	private DuesExemptionKind exemptionKind;

	@Column(name = "exemption_reason", length = 500)
	private String exemptionReason;

	@Column(name = "exemption_by")
	private UUID exemptionBy;

	@Column(name = "exemption_at")
	private Instant exemptionAt;

	@Column(name = "reminded_soon_at", insertable = false, updatable = false)
	private Instant remindedSoonAt;

	@Column(name = "reminded_overdue_at", insertable = false, updatable = false)
	private Instant remindedOverdueAt;

	public static DuesItem snapshot(DuesCampaign campaign, UUID membershipId, UUID accountId, String memberName,
		String departmentName) {
		DuesItem item = new DuesItem();
		item.campaignId = campaign.getId();
		item.clubId = campaign.getClubId();
		item.membershipId = membershipId;
		item.accountId = accountId;
		item.memberName = memberName;
		item.departmentName = departmentName;
		item.amountDue = campaign.getAmount();
		return item;
	}

	public DuesItemStatus status() {
		if (exemptionKind == DuesExemptionKind.EXEMPT) {
			return DuesItemStatus.EXEMPT;
		}
		if (paidAmount >= amountDue) {
			return DuesItemStatus.PAID;
		}
		return paidAmount > 0 ? DuesItemStatus.PARTIAL : DuesItemStatus.UNPAID;
	}

	public boolean settled() {
		DuesItemStatus status = status();
		return status == DuesItemStatus.PAID || status == DuesItemStatus.EXEMPT;
	}

	public long owed() {
		return Math.max(amountDue - paidAmount, 0);
	}

	public static long dueAfter(DuesExemptionKind kind, Long reducedAmount, long fullAmount) {
		if (kind == DuesExemptionKind.EXEMPT) {
			return 0;
		}
		if (kind == DuesExemptionKind.REDUCED && reducedAmount != null) {
			return reducedAmount;
		}
		return fullAmount;
	}

	public void exempt(DuesExemptionKind kind, Long reducedAmount, long fullAmount, String reason, UUID by,
		Instant now) {
		this.amountDue = dueAfter(kind, reducedAmount, fullAmount);
		this.exemptionKind = kind;
		this.exemptionReason = reason;
		this.exemptionBy = by;
		this.exemptionAt = now;
	}

	public void clearExemption(long fullAmount) {
		this.amountDue = fullAmount;
		this.exemptionKind = null;
		this.exemptionReason = null;
		this.exemptionBy = null;
		this.exemptionAt = null;
	}

	public void followCampaignAmount(long fullAmount) {
		if (exemptionKind == null) {
			this.amountDue = fullAmount;
		}
	}

	public void recordPayment(long amount) {
		this.paidAmount += amount;
	}

}
