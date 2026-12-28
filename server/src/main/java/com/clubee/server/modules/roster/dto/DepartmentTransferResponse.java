package com.clubee.server.modules.roster.dto;

import java.util.List;

public record DepartmentTransferResponse(DepartmentRefResponse toDepartment, List<MemberSummaryResponse> members) {
}
