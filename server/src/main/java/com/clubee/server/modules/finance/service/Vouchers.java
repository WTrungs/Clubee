package com.clubee.server.modules.finance.service;

import com.clubee.server.common.exception.FieldErrors;
import com.clubee.server.modules.finance.entity.AttachmentPurpose;
import com.clubee.server.modules.finance.entity.FinanceAttachment;
import com.clubee.server.modules.finance.repository.FinanceAttachmentRepository;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class Vouchers {

	static final int MAX_FILES = 5;

	private final FinanceAttachmentRepository attachmentRepository;

	List<FinanceAttachment> resolve(List<String> ids, FinanceViewer viewer, int existing, String field,
		FieldErrors errors) {
		List<String> raw = ids == null ? List.of() : ids;
		List<UUID> parsed = raw.stream().map(Inputs::uuid).flatMap(Optional::stream).toList();
		boolean valid = parsed.size() == raw.size() && new HashSet<>(parsed).size() == parsed.size()
			&& parsed.size() + existing <= MAX_FILES;
		List<FinanceAttachment> found = valid && !parsed.isEmpty() ? attachmentRepository.findByFileIdIn(parsed)
			: List.of();
		valid = valid && found.size() == parsed.size() && found.stream()
			.allMatch(attachment -> attachment.getUploadedBy().equals(viewer.accountId())
				&& attachment.getClubId().equals(viewer.clubId()) && !attachment.inUse());
		if (!valid) {
			errors.add(field, "validation.finance." + field + ".invalid");
			return List.of();
		}
		return found;
	}

	void attachToTransaction(List<FinanceAttachment> attachments, UUID transactionId, AttachmentPurpose purpose) {
		for (FinanceAttachment attachment : attachments) {
			attachment.attachToTransaction(transactionId, purpose);
			attachmentRepository.saveAndFlush(attachment);
		}
	}

	long countReceipts(List<UUID> transactionIds) {
		return attachmentRepository.findByTransactionIdIn(transactionIds).stream()
			.filter(attachment -> attachment.getPurpose() == AttachmentPurpose.RECEIPT)
			.count();
	}

}
