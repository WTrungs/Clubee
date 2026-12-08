package com.clubee.server.modules.account.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
		@NotNull(message = "{validation.profile.fullName.size}")
		@Size(min = 2, max = 100, message = "{validation.profile.fullName.size}")
		String fullName,

		@Pattern(regexp = "^0\\d{9}$", message = "{validation.profile.phone.invalid}")
		String phone,

		String birthDate,

		Long version) {

	public UpdateProfileRequest {
		fullName = fullName == null ? null : fullName.trim();
		phone = phone == null || phone.isBlank() ? null : phone.replaceAll("[\\s.-]", "");
	}

}
