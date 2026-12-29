package com.clubee.server.modules.finance.dto;

import com.clubee.server.modules.finance.entity.DuesItemStatus;
import java.util.List;
import java.util.UUID;

public record DuesItemResponse(UUID id, PersonRefResponse member, String departmentName, long amountDue,
	long paidAmount, DuesItemStatus status, DuesExemptionResponse exemption, List<DuesPaymentResponse> payments,
	long version) {
}
