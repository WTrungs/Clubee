package com.clubee.server.modules.account.dto;

import com.clubee.server.modules.account.entity.PresidencyTransferRequest;
import java.time.Instant;
import java.util.UUID;

public record PresidencyTransferView(UUID id, UUID clubId, UUID requestedBy, String reason, String status,
		Instant createdAt, UUID resolvedBy, UUID successorId, Instant resolvedAt) {
	public static PresidencyTransferView from(PresidencyTransferRequest request) {
		return new PresidencyTransferView(request.getId(), request.getClubId(), request.getRequestedBy(), request.getReason(),
			request.getStatus(), request.getCreatedAt(), request.getResolvedBy(), request.getSuccessorId(), request.getResolvedAt());
	}
}
