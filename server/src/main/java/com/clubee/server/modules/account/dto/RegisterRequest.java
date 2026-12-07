package com.clubee.server.modules.account.dto;

import com.clubee.server.common.validation.MaxBytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
		@NotBlank(message = "{validation.fullName.size}")
		@Size(min = 2, max = 100, message = "{validation.fullName.size}")
		String fullName,

		@NotBlank(message = "{validation.email.invalid}")
		@Email(regexp = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$", message = "{validation.email.invalid}")
		@Size(max = 254, message = "{validation.email.invalid}")
		String email,

		@NotNull(message = "{validation.password.size}")
		@Size(min = 8, max = 72, message = "{validation.password.size}")
		@MaxBytes(value = 72, message = "{validation.password.maxBytes}")
		String password) {

	public RegisterRequest {
		fullName = fullName == null ? null : fullName.trim();
		email = email == null ? null : email.trim();
	}

}
