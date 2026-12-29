package com.clubee.server.modules.account.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;

public record EmailChangeRequest(
		@NotBlank(message = "{validation.email.invalid}")
		@Email(regexp = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$", message = "{validation.email.invalid}")
		@Size(max = 254, message = "{validation.email.invalid}")
		String newEmail,

		String currentPassword) {

	public EmailChangeRequest {
		newEmail = newEmail == null ? null : newEmail.trim().toLowerCase(Locale.ROOT);
	}

}
