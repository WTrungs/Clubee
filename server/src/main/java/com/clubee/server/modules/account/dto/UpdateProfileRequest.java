package com.clubee.server.modules.account.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
		@JsonProperty(isRequired = OptBoolean.TRUE)
		@NotNull(message = "{validation.profile.fullName.size}")
		@Size(min = 2, max = 100, message = "{validation.profile.fullName.size}")
		String fullName,

		@JsonProperty(isRequired = OptBoolean.TRUE)
		@Pattern(regexp = "^0\\d{9}$", message = "{validation.profile.phone.invalid}")
		String phone,

		@JsonProperty(isRequired = OptBoolean.TRUE)
		String birthDate,

		@JsonProperty(isRequired = OptBoolean.TRUE)
		Long version) {

	public UpdateProfileRequest {
		fullName = fullName == null ? null : fullName.trim();
		phone = phone == null || phone.isBlank() ? null : phone.replaceAll("[\\s.-]", "");
	}

}
