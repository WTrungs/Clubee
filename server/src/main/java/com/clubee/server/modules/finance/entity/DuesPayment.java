package com.clubee.server.modules.finance.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "dues_payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DuesPayment extends BaseEntity {

	@Column(name = "item_id", nullable = false, updatable = false)
	private UUID itemId;

	@Column(nullable = false, updatable = false)
	private long amount;

	@Column(name = "paid_on", nullable = false, updatable = false)
	private LocalDate paidOn;

	@Column(name = "confirmed_by", nullable = false, updatable = false)
	private UUID confirmedBy;

	@Column(name = "confirmed_at", nullable = false, updatable = false)
	private Instant confirmedAt;

	@Column(name = "transaction_id", nullable = false, updatable = false)
	private UUID transactionId;

	public static DuesPayment of(DuesItem item, long amount, LocalDate paidOn, UUID confirmedBy, Instant now,
		UUID transactionId) {
		DuesPayment payment = new DuesPayment();
		payment.itemId = item.getId();
		payment.amount = amount;
		payment.paidOn = paidOn;
		payment.confirmedBy = confirmedBy;
		payment.confirmedAt = now;
		payment.transactionId = transactionId;
		return payment;
	}

}
