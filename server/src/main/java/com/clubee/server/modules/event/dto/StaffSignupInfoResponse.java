package com.clubee.server.modules.event.dto;

import java.util.List;

public record StaffSignupInfoResponse(
		boolean open,
		String mySubcommitteeName,
		StaffSignupRequestRowResponse myRequest,
		boolean canSignUp,
		List<ScheduleConflictResponse> conflicts,
		List<StaffSignupOptionResponse> subcommittees) {

}
