package com.clubee.server.modules.finance.entity;

import com.clubee.server.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "fin_attachment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FinanceAttachment extends BaseEntity {

	@Column(name = "file_id", nullable = false, updatable = false)
	private UUID fileId;

	@Column(name = "club_id", nullable = false, updatable = false)
	private UUID clubId;

	@Column(name = "uploaded_by", nullable = false, updatable = false)
	private UUID uploadedBy;

	@Enumerated(EnumType.STRING)
	@Column(length = 20)
	private AttachmentPurpose purpose;

	@Column(name = "transaction_id")
	private UUID transactionId;

	@Column(name = "advance_line_id")
	private UUID advanceLineId;

	public static FinanceAttachment uploaded(UUID fileId, UUID clubId, UUID uploadedBy) {
		FinanceAttachment attachment = new FinanceAttachment();
		attachment.fileId = fileId;
		attachment.clubId = clubId;
		attachment.uploadedBy = uploadedBy;
		return attachment;
	}

	public boolean inUse() {
		return purpose != null;
	}

	public void attachToTransaction(UUID transactionId, AttachmentPurpose purpose) {
		this.transactionId = transactionId;
		this.purpose = purpose;
	}

}
