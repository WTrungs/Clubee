package com.clubee.server.modules.term.dto;

import com.clubee.server.common.exception.BusinessException;
import com.clubee.server.common.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record UpdateTermRequest(String name, String startOn, String endOn,
		@Size(max = 50, message = "{validation.term.plan.size}")
		List<@NotNull(message = "{validation.term.plan.row}") @Valid DepartmentPlanEntryRequest> departmentPlan,
		@NotNull(message = "{validation.term.version}")
		@PositiveOrZero(message = "{validation.term.version}") Long version) {

	public UpdateTermRequest {
		name = name == null ? null : name.trim();
	}

	@JsonCreator(mode = JsonCreator.Mode.DELEGATING)
	public static UpdateTermRequest fromJson(JsonNode body) {
		BusinessException error = new BusinessException(ErrorCode.VALIDATION);
		if (!body.isObject()) throw error;
		String name = string(body, "name", "name", error);
		String start = string(body, "startOn", "startOn", error);
		String end = string(body, "endOn", "endOn", error);
		for (String field : List.of("name", "startOn", "endOn")) {
			if (body.has(field) && body.path(field).isNull()) error.withFieldError(field, "validation.term.plan.row");
		}
		JsonNode versionNode = body.path("version");
		Long version = versionNode.isIntegralNumber() && versionNode.canConvertToLong() ? versionNode.longValue() : null;
		if (!versionNode.isMissingNode() && !versionNode.isNull() && (version == null || version < 0)) {
			error.withFieldError("version", "validation.term.version");
		}
		List<DepartmentPlanEntryRequest> plan = null;
		if (body.has("departmentPlan")) {
			JsonNode rows = body.path("departmentPlan");
			if (!rows.isArray()) error.withFieldError("departmentPlan", "validation.term.plan.row");
			else if (rows.size() > 50) error.withFieldError("departmentPlan", "validation.term.plan.size");
			else {
				plan = new ArrayList<>();
				for (int index = 0; index < rows.size(); index++) {
					JsonNode row = rows.get(index);
					String at = "departmentPlan[" + index + "]";
					if (!row.isObject()) {
						error.withFieldError(at, "validation.term.plan.row");
						continue;
					}
					String id = string(row, "id", at + ".id", error);
					String departmentText = string(row, "departmentId", at + ".departmentId", error);
					UUID departmentId = null;
					if (departmentText != null) {
						try {
							departmentId = UUID.fromString(departmentText);
						} catch (IllegalArgumentException ex) {
							error.withFieldError(at + ".departmentId", "validation.term.plan.department");
						}
					}
					String rowName = string(row, "name", at + ".name", error);
					String description = string(row, "description", at + ".description", error);
					Boolean dropped = row.path("dropped").isBoolean() ? row.path("dropped").booleanValue() : null;
					if (dropped == null) error.withFieldError(at + ".dropped", "validation.term.plan.dropped");
					plan.add(new DepartmentPlanEntryRequest(id, departmentId, rowName, description, dropped));
				}
			}
		}
		if (!error.getFieldErrorKeys().isEmpty()) throw error;
		return new UpdateTermRequest(name, start, end, plan, version);
	}

	private static String string(JsonNode body, String property, String field, BusinessException error) {
		JsonNode value = body.path(property);
		if (value.isMissingNode() || value.isNull()) return null;
		if (value.isString()) return value.stringValue();
		error.withFieldError(field, "validation.term.plan.row");
		return null;
	}

}
