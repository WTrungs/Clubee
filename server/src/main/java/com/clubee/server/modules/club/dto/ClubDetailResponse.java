package com.clubee.server.modules.club.dto;

import java.time.LocalDate;
import java.util.List;

public record ClubDetailResponse(
		String id,
		String name,
		String shortName,
		String field,
		String description,
		LocalDate foundedOn,
		String logoUrl,
		String coverUrl,
		String contactEmail,
		String contactPhone,
		String contactUrl,
		String rules,
		boolean collectsStudentId,
		long memberCount,
		String currentTermName,
		TermSummaryResponse currentTerm,
		List<String> myPositionTitles,
		List<String> allowedActions,
		String generalFundId,
		String viewerRole,
		String status,
		ClubStatusChangeResponse lastStatusChange,
		long version) {

	public ClubDetailResponse {
		myPositionTitles = List.copyOf(myPositionTitles);
		allowedActions = List.copyOf(allowedActions);
	}

}
