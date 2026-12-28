package com.clubee.server.modules.roster.dto;

import java.util.UUID;

public record BacklogCandidateResponse(UUID id, String fullName, String departmentName) {
}
