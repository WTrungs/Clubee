package com.clubee.server.modules.account.dto;

import com.clubee.server.common.validation.MaxBytes;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
		String currentPassword,

		@NotNull(message = "{validation.password.size}")
		@Size(min = 8, max = 72, message = "{validation.password.size}")
		@MaxBytes(value = 72, message = "{validation.password.maxBytes}")
		String newPassword) {

}
