package com.clubee.server.modules.term.dto;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

public record ExtendTermRequest(
		@NotBlank(message = "{validation.term.endOn}") String endOn,
		@NotNull(message = "{validation.term.extension.reason}")
		@Size(min = 5, max = 500, message = "{validation.term.extension.reason}") String reason,
		@NotNull(message = "{validation.version.required}")
		@Min(value = 0, message = "{validation.version.required}") Long version) {

	public ExtendTermRequest {
		reason = reason == null ? null : reason.trim();
	}

	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	public static ExtendTermRequest fromJson(JsonNode body) {
		if (!body.isObject()) throw new BusinessException(ErrorCode.VALIDATION);
		JsonNode version = body.path("version");
		return new ExtendTermRequest(body.path("endOn").isString() ? body.path("endOn").stringValue() : null,
			body.path("reason").isString() ? body.path("reason").stringValue() : null,
			version.isIntegralNumber() && version.canConvertToLong() ? version.longValue() : null);
	}
}
