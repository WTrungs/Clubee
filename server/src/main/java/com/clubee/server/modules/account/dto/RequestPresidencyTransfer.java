package com.clubee.server.modules.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RequestPresidencyTransfer(
	@NotBlank(message = "{validation.presidency.reason}")
	@Size(min = 5, max = 500, message = "{validation.presidency.reason}") String reason) {
	public RequestPresidencyTransfer { reason = reason == null ? null : reason.strip(); }
}
