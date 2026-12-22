package com.clubee.server.modules.event.dto;

import java.util.UUID;

public record StaffSignupRequestDto(UUID subcommitteeId, String note) {

	public StaffSignupRequestDto {
		note = note == null ? "" : note.strip();
	}

}
