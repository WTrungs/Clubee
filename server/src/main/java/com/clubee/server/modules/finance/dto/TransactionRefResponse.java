package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.Flow;
import com.clubee.server.modules.finance.entity.TransactionStatus;
import com.clubee.server.modules.finance.entity.TransactionType;
import java.util.UUID;

public record TransactionRefResponse(UUID id, TransactionType type, Flow flow, long amount, String description,
	TransactionStatus status) {
}
